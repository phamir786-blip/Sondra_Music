package com.example.audio.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.data.model.AudioTelemetry
import com.example.data.model.CrossfeedMode
import com.example.data.model.DspSettings
import com.example.data.model.ReplayGainMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Sondra 32-bit Float Software Mastering DSP Processor.
 * Pipeline: Pre-Amp + ReplayGain -> Sub-Bass Shelf -> Treble High-Shelf -> 10-Band Peaking EQ
 * -> M/S Stereo Expand -> Bauer Headphone Crossfeed -> Studio Reverb -> Balance -> True-Peak Limiter
 * -> TPDF Dither (for 16-bit output) -> Live 32-Band Telemetry Tap.
 */
@UnstableApi
class SondraDspAudioProcessor : BaseAudioProcessor() {

    private val _telemetry = MutableStateFlow(AudioTelemetry())
    val telemetry: StateFlow<AudioTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var settings: DspSettings = DspSettings()

    @Volatile
    private var coeffsDirty = true

    @Volatile
    private var currentDecoderName: String = "Float32 DSP"

    @Volatile
    private var currentSessionId: Int = 0

    // Biquad filter state: [0..9 = 10-band EQ, 10 = Bass low-shelf, 11 = Treble high-shelf]
    private val z1 = Array(12) { DoubleArray(8) }
    private val z2 = Array(12) { DoubleArray(8) }
    private val b0 = DoubleArray(12) { 1.0 }
    private val b1 = DoubleArray(12)
    private val b2 = DoubleArray(12)
    private val a1 = DoubleArray(12)
    private val a2 = DoubleArray(12)

    // Crossfeed filter state
    private var cfLpL = 0.0
    private var cfLpR = 0.0
    private var cfDelayBufL = FloatArray(32)
    private var cfDelayBufR = FloatArray(32)
    private var cfDelayIdx = 0

    // Reverb Schroeder comb buffers
    private val combLen1 = 1557
    private val combLen2 = 1617
    private val combLen3 = 1491
    private val combBufL1 = FloatArray(combLen1)
    private val combBufL2 = FloatArray(combLen2)
    private val combBufR1 = FloatArray(combLen1)
    private val combBufR3 = FloatArray(combLen3)
    private var combIdx1 = 0
    private var combIdx2 = 0
    private var combIdx3 = 0

    // Limiter envelope state
    private var limiterEnv = 1.0f
    private var lastGainReductionDb = 0.0f

    // Spectrum Goertzel window
    private val fftWindowSize = 256
    private val monoRing = FloatArray(fftWindowSize)
    private var monoRingIdx = 0
    private var sampleCounter = 0L
    private var peakL = 0f
    private var peakR = 0f
    private val smoothedSpectrum = FloatArray(32)

    private val bandCenterHz = doubleArrayOf(
        40.0, 63.0, 90.0, 125.0, 180.0, 250.0, 350.0, 500.0,
        700.0, 1000.0, 1400.0, 2000.0, 2800.0, 3600.0, 4500.0, 5600.0,
        6800.0, 8000.0, 9500.0, 11000.0, 12500.0, 14000.0, 15500.0, 17000.0,
        18000.0, 19000.0, 19500.0, 20000.0, 20500.0, 21000.0, 21500.0, 22000.0
    )

    fun updateSettings(newSettings: DspSettings) {
        settings = newSettings
        coeffsDirty = true
    }

    fun updateMetadata(decoderName: String, sessionId: Int) {
        currentDecoderName = decoderName
        currentSessionId = sessionId
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        coeffsDirty = true
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        val cfDelaySamples = (sr * 0.00028).toInt().coerceIn(4, 31)
        if (cfDelayBufL.size != cfDelaySamples + 1) {
            cfDelayBufL = FloatArray(cfDelaySamples + 1)
            cfDelayBufR = FloatArray(cfDelaySamples + 1)
            cfDelayIdx = 0
        }
        _telemetry.value = _telemetry.value.copy(
            activeSampleRateHz = sr,
            activeChannels = inputAudioFormat.channelCount,
            isFloat32Active = true,
            activeDecoderName = currentDecoderName,
            audioSessionId = currentSessionId,
        )
        return inputAudioFormat
    }

    override fun onFlush() {
        for (i in z1.indices) {
            z1[i].fill(0.0)
            z2[i].fill(0.0)
        }
        cfLpL = 0.0
        cfLpR = 0.0
        cfDelayBufL.fill(0f)
        cfDelayBufR.fill(0f)
        combBufL1.fill(0f)
        combBufL2.fill(0f)
        combBufR1.fill(0f)
        combBufR3.fill(0f)
        limiterEnv = 1.0f
        peakL = 0f
        peakR = 0f
    }

    override fun onReset() {
        onFlush()
        _telemetry.value = AudioTelemetry()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val cfg = settings
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)

        if (coeffsDirty) {
            recomputeBiquads(sampleRate.toDouble(), cfg)
            coeffsDirty = false
        }

        val outBuffer = replaceOutputBuffer(remaining)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        outBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val bytesPerSample = if (isFloat) 4 else 2
        val frameCount = remaining / (bytesPerSample * channels)

        val rgDb = if (cfg.replayGainMode != ReplayGainMode.OFF) cfg.replayGainPreAmpDb else 0f
        val preAmpGain = if (cfg.masterBypass) 1.0f else dbToLinear(cfg.preAmpDb + rgDb)
        val limiterCeiling = dbToLinear(cfg.limiterCeilingDb)
        val spatialW = if (cfg.masterBypass) 1.0f else cfg.spatialWidth
        val cfAmt = if (cfg.masterBypass || cfg.crossfeedMode == CrossfeedMode.OFF) 0f else {
            when (cfg.crossfeedMode) {
                CrossfeedMode.OFF -> 0f
                CrossfeedMode.NATURAL -> cfg.crossfeedStrength * 0.35f
                CrossfeedMode.MEIER -> cfg.crossfeedStrength * 0.55f
                CrossfeedMode.WIDE_STAGE -> cfg.crossfeedStrength * 0.70f
            }
        }
        val revMix = if (cfg.masterBypass) 0f else cfg.reverbMix * 0.38f
        val revFb = 0.55f + (cfg.reverbRoomSize * 0.32f)
        val balL = if (cfg.masterBypass) 1f else (1f - max(0f, cfg.balance))
        val balR = if (cfg.masterBypass) 1f else (1f - max(0f, -cfg.balance))
        val eqActive = !cfg.masterBypass && cfg.eqEnabled
        val bassActive = !cfg.masterBypass && cfg.toneEnabled && cfg.bassBoostStrength > 0.01f
        val trebleActive = !cfg.masterBypass && cfg.toneEnabled && abs(cfg.trebleStrength) > 0.01f

        for (frame in 0 until frameCount) {
            if (channels == 2) {
                var l = if (isFloat) inputBuffer.float else inputBuffer.short / 32768.0f
                var r = if (isFloat) inputBuffer.float else inputBuffer.short / 32768.0f

                if (!cfg.masterBypass && cfg.swapChannels) {
                    val tmp = l; l = r; r = tmp
                }

                l *= preAmpGain
                r *= preAmpGain

                if (bassActive) {
                    l = processBiquad(10, 0, l.toDouble()).toFloat()
                    r = processBiquad(10, 1, r.toDouble()).toFloat()
                }
                if (trebleActive) {
                    l = processBiquad(11, 0, l.toDouble()).toFloat()
                    r = processBiquad(11, 1, r.toDouble()).toFloat()
                }

                if (eqActive) {
                    var dl = l.toDouble()
                    var dr = r.toDouble()
                    for (b in 0 until 10) {
                        dl = processBiquad(b, 0, dl)
                        dr = processBiquad(b, 1, dr)
                    }
                    l = dl.toFloat()
                    r = dr.toFloat()
                }

                if (!cfg.masterBypass) {
                    if (cfg.monoDownmix) {
                        val m = 0.5f * (l + r)
                        l = m; r = m
                    } else if (abs(spatialW - 1.0f) > 0.01f) {
                        val mid = 0.5f * (l + r)
                        val side = 0.5f * (l - r) * spatialW
                        l = mid + side
                        r = mid - side
                    }
                }

                if (cfAmt > 0.005f) {
                    val delayedL = cfDelayBufL[cfDelayIdx]
                    val delayedR = cfDelayBufR[cfDelayIdx]
                    cfDelayBufL[cfDelayIdx] = l
                    cfDelayBufR[cfDelayIdx] = r
                    cfDelayIdx = (cfDelayIdx + 1) % cfDelayBufL.size
                    cfLpL += 0.12 * (delayedL - cfLpL)
                    cfLpR += 0.12 * (delayedR - cfLpR)
                    l = l * (1f - cfAmt * 0.35f) + cfLpR.toFloat() * cfAmt
                    r = r * (1f - cfAmt * 0.35f) + cfLpL.toFloat() * cfAmt
                }

                if (revMix > 0.005f) {
                    val dryL = l; val dryR = r
                    val c1 = combBufL1[combIdx1]; val c2 = combBufL2[combIdx2]
                    val cr1 = combBufR1[combIdx1]; val cr3 = combBufR3[combIdx3]
                    combBufL1[combIdx1] = dryL + c1 * revFb
                    combBufL2[combIdx2] = dryL + c2 * (revFb * 0.96f)
                    combBufR1[combIdx1] = dryR + cr1 * revFb
                    combBufR3[combIdx3] = dryR + cr3 * (revFb * 0.95f)
                    combIdx1 = (combIdx1 + 1) % combLen1
                    combIdx2 = (combIdx2 + 1) % combLen2
                    combIdx3 = (combIdx3 + 1) % combLen3
                    l = dryL * (1f - revMix * 0.3f) + (c1 + c2) * 0.5f * revMix
                    r = dryR * (1f - revMix * 0.3f) + (cr1 + cr3) * 0.5f * revMix
                }

                l *= balL
                r *= balR

                if (!cfg.masterBypass && cfg.limiterEnabled) {
                    val framePeak = max(abs(l), abs(r))
                    val targetGain = if (framePeak > limiterCeiling && framePeak > 1e-6f) {
                        limiterCeiling / framePeak
                    } else 1.0f
                    limiterEnv = if (targetGain < limiterEnv) {
                        limiterEnv * 0.7f + targetGain * 0.3f
                    } else {
                        limiterEnv * 0.9985f + targetGain * 0.0015f
                    }
                    l *= limiterEnv
                    r *= limiterEnv
                    if (abs(l) > 0.995f) l = tanh(l.toDouble()).toFloat()
                    if (abs(r) > 0.995f) r = tanh(r.toDouble()).toFloat()
                    lastGainReductionDb = (20.0 * log10(limiterEnv.toDouble().coerceAtLeast(1e-4))).toFloat()
                } else {
                    lastGainReductionDb = 0f
                }

                peakL = max(peakL * 0.999f, abs(l))
                peakR = max(peakR * 0.999f, abs(r))
                monoRing[monoRingIdx] = 0.5f * (l + r)
                monoRingIdx = (monoRingIdx + 1) % fftWindowSize

                if (isFloat) {
                    outBuffer.putFloat(l.coerceIn(-1f, 1f))
                    outBuffer.putFloat(r.coerceIn(-1f, 1f))
                } else {
                    val dither = if (cfg.ditherEnabled) (Random.nextFloat() - Random.nextFloat()) / 32768f else 0f
                    outBuffer.putShort(((l + dither).coerceIn(-1f, 1f) * 32767.0f).toInt().toShort())
                    outBuffer.putShort(((r + dither).coerceIn(-1f, 1f) * 32767.0f).toInt().toShort())
                }
            } else {
                var frameSum = 0f
                for (ch in 0 until channels) {
                    var s = if (isFloat) inputBuffer.float else inputBuffer.short / 32768.0f
                    s *= preAmpGain
                    if (bassActive && ch < 8) s = processBiquad(10, ch, s.toDouble()).toFloat()
                    if (trebleActive && ch < 8) s = processBiquad(11, ch, s.toDouble()).toFloat()
                    if (eqActive && ch < 8) {
                        var ds = s.toDouble()
                        for (b in 0 until 10) ds = processBiquad(b, ch, ds)
                        s = ds.toFloat()
                    }
                    if (!cfg.masterBypass && cfg.limiterEnabled && abs(s) > limiterCeiling) {
                        s = (tanh((s / limiterCeiling).toDouble()) * limiterCeiling).toFloat()
                    }
                    frameSum += s
                    if (isFloat) outBuffer.putFloat(s.coerceIn(-1f, 1f))
                    else outBuffer.putShort((s.coerceIn(-1f, 1f) * 32767.0f).toInt().toShort())
                }
                val avg = frameSum / channels
                peakL = max(peakL * 0.999f, abs(avg))
                peakR = peakL
                monoRing[monoRingIdx] = avg
                monoRingIdx = (monoRingIdx + 1) % fftWindowSize
            }

            sampleCounter++
            if (sampleCounter % 2048L == 0L) {
                emitTelemetry(sampleRate)
            }
        }

        outBuffer.flip()
    }

    private fun emitTelemetry(sampleRate: Int) {
        val spectrum = FloatArray(32)
        val nyquist = sampleRate * 0.48
        for (band in 0 until 32) {
            val freq = min(bandCenterHz[band], nyquist)
            val omega = (2.0 * PI * freq) / sampleRate
            val coeff = 2.0 * cos(omega)
            var q0: Double
            var q1 = 0.0
            var q2 = 0.0
            var idx = monoRingIdx
            for (n in 0 until fftWindowSize step 2) {
                val x = monoRing[idx].toDouble()
                q0 = coeff * q1 - q2 + x
                q2 = q1
                q1 = q0
                idx = (idx + 2) % fftWindowSize
            }
            val mag = sqrt(max(0.0, q1 * q1 + q2 * q2 - q1 * q2 * coeff)).toFloat() / (fftWindowSize * 0.25f)
            val dbNorm = ((20f * log10(mag.coerceAtLeast(1e-4f)) + 52f) / 52f).coerceIn(0f, 1f)
            smoothedSpectrum[band] = smoothedSpectrum[band] * 0.45f + dbNorm * 0.55f
            spectrum[band] = smoothedSpectrum[band]
        }

        val lDb = (20f * log10(peakL.coerceAtLeast(1e-3f))).coerceIn(-60f, 0f)
        val rDb = (20f * log10(peakR.coerceAtLeast(1e-3f))).coerceIn(-60f, 0f)
        peakL *= 0.82f
        peakR *= 0.82f

        _telemetry.value = AudioTelemetry(
            spectrumBands = spectrum.toList(),
            leftPeakDb = lDb,
            rightPeakDb = rDb,
            gainReductionDb = lastGainReductionDb,
            activeSampleRateHz = sampleRate,
            activeChannels = inputAudioFormat.channelCount,
            isFloat32Active = true,
            activeDecoderName = currentDecoderName,
            audioSessionId = currentSessionId,
        )
    }

    private fun processBiquad(band: Int, ch: Int, x: Double): Double {
        val y = b0[band] * x + z1[band][ch]
        z1[band][ch] = b1[band] * x - a1[band] * y + z2[band][ch]
        z2[band][ch] = b2[band] * x - a2[band] * y
        return y
    }

    private fun recomputeBiquads(fs: Double, cfg: DspSettings) {
        val bands = DspSettings.EQ_FREQUENCIES_HZ
        for (i in bands.indices) {
            val f0 = bands[i].toDouble().coerceIn(20.0, fs * 0.45)
            val gainDb = cfg.eqBandsDb.getOrElse(i) { 0f }.toDouble()
            setPeakingEq(i, fs, f0, 1.41, gainDb)
        }
        setLowShelf(10, fs, cfg.bassBoostFreqHz.toDouble().coerceIn(35.0, 160.0), 0.707, (cfg.bassBoostStrength * 9.0))
        setHighShelf(11, fs, cfg.trebleFreqHz.toDouble().coerceIn(4000.0, fs * 0.42), 0.707, (cfg.trebleStrength * 9.0))
    }

    private fun setPeakingEq(idx: Int, fs: Double, f0: Double, q: Double, gainDb: Double) {
        if (abs(gainDb) < 0.05) {
            b0[idx] = 1.0; b1[idx] = 0.0; b2[idx] = 0.0; a1[idx] = 0.0; a2[idx] = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val alpha = sin(w0) / (2.0 * q)
        val cosW0 = cos(w0)
        val a0 = 1.0 + alpha / a
        b0[idx] = (1.0 + alpha * a) / a0
        b1[idx] = (-2.0 * cosW0) / a0
        b2[idx] = (1.0 - alpha * a) / a0
        a1[idx] = (-2.0 * cosW0) / a0
        a2[idx] = (1.0 - alpha / a) / a0
    }

    private fun setLowShelf(idx: Int, fs: Double, f0: Double, slope: Double, gainDb: Double) {
        if (abs(gainDb) < 0.05) {
            b0[idx] = 1.0; b1[idx] = 0.0; b2[idx] = 0.0; a1[idx] = 0.0; a2[idx] = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        b0[idx] = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
        b1[idx] = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
        b2[idx] = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
        a1[idx] = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
        a2[idx] = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
    }

    private fun setHighShelf(idx: Int, fs: Double, f0: Double, slope: Double, gainDb: Double) {
        if (abs(gainDb) < 0.05) {
            b0[idx] = 1.0; b1[idx] = 0.0; b2[idx] = 0.0; a1[idx] = 0.0; a2[idx] = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        b0[idx] = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
        b1[idx] = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
        b2[idx] = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
        a1[idx] = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
        a2[idx] = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
    }

    private fun dbToLinear(db: Float): Float = 10.0.pow(db / 20.0).toFloat()
}
