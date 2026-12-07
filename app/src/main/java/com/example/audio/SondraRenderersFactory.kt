package com.example.audio

import android.content.Context
import android.os.Handler
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.example.audio.dsp.SondraDspAudioProcessor
import com.example.audio.dsp.SondraOutputFormatProcessor
import com.example.audio.output.AudioHardwareManager
import com.example.audio.output.SondraAudioOutputProvider
import com.example.data.model.AppSettings
import com.example.data.model.AudioOutputPlugin
import com.example.data.model.DecoderMode
import com.example.data.model.OutputBitDepth
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegAudioRenderer

/**
 * Custom RenderersFactory combining Nextlib FFmpeg all-format software audio decoding,
 * Sondra's 32-bit Float DSP AudioProcessor, Sondra's Windowed Sinc / Hermite Output Resampler,
 * and [SondraAudioOutputProvider] hardware routing & bit-perfect sink control.
 */
@UnstableApi
class SondraRenderersFactory(
    context: Context,
    private val dspProcessor: SondraDspAudioProcessor,
    private val outputFormatProcessor: SondraOutputFormatProcessor,
    private val hardwareManager: AudioHardwareManager,
    private val settingsProvider: () -> AppSettings,
) : DefaultRenderersFactory(context) {

    init {
        setEnableDecoderFallback(true)
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        val settings = settingsProvider()
        val highResPcmEnabled = settings.outputPlugin != AudioOutputPlugin.STANDARD_MIXER &&
            (settings.float32Output || settings.outputBitDepth != OutputBitDepth.PCM_16)

        val outputProvider = SondraAudioOutputProvider(
            context = context,
            hardwareManager = hardwareManager,
            settingsProvider = settingsProvider,
        )

        return DefaultAudioSink.Builder(context)
            .setAudioProcessors(arrayOf(dspProcessor, outputFormatProcessor))
            .setEnableFloatOutput(highResPcmEnabled)
            .setEnableAudioTrackPlaybackParams(true)
            .setAudioOutputProvider(outputProvider)
            .build()
    }

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        val mode = settingsProvider().decoderMode
        super.buildAudioRenderers(
            context,
            EXTENSION_RENDERER_MODE_OFF,
            mediaCodecSelector,
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out,
        )

        when (mode) {
            DecoderMode.FFMPEG_PREFERRED -> {
                out.add(0, FfmpegAudioRenderer(eventHandler, eventListener, audioSink))
            }
            DecoderMode.AUTO -> {
                out.add(FfmpegAudioRenderer(eventHandler, eventListener, audioSink))
            }
            DecoderMode.PLATFORM_ONLY -> Unit
        }
    }
}
