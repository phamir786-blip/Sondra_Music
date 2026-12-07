package com.example.audio.output

import android.content.Context
import android.media.AudioTrack
import android.os.Build
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioTrackAudioOutput
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import com.example.data.model.AppSettings
import com.example.data.model.AudioOutputPlugin
import com.example.data.model.OutputSampleRate

/**
 * Custom Media3 [AudioOutputProvider] wrapping [AudioTrackAudioOutputProvider] to:
 * 1. Apply genuine [AudioTrack.PERFORMANCE_MODE_LOW_LATENCY] vs [AudioTrack.PERFORMANCE_MODE_NONE]
 *    via [AudioTrackAudioOutputProvider.Builder.setAudioTrackBuilderModifier] (API 26+).
 * 2. Route playback explicitly to the user's selected [OutputRoutingTarget] device (USB DAC, Wired, BT, Speaker).
 * 3. Attempt Android 14+ (API 34) [AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT] on USB DACs.
 * 4. Read back real negotiated hardware telemetry directly from [AudioTrackAudioOutput.getAudioTrack].
 */
@UnstableApi
class SondraAudioOutputProvider(
    context: Context,
    private val hardwareManager: AudioHardwareManager,
    private val settingsProvider: () -> AppSettings,
) : AudioOutputProvider {

    private val delegate: AudioTrackAudioOutputProvider = AudioTrackAudioOutputProvider.Builder(context)
        .setAudioTrackBuilderModifier { trackBuilder, _ ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val perfMode = when (settingsProvider().outputPlugin) {
                    AudioOutputPlugin.LOW_LATENCY_FAST -> AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                    else -> AudioTrack.PERFORMANCE_MODE_NONE
                }
                trackBuilder.setPerformanceMode(perfMode)
            }
        }
        .build()

    override fun getFormatSupport(formatConfig: AudioOutputProvider.FormatConfig): AudioOutputProvider.FormatSupport {
        val preferred = hardwareManager.resolvePreferredDevice(settingsProvider().outputRoutingTarget)
        val effective = if (preferred != null && formatConfig.preferredDevice == null) {
            formatConfig.buildUpon().setPreferredDevice(preferred).build()
        } else {
            formatConfig
        }
        return delegate.getFormatSupport(effective)
    }

    override fun getOutputConfig(formatConfig: AudioOutputProvider.FormatConfig): AudioOutputProvider.OutputConfig {
        val preferred = hardwareManager.resolvePreferredDevice(settingsProvider().outputRoutingTarget)
        val effective = if (preferred != null && formatConfig.preferredDevice == null) {
            formatConfig.buildUpon().setPreferredDevice(preferred).build()
        } else {
            formatConfig
        }
        return delegate.getOutputConfig(effective)
    }

    override fun getAudioOutput(outputConfig: AudioOutputProvider.OutputConfig): AudioOutput {
        val settings = settingsProvider()
        val requestedRateHz = when (settings.outputSampleRate) {
            OutputSampleRate.DEVICE_MAX -> hardwareManager.resolveMaxDeviceSampleRateHz(settings.outputRoutingTarget)
            else -> settings.outputSampleRate.hz
        }

        val bitPerfectActive = hardwareManager.configureMixerForPlayback(
            plugin = settings.outputPlugin,
            routingTarget = settings.outputRoutingTarget,
            audioAttributes = outputConfig.audioAttributes.audioAttributesV21.audioAttributes,
            sampleRateHz = outputConfig.sampleRate,
            encoding = outputConfig.encoding,
            channelMask = outputConfig.channelMask,
        )

        val audioOutput = delegate.getAudioOutput(outputConfig)

        val preferred = hardwareManager.resolvePreferredDevice(settings.outputRoutingTarget)
        if (preferred != null) {
            runCatching { audioOutput.setPreferredDevice(preferred) }
        }

        (audioOutput as? AudioTrackAudioOutput)?.let { trackOutput ->
            runCatching {
                hardwareManager.recordNegotiatedAudioTrack(
                    audioTrack = trackOutput.audioTrack,
                    requestedRateHz = requestedRateHz,
                    plugin = settings.outputPlugin,
                    bitPerfectActive = bitPerfectActive,
                )
            }
        }

        return audioOutput
    }

    override fun addListener(listener: AudioOutputProvider.Listener) {
        delegate.addListener(listener)
    }

    override fun removeListener(listener: AudioOutputProvider.Listener) {
        delegate.removeListener(listener)
    }

    override fun setClock(clock: Clock) {
        delegate.setClock(clock)
    }

    override fun hasPendingReleases(): Boolean = delegate.hasPendingReleases()

    override fun release() {
        hardwareManager.clearBitPerfectIfNeeded()
        delegate.release()
    }
}
