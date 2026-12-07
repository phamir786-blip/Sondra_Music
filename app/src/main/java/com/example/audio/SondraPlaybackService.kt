package com.example.audio

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.Spatializer
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.example.MainActivity
import com.example.R
import com.example.audio.dsp.SondraDspAudioProcessor
import com.example.audio.dsp.SondraOutputFormatProcessor
import com.example.audio.output.AudioHardwareManager
import com.example.data.model.AppSettings
import com.example.data.model.AudioFocusBehavior
import com.example.data.model.AudioTelemetry
import com.example.data.model.DecoderMode
import com.example.data.model.DspSettings
import com.example.data.model.HardwareOutputSnapshot
import com.example.data.model.OutputSampleRate
import com.example.data.preferences.SondraPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Sondra Media3 Playback Service:
 * - Appears in Android System Media Handler, Quick Settings, Lock Screen, and Bluetooth AVRCP.
 * - Optional Notification: respects user's Settings toggle (Yes/No) cleanly.
 * - Hosts ExoPlayer + Nextlib FFmpeg + 32-bit Float DSP + Real Resampler & Bit-Perfect Output Pipeline.
 */
@UnstableApi
class SondraPlaybackService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var prefsRepo: SondraPreferencesRepository
    private lateinit var dspProcessor: SondraDspAudioProcessor
    private lateinit var outputFormatProcessor: SondraOutputFormatProcessor
    private lateinit var hardwareManager: AudioHardwareManager
    private lateinit var player: ExoPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null

    @Volatile
    private var currentSettings: AppSettings = AppSettings()

    @Volatile
    private var currentDsp: DspSettings = DspSettings()

    private var spatializer: Spatializer? = null

    private data class OutputPipelineSignature(
        val decoderMode: DecoderMode,
        val outputPlugin: com.example.data.model.AudioOutputPlugin,
        val outputBitDepth: com.example.data.model.OutputBitDepth,
        val float32Output: Boolean,
        val outputSampleRate: OutputSampleRate,
        val resamplerQuality: com.example.data.model.ResamplerQuality,
        val outputRoutingTarget: com.example.data.model.OutputRoutingTarget,
    )

    private fun AppSettings.outputSignature() = OutputPipelineSignature(
        decoderMode = decoderMode,
        outputPlugin = outputPlugin,
        outputBitDepth = outputBitDepth,
        float32Output = float32Output,
        outputSampleRate = outputSampleRate,
        resamplerQuality = resamplerQuality,
        outputRoutingTarget = outputRoutingTarget,
    )

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY &&
                currentSettings.pauseOnDisconnect &&
                ::player.isInitialized &&
                player.isPlaying
            ) {
                player.pause()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefsRepo = SondraPreferencesRepository(applicationContext)
        currentSettings = runBlocking { prefsRepo.appSettingsFlow.first() }
        currentDsp = runBlocking { prefsRepo.dspSettingsFlow.first() }

        hardwareManager = AudioHardwareManager(applicationContext)
        dspProcessor = SondraDspAudioProcessor().apply {
            updateSettings(currentDsp)
        }
        outputFormatProcessor = SondraOutputFormatProcessor().apply {
            updateConfig(buildOutputFormatConfig(currentSettings, currentDsp))
        }
        hardwareManager.refreshHardwareInventory(
            routingTarget = currentSettings.outputRoutingTarget,
            requestedRateHz = resolveRequestedSampleRateHz(currentSettings),
        )

        ServiceBridge.attachDspTelemetry(dspProcessor.telemetry)
        ServiceBridge.attachHardwareSnapshot(hardwareManager.snapshot)

        val bufferProfile = currentSettings.bufferProfile
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                bufferProfile.minBufferMs,
                bufferProfile.maxBufferMs,
                bufferProfile.playbackMs,
                bufferProfile.playbackMs,
            )
            .build()

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)

        val renderersFactory = SondraRenderersFactory(
            context = applicationContext,
            dspProcessor = dspProcessor,
            outputFormatProcessor = outputFormatProcessor,
            hardwareManager = hardwareManager,
            settingsProvider = { currentSettings },
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, extractorsFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                audioAttributes,
                currentSettings.audioFocusBehavior != AudioFocusBehavior.IGNORE
            )
            .setHandleAudioBecomingNoisy(currentSettings.pauseOnDisconnect)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.skipSilenceEnabled = currentSettings.trimSilence
        player.playbackParameters = PlaybackParameters(
            currentSettings.playbackSpeed,
            currentSettings.playbackPitch
        )

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
            ) {
                dspProcessor.updateMetadata(
                    decoderName = format.sampleMimeType ?: "FFmpeg PCM",
                    sessionId = player.audioSessionId,
                )
            }

            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int,
            ) {
                dspProcessor.updateMetadata(
                    decoderName = if (currentSettings.decoderMode == DecoderMode.FFMPEG_PREFERRED) "FFmpeg Float32" else "Sondra DSP",
                    sessionId = audioSessionId,
                )
            }
        })

        // Hardware Spatializer check on Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val audioManager = getSystemService(AudioManager::class.java)
            spatializer = audioManager?.spatializer
        }

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaLibrarySession = MediaLibrarySession.Builder(
            this,
            player,
            object : MediaLibrarySession.Callback {}
        )
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        val defaultProvider = DefaultMediaNotificationProvider.Builder(this)
            .setNotificationId(NOTIFICATION_ID)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.notification_channel_name)
            .build().apply {
                setSmallIcon(R.drawable.ic_sondra_notification)
            }

        setMediaNotificationProvider(defaultProvider)

        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        observePreferences()
    }

    private fun resolveRequestedSampleRateHz(settings: AppSettings): Int {
        return when (settings.outputSampleRate) {
            OutputSampleRate.DEVICE_MAX -> hardwareManager.resolveMaxDeviceSampleRateHz(settings.outputRoutingTarget)
            else -> settings.outputSampleRate.hz
        }
    }

    private fun buildOutputFormatConfig(
        settings: AppSettings,
        dsp: DspSettings,
    ): SondraOutputFormatProcessor.OutputFormatConfig {
        return SondraOutputFormatProcessor.OutputFormatConfig(
            outputPlugin = settings.outputPlugin,
            targetBitDepth = settings.outputBitDepth,
            targetSampleRateHz = resolveRequestedSampleRateHz(settings),
            resamplerQuality = settings.resamplerQuality,
            float32Preferred = settings.float32Output,
            ditherEnabled = dsp.ditherEnabled,
        )
    }

    private fun observePreferences() {
        serviceScope.launch {
            ServiceBridge.liveDspUpdates.collect { dsp ->
                currentDsp = dsp
                dspProcessor.updateSettings(dsp)
                outputFormatProcessor.updateConfig(buildOutputFormatConfig(currentSettings, dsp))
            }
        }
        serviceScope.launch {
            prefsRepo.dspSettingsFlow.collect { dsp ->
                currentDsp = dsp
                dspProcessor.updateSettings(dsp)
                outputFormatProcessor.updateConfig(buildOutputFormatConfig(currentSettings, dsp))
            }
        }
        serviceScope.launch {
            var prevSignature = currentSettings.outputSignature()
            prefsRepo.appSettingsFlow.collect { settings ->
                val prevShowNotification = currentSettings.showMediaNotification
                currentSettings = settings
                val nextSignature = settings.outputSignature()

                outputFormatProcessor.updateConfig(buildOutputFormatConfig(settings, currentDsp))
                hardwareManager.refreshHardwareInventory(
                    routingTarget = settings.outputRoutingTarget,
                    requestedRateHz = resolveRequestedSampleRateHz(settings),
                )

                if (nextSignature != prevSignature) {
                    prevSignature = nextSignature
                    if (::player.isInitialized && player.mediaItemCount > 0 && player.playbackState != Player.STATE_IDLE) {
                        val idx = player.currentMediaItemIndex
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = player.playWhenReady
                        player.stop()
                        player.seekTo(idx, pos)
                        player.prepare()
                        player.playWhenReady = wasPlaying
                    }
                }

                val handleFocus = settings.audioFocusBehavior != AudioFocusBehavior.IGNORE
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    handleFocus
                )
                player.skipSilenceEnabled = settings.trimSilence
                player.setHandleAudioBecomingNoisy(settings.pauseOnDisconnect)
                player.playbackParameters = PlaybackParameters(
                    settings.playbackSpeed,
                    settings.playbackPitch
                )
                if (prevShowNotification && !settings.showMediaNotification) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
                } else if (!prevShowNotification && settings.showMediaNotification && player.isPlaying) {
                    mediaLibrarySession?.let { onUpdateNotification(it, false) }
                }
            }
        }
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (!currentSettings.showMediaNotification && !startInForegroundRequired) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            return
        }
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaLibrarySession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 || p.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(noisyReceiver) }
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        if (::hardwareManager.isInitialized) {
            hardwareManager.release()
        }
        ServiceBridge.attachDspTelemetry(null)
        ServiceBridge.attachHardwareSnapshot(null)
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 7861
        private const val CHANNEL_ID = "sondra_playback_channel"
    }
}

object ServiceBridge {
    private var telemetrySource: StateFlow<AudioTelemetry>? = null
    private var hardwareSnapshotSource: StateFlow<HardwareOutputSnapshot>? = null
    private val _liveDspUpdates = MutableSharedFlow<DspSettings>(extraBufferCapacity = 32)
    val liveDspUpdates = _liveDspUpdates.asSharedFlow()

    fun attachDspTelemetry(source: StateFlow<AudioTelemetry>?) {
        telemetrySource = source
    }

    fun getTelemetryFlow(): StateFlow<AudioTelemetry>? = telemetrySource

    fun attachHardwareSnapshot(source: StateFlow<HardwareOutputSnapshot>?) {
        hardwareSnapshotSource = source
    }

    fun getHardwareSnapshotFlow(): StateFlow<HardwareOutputSnapshot>? = hardwareSnapshotSource

    fun pushLiveDsp(dsp: DspSettings) {
        _liveDspUpdates.tryEmit(dsp)
    }
}
