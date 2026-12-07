package com.example.audio.dsp

import android.media.AudioTrack
import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.example.data.model.AudioOutputPlugin
import com.example.data.model.OutputBitDepth
import com.example.data.model.ResamplerQuality
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sondra Output Resampler & Sample-Format Converter Stage.
 * Runs directly after [SondraDspAudioProcessor] inside Media3's [DefaultAudioSink].
 *
 * Performs genuine cross-buffer windowed Lanczos-4 Sinc (8-tap), Cubic Hermite (4-tap),
 * or Linear (2-tap) resampling when target sample rate differs from input sample rate,
 * and packs output into genuine 16-bit PCM (with optional TPDF dither), 24-bit Packed LE (API 31+),
 * 32-bit Integer LE (API 31+), or 32-bit IEEE Float.
 */
@UnstableApi
class SondraOutputFormatProcessor(
    private val verifyWithAudioTrackProbe: Boolean = true,
) : BaseAudioProcessor() {

    data class OutputFormatConfig(
        val outputPlugin: AudioOutputPlugin = AudioOutputPlugin.AUTO_SMART,
        val targetBitDepth: OutputBitDepth = OutputBitDepth.AUTO,
        val targetSampleRateHz: Int = 0, // 0 = keep source rate
        val resamplerQuality: ResamplerQuality = ResamplerQuality.SINC_AUDIOPHILE,
        val float32Preferred: Boolean = true,
        val ditherEnabled: Boolean = true,
    )

    @Volatile
    private var config: OutputFormatConfig = OutputFormatConfig()

    private val historySize = 8
    private var history: Array<FloatArray> = emptyArray()
    private var scratch: Array<FloatArray> = emptyArray()
    private var phasePos: Double = historySize.toDouble()

    fun updateConfig(next: OutputFormatConfig) {
        config = next
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }

        val cfg = config
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val inRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)

        val desiredRate = when {
            cfg.outputPlugin == AudioOutputPlugin.STANDARD_MIXER -> {
                if (inRate == 44_100 || inRate == 48_000) inRate else 48_000
            }
            cfg.targetSampleRateHz in 8000..384_000 -> cfg.targetSampleRateHz
            else -> inRate
        }

        val desiredEncoding = resolveOutputEncoding(cfg, inputAudioFormat.encoding)
        val (outRate, outEncoding) = negotiateHardwareCompatibleFormat(
            channels = channels,
            desiredRate = desiredRate,
            fallbackRate = inRate,
            desiredEncoding = desiredEncoding,
        )

        history = Array(channels) { FloatArray(historySize) }
        scratch = Array(channels) { FloatArray(historySize + 4096) }
        phasePos = historySize.toDouble()

        return AudioProcessor.AudioFormat(outRate, channels, outEncoding)
    }

    private fun negotiateHardwareCompatibleFormat(
        channels: Int,
        desiredRate: Int,
        fallbackRate: Int,
        desiredEncoding: Int,
    ): Pair<Int, Int> {
        if (!verifyWithAudioTrackProbe) return desiredRate to desiredEncoding

        val channelMask = Util.getAudioTrackChannelConfig(channels)
        if (channelMask == 0) return desiredRate to desiredEncoding

        val rateCandidates = buildList {
            add(desiredRate)
            if (desiredRate > 192_000) add(192_000)
            if (desiredRate > 96_000) add(96_000)
            add(fallbackRate)
            add(48_000)
            add(44_100)
        }.distinct()

        val encodingCandidates = buildList {
            add(desiredEncoding)
            if (desiredEncoding != C.ENCODING_PCM_FLOAT) add(C.ENCODING_PCM_FLOAT)
            if (desiredEncoding != C.ENCODING_PCM_16BIT) add(C.ENCODING_PCM_16BIT)
        }.distinct()

        for (rate in rateCandidates) {
            for (enc in encodingCandidates) {
                val minBuf = runCatching {
                    AudioTrack.getMinBufferSize(rate, channelMask, enc)
                }.getOrDefault(AudioTrack.ERROR_BAD_VALUE)
                if (minBuf > 0) {
                    return rate to enc
                }
            }
        }
        return fallbackRate to C.ENCODING_PCM_16BIT
    }

    override fun onFlush() {
        history.forEach { it.fill(0f) }
        phasePos = historySize.toDouble()
    }

    override fun onReset() {
        history = emptyArray()
        scratch = emptyArray()
        phasePos = historySize.toDouble()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val inFmt = inputAudioFormat
        val outFmt = outputAudioFormat
        val channels = inFmt.channelCount.coerceAtLeast(1)
        val inIsFloat = inFmt.encoding == C.ENCODING_PCM_FLOAT
        val inBytesPerFrame = (if (inIsFloat) 4 else 2) * channels
        val inFrames = remaining / inBytesPerFrame
        if (inFrames <= 0) return

        val cfg = config
        val applyDither = cfg.ditherEnabled && outFmt.encoding == C.ENCODING_PCM_16BIT

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        if (inFmt.sampleRate == outFmt.sampleRate) {
            val outBytesPerSample = bytesPerSample(outFmt.encoding)
            val outBuffer = replaceOutputBuffer(inFrames * channels * outBytesPerSample)
            outBuffer.order(ByteOrder.LITTLE_ENDIAN)

            val totalSamples = inFrames * channels
            for (i in 0 until totalSamples) {
                val sample = if (inIsFloat) inputBuffer.float else inputBuffer.short / 32768.0f
                writeEncodedSample(outBuffer, outFmt.encoding, sample, applyDither)
            }
            outBuffer.flip()
            return
        }

        // Ensure scratch buffers can hold historySize + inFrames
        val combinedLen = historySize + inFrames
        if (scratch.size != channels || scratch[0].size < combinedLen) {
            scratch = Array(channels) { FloatArray(combinedLen + 1024) }
        }
        for (ch in 0 until channels) {
            System.arraycopy(history[ch], 0, scratch[ch], 0, historySize)
        }
        for (frame in 0 until inFrames) {
            val dstIdx = historySize + frame
            for (ch in 0 until channels) {
                scratch[ch][dstIdx] = if (inIsFloat) inputBuffer.float else inputBuffer.short / 32768.0f
            }
        }

        val ratio = inFmt.sampleRate.toDouble() / outFmt.sampleRate.toDouble()
        val limitPos = (combinedLen - 4).toDouble()
        val maxEstimatedFrames = if (limitPos > phasePos) {
            ((limitPos - phasePos) / ratio).toInt() + 4
        } else {
            0
        }

        val outBytesPerSample = bytesPerSample(outFmt.encoding)
        val outBuffer = replaceOutputBuffer(max(1, maxEstimatedFrames) * channels * outBytesPerSample)
        outBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val quality = cfg.resamplerQuality
        while (phasePos < limitPos) {
            val idx = floor(phasePos).toInt()
            val t = phasePos - idx
            for (ch in 0 until channels) {
                val buf = scratch[ch]
                val interpolated = when (quality) {
                    ResamplerQuality.FAST_LINEAR -> interpolateLinear(buf, idx, t)
                    ResamplerQuality.HERMITE_CUBIC -> interpolateHermite(buf, idx, t)
                    ResamplerQuality.SINC_AUDIOPHILE -> interpolateLanczos4(buf, idx, t)
                }
                writeEncodedSample(outBuffer, outFmt.encoding, interpolated, applyDither)
            }
            phasePos += ratio
        }

        // Slide trailing historySize samples for continuity into next buffer
        val copyStart = combinedLen - historySize
        for (ch in 0 until channels) {
            System.arraycopy(scratch[ch], copyStart, history[ch], 0, historySize)
        }
        phasePos -= inFrames.toDouble()

        outBuffer.flip()
    }

    private fun interpolateLinear(buf: FloatArray, idx: Int, t: Double): Float {
        val a = buf[idx]
        val b = buf[idx + 1]
        return (a + (b - a) * t).toFloat()
    }

    private fun interpolateHermite(buf: FloatArray, idx: Int, t: Double): Float {
        val xm1 = buf[idx - 1].toDouble()
        val x0 = buf[idx].toDouble()
        val x1 = buf[idx + 1].toDouble()
        val x2 = buf[idx + 2].toDouble()
        val c = (x1 - xm1) * 0.5
        val v = x0 - x1
        val w = c + v
        val a = w + v + (x2 - x0) * 0.5
        val bNeg = w + a
        return (((a * t - bNeg) * t + c) * t + x0).toFloat()
    }

    private fun interpolateLanczos4(buf: FloatArray, idx: Int, t: Double): Float {
        var sum = 0.0
        var weightSum = 0.0
        for (k in -3..4) {
            val x = k.toDouble() - t
            val w = lanczosWeight(x, 4.0)
            sum += buf[idx + k].toDouble() * w
            weightSum += w
        }
        return if (abs(weightSum) > 1e-9) (sum / weightSum).toFloat() else buf[idx]
    }

    private fun lanczosWeight(x: Double, a: Double): Double {
        val ax = abs(x)
        if (ax < 1e-8) return 1.0
        if (ax >= a) return 0.0
        val piX = PI * x
        val piXDivA = piX / a
        return (sin(piX) / piX) * (sin(piXDivA) / piXDivA)
    }

    private fun writeEncodedSample(
        out: ByteBuffer,
        encoding: Int,
        sample: Float,
        applyDither: Boolean,
    ) {
        val clamped = sample.coerceIn(-1.0f, 1.0f)
        when (encoding) {
            C.ENCODING_PCM_FLOAT -> {
                out.putFloat(clamped)
            }
            C.ENCODING_PCM_32BIT -> {
                val scaled = (clamped.toDouble() * 2147483647.0).roundToInt()
                out.putInt(scaled)
            }
            C.ENCODING_PCM_24BIT -> {
                val v = (clamped.toDouble() * 8388607.0).roundToInt().coerceIn(-8388608, 8388607)
                out.put((v and 0xFF).toByte())
                out.put(((v ushr 8) and 0xFF).toByte())
                out.put(((v ushr 16) and 0xFF).toByte())
            }
            else -> {
                val dither = if (applyDither) (Random.nextFloat() - Random.nextFloat()) / 32768f else 0f
                val s = ((clamped + dither).coerceIn(-1f, 1f) * 32767.0f).toInt().toShort()
                out.putShort(s)
            }
        }
    }

    private fun resolveOutputEncoding(cfg: OutputFormatConfig, inputEncoding: Int): Int {
        if (cfg.outputPlugin == AudioOutputPlugin.STANDARD_MIXER) {
            return C.ENCODING_PCM_16BIT
        }
        return when (cfg.targetBitDepth) {
            OutputBitDepth.PCM_16 -> C.ENCODING_PCM_16BIT
            OutputBitDepth.PCM_FLOAT -> C.ENCODING_PCM_FLOAT
            OutputBitDepth.PCM_24 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                C.ENCODING_PCM_24BIT
            } else {
                C.ENCODING_PCM_FLOAT
            }
            OutputBitDepth.PCM_32 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                C.ENCODING_PCM_32BIT
            } else {
                C.ENCODING_PCM_FLOAT
            }
            OutputBitDepth.AUTO -> {
                when {
                    !cfg.float32Preferred -> C.ENCODING_PCM_16BIT
                    cfg.outputPlugin == AudioOutputPlugin.USB_BIT_PERFECT &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> C.ENCODING_PCM_32BIT
                    inputEncoding == C.ENCODING_PCM_FLOAT || cfg.float32Preferred -> C.ENCODING_PCM_FLOAT
                    else -> C.ENCODING_PCM_16BIT
                }
            }
        }
    }

    private fun bytesPerSample(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4
        C.ENCODING_PCM_24BIT -> 3
        else -> 2
    }
}
