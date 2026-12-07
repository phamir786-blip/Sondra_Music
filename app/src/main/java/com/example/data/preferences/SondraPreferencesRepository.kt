package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AccentPalette
import com.example.data.model.AppSettings
import com.example.data.model.AudioFocusBehavior
import com.example.data.model.AudioOutputPlugin
import com.example.data.model.BufferProfile
import com.example.data.model.CoverArtStyle
import com.example.data.model.CrossfeedMode
import com.example.data.model.DecoderMode
import com.example.data.model.DspSettings
import com.example.data.model.EqPreset
import com.example.data.model.LibrarySortOption
import com.example.data.model.OutputBitDepth
import com.example.data.model.OutputRoutingTarget
import com.example.data.model.OutputSampleRate
import com.example.data.model.ReplayGainMode
import com.example.data.model.ResamplerQuality
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sondraDataStore: DataStore<Preferences> by preferencesDataStore(name = "sondra_studio_prefs")

class SondraPreferencesRepository(private val context: Context) {

    private object Keys {
        // Engine & Output
        val DECODER_MODE = stringPreferencesKey("decoder_mode")
        val OUTPUT_PLUGIN = stringPreferencesKey("output_plugin")
        val OUTPUT_BIT_DEPTH = stringPreferencesKey("output_bit_depth")
        val FLOAT32_OUTPUT = booleanPreferencesKey("float32_output")
        val OUTPUT_SAMPLE_RATE = stringPreferencesKey("output_sample_rate")
        val RESAMPLER_QUALITY = stringPreferencesKey("resampler_quality")
        val OUTPUT_ROUTING = stringPreferencesKey("output_routing_target")
        val BUFFER_PROFILE = stringPreferencesKey("buffer_profile")
        val DIRECT_VOLUME = booleanPreferencesKey("direct_volume_control")
        val TRIM_SILENCE = booleanPreferencesKey("trim_silence")

        // Playback & Queue
        val GAPLESS = booleanPreferencesKey("gapless_playback")
        val FADE_PLAY_PAUSE = booleanPreferencesKey("fade_on_play_pause")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_seconds")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val PLAYBACK_PITCH = floatPreferencesKey("playback_pitch")
        val RESUME_ON_LAUNCH = booleanPreferencesKey("resume_on_launch")
        val KEEP_QUEUE = booleanPreferencesKey("keep_queue_on_restart")
        val DEFAULT_SLEEP_TIMER = intPreferencesKey("default_sleep_timer_min")

        // Headset & System Media
        val SHOW_NOTIFICATION = booleanPreferencesKey("show_media_notification")
        val NOTIFICATION_COMPACT = booleanPreferencesKey("notification_compact_mode")
        val SHOW_LOCKSCREEN_ART = booleanPreferencesKey("show_lockscreen_artwork")
        val PAUSE_ON_DISCONNECT = booleanPreferencesKey("pause_on_disconnect")
        val RESUME_ON_CONNECT = booleanPreferencesKey("resume_on_connect")
        val HEADSET_DOUBLE_TAP = booleanPreferencesKey("headset_double_tap_next")
        val AUDIO_FOCUS = stringPreferencesKey("audio_focus_behavior")

        // Library
        val AUTO_SCAN = booleanPreferencesKey("auto_scan_on_launch")
        val MIN_DURATION_SEC = intPreferencesKey("min_track_duration_sec")
        val MIN_FILE_SIZE_KB = intPreferencesKey("min_file_size_kb")
        val IGNORE_VOICE_NOTES = booleanPreferencesKey("ignore_voice_notes")
        val PREFER_EMBEDDED_ART = booleanPreferencesKey("prefer_embedded_artwork")
        val PARSE_FILENAME = booleanPreferencesKey("parse_filename_metadata")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val SORT_ASC = booleanPreferencesKey("sort_ascending")
        val SAF_TREE_URIS = stringSetPreferencesKey("saf_tree_uris")
        val SAF_FILE_URIS = stringSetPreferencesKey("saf_file_uris")
        val FAVORITE_IDS = stringSetPreferencesKey("favorite_track_ids")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val LAST_POS_MS = longPreferencesKey("last_position_ms")

        // Look & Feel
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val COVER_ART_STYLE = stringPreferencesKey("cover_art_style")
        val MINI_PLAYER_SWIPE = booleanPreferencesKey("mini_player_swipe_skip")
        val SHOW_TECH_BADGES = booleanPreferencesKey("show_technical_badges")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on_now_playing")
        val COMPACT_ROWS = booleanPreferencesKey("compact_track_rows")
        val SCHEMA_VERSION = intPreferencesKey("sondra_schema_version")

        // DSP
        val DSP_MASTER_BYPASS = booleanPreferencesKey("dsp_master_bypass")
        val DSP_EQ_ENABLED = booleanPreferencesKey("dsp_eq_enabled")
        val DSP_TONE_ENABLED = booleanPreferencesKey("dsp_tone_enabled")
        val DSP_EQ_PRESET = stringPreferencesKey("dsp_eq_preset")
        val DSP_EQ_BANDS = stringPreferencesKey("dsp_eq_bands_csv")
        val DSP_PREAMP = floatPreferencesKey("dsp_preamp_db")
        val DSP_BASS_STRENGTH = floatPreferencesKey("dsp_bass_strength")
        val DSP_BASS_FREQ = intPreferencesKey("dsp_bass_freq")
        val DSP_TREBLE_STRENGTH = floatPreferencesKey("dsp_treble_strength")
        val DSP_TREBLE_FREQ = intPreferencesKey("dsp_treble_freq")
        val DSP_SPATIAL_WIDTH = floatPreferencesKey("dsp_spatial_width")
        val DSP_CROSSFEED_MODE = stringPreferencesKey("dsp_crossfeed_mode")
        val DSP_CROSSFEED_STRENGTH = floatPreferencesKey("dsp_crossfeed_strength")
        val DSP_REVERB_MIX = floatPreferencesKey("dsp_reverb_mix")
        val DSP_REVERB_SIZE = floatPreferencesKey("dsp_reverb_size")
        val DSP_BALANCE = floatPreferencesKey("dsp_balance")
        val DSP_MONO = booleanPreferencesKey("dsp_mono")
        val DSP_SWAP = booleanPreferencesKey("dsp_swap_channels")
        val DSP_LIMITER_ENABLED = booleanPreferencesKey("dsp_limiter_enabled")
        val DSP_LIMITER_CEILING = floatPreferencesKey("dsp_limiter_ceiling")
        val DSP_REPLAY_GAIN_MODE = stringPreferencesKey("dsp_replay_gain_mode")
        val DSP_REPLAY_GAIN_PREAMP = floatPreferencesKey("dsp_replay_gain_preamp")
        val DSP_HW_SPATIALIZER = booleanPreferencesKey("dsp_hw_spatializer")
        val DSP_DITHER = booleanPreferencesKey("dsp_dither_enabled")
    }

    val appSettingsFlow: Flow<AppSettings> = context.sondraDataStore.data.map { mapToAppSettings(it) }
    val dspSettingsFlow: Flow<DspSettings> = context.sondraDataStore.data.map { mapToDspSettings(it) }

    suspend fun ensureSchemaMigrated() {
        context.sondraDataStore.edit { prefs ->
            val currentSchema = prefs[Keys.SCHEMA_VERSION] ?: 1
            if (currentSchema < 2) {
                if (prefs[Keys.THEME_MODE] == "MATERIAL_YOU" || prefs[Keys.THEME_MODE] == null) {
                    prefs[Keys.THEME_MODE] = ThemeMode.OBSIDIAN_DARK.name
                }
                if (prefs[Keys.ACCENT_PALETTE] == null) {
                    prefs[Keys.ACCENT_PALETTE] = AccentPalette.AMBER_GOLD.name
                }
                prefs[Keys.SCHEMA_VERSION] = 2
            }
        }
    }

    suspend fun updateAppSettings(transform: (AppSettings) -> AppSettings) {
        context.sondraDataStore.edit { prefs ->
            val next = transform(mapToAppSettings(prefs))
            writeAppSettings(prefs, next)
        }
    }

    private fun writeAppSettings(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        next: AppSettings,
    ) {
        prefs[Keys.SCHEMA_VERSION] = 2
        prefs[Keys.DECODER_MODE] = next.decoderMode.name
        prefs[Keys.OUTPUT_PLUGIN] = next.outputPlugin.name
        prefs[Keys.OUTPUT_BIT_DEPTH] = next.outputBitDepth.name
        prefs[Keys.FLOAT32_OUTPUT] = next.float32Output
        prefs[Keys.OUTPUT_SAMPLE_RATE] = next.outputSampleRate.name
        prefs[Keys.RESAMPLER_QUALITY] = next.resamplerQuality.name
        prefs[Keys.OUTPUT_ROUTING] = next.outputRoutingTarget.name
        prefs[Keys.BUFFER_PROFILE] = next.bufferProfile.name
        prefs[Keys.DIRECT_VOLUME] = next.directVolumeControl
        prefs[Keys.TRIM_SILENCE] = next.trimSilence

        prefs[Keys.GAPLESS] = next.gaplessPlayback
        prefs[Keys.FADE_PLAY_PAUSE] = next.fadeOnPlayPause
        prefs[Keys.CROSSFADE_SEC] = next.crossfadeSeconds
        prefs[Keys.PLAYBACK_SPEED] = next.playbackSpeed
        prefs[Keys.PLAYBACK_PITCH] = next.playbackPitch
        prefs[Keys.RESUME_ON_LAUNCH] = next.resumeOnLaunch
        prefs[Keys.KEEP_QUEUE] = next.keepQueueOnRestart
        prefs[Keys.DEFAULT_SLEEP_TIMER] = next.defaultSleepTimerMinutes

        prefs[Keys.SHOW_NOTIFICATION] = next.showMediaNotification
        prefs[Keys.NOTIFICATION_COMPACT] = next.notificationCompactMode
        prefs[Keys.SHOW_LOCKSCREEN_ART] = next.showLockscreenArtwork
        prefs[Keys.PAUSE_ON_DISCONNECT] = next.pauseOnDisconnect
        prefs[Keys.RESUME_ON_CONNECT] = next.resumeOnConnect
        prefs[Keys.HEADSET_DOUBLE_TAP] = next.headsetDoubleTapNext
        prefs[Keys.AUDIO_FOCUS] = next.audioFocusBehavior.name

        prefs[Keys.AUTO_SCAN] = next.autoScanOnLaunch
        prefs[Keys.MIN_DURATION_SEC] = next.minTrackDurationSec
        prefs[Keys.MIN_FILE_SIZE_KB] = next.minFileSizeKb
        prefs[Keys.IGNORE_VOICE_NOTES] = next.ignoreVoiceNotes
        prefs[Keys.PREFER_EMBEDDED_ART] = next.preferEmbeddedArtwork
        prefs[Keys.PARSE_FILENAME] = next.parseFilenameMetadata
        prefs[Keys.SORT_OPTION] = next.sortOption.name
        prefs[Keys.SORT_ASC] = next.sortAscending
        prefs[Keys.SAF_TREE_URIS] = next.safTreeUris
        prefs[Keys.SAF_FILE_URIS] = next.safFileUris
        prefs[Keys.FAVORITE_IDS] = next.favoriteTrackIds
        prefs[Keys.LAST_TRACK_ID] = next.lastTrackId
        prefs[Keys.LAST_POS_MS] = next.lastPositionMs

        prefs[Keys.THEME_MODE] = next.themeMode.name
        prefs[Keys.ACCENT_PALETTE] = next.accentPalette.name
        prefs[Keys.COVER_ART_STYLE] = next.coverArtStyle.name
        prefs[Keys.MINI_PLAYER_SWIPE] = next.miniPlayerSwipeSkip
        prefs[Keys.SHOW_TECH_BADGES] = next.showTechnicalBadges
        prefs[Keys.KEEP_SCREEN_ON] = next.keepScreenOnNowPlaying
        prefs[Keys.COMPACT_ROWS] = next.compactTrackRows
    }

    suspend fun updateDspSettings(transform: (DspSettings) -> DspSettings) {
        context.sondraDataStore.edit { prefs ->
            val next = transform(mapToDspSettings(prefs))
            writeDspSettings(prefs, next)
        }
    }

    private fun writeDspSettings(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        next: DspSettings,
    ) {
        prefs[Keys.DSP_MASTER_BYPASS] = next.masterBypass
        prefs[Keys.DSP_EQ_ENABLED] = next.eqEnabled
        prefs[Keys.DSP_TONE_ENABLED] = next.toneEnabled
        prefs[Keys.DSP_EQ_PRESET] = next.activePreset.name
        prefs[Keys.DSP_EQ_BANDS] = next.eqBandsDb.joinToString(",")
        prefs[Keys.DSP_PREAMP] = next.preAmpDb
        prefs[Keys.DSP_BASS_STRENGTH] = next.bassBoostStrength
        prefs[Keys.DSP_BASS_FREQ] = next.bassBoostFreqHz
        prefs[Keys.DSP_TREBLE_STRENGTH] = next.trebleStrength
        prefs[Keys.DSP_TREBLE_FREQ] = next.trebleFreqHz
        prefs[Keys.DSP_SPATIAL_WIDTH] = next.spatialWidth
        prefs[Keys.DSP_CROSSFEED_MODE] = next.crossfeedMode.name
        prefs[Keys.DSP_CROSSFEED_STRENGTH] = next.crossfeedStrength
        prefs[Keys.DSP_REVERB_MIX] = next.reverbMix
        prefs[Keys.DSP_REVERB_SIZE] = next.reverbRoomSize
        prefs[Keys.DSP_BALANCE] = next.balance
        prefs[Keys.DSP_MONO] = next.monoDownmix
        prefs[Keys.DSP_SWAP] = next.swapChannels
        prefs[Keys.DSP_LIMITER_ENABLED] = next.limiterEnabled
        prefs[Keys.DSP_LIMITER_CEILING] = next.limiterCeilingDb
        prefs[Keys.DSP_REPLAY_GAIN_MODE] = next.replayGainMode.name
        prefs[Keys.DSP_REPLAY_GAIN_PREAMP] = next.replayGainPreAmpDb
        prefs[Keys.DSP_HW_SPATIALIZER] = next.hardwareSpatializerEnabled
        prefs[Keys.DSP_DITHER] = next.ditherEnabled
    }

    suspend fun resetAudioEngineSettings() {
        val d = AppSettings()
        updateAppSettings {
            it.copy(
                decoderMode = d.decoderMode,
                outputPlugin = d.outputPlugin,
                outputBitDepth = d.outputBitDepth,
                float32Output = d.float32Output,
                outputSampleRate = d.outputSampleRate,
                resamplerQuality = d.resamplerQuality,
                outputRoutingTarget = d.outputRoutingTarget,
                bufferProfile = d.bufferProfile,
                directVolumeControl = d.directVolumeControl,
                trimSilence = d.trimSilence,
            )
        }
    }

    suspend fun resetDspSettings() {
        updateDspSettings { DspSettings() }
    }

    suspend fun resetPlaybackSettings() {
        val d = AppSettings()
        updateAppSettings {
            it.copy(
                gaplessPlayback = d.gaplessPlayback,
                fadeOnPlayPause = d.fadeOnPlayPause,
                crossfadeSeconds = d.crossfadeSeconds,
                playbackSpeed = d.playbackSpeed,
                playbackPitch = d.playbackPitch,
                resumeOnLaunch = d.resumeOnLaunch,
                keepQueueOnRestart = d.keepQueueOnRestart,
                defaultSleepTimerMinutes = d.defaultSleepTimerMinutes,
            )
        }
    }

    suspend fun resetHeadsetAndMediaSettings() {
        val d = AppSettings()
        updateAppSettings {
            it.copy(
                showMediaNotification = d.showMediaNotification,
                notificationCompactMode = d.notificationCompactMode,
                showLockscreenArtwork = d.showLockscreenArtwork,
                pauseOnDisconnect = d.pauseOnDisconnect,
                resumeOnConnect = d.resumeOnConnect,
                headsetDoubleTapNext = d.headsetDoubleTapNext,
                audioFocusBehavior = d.audioFocusBehavior,
            )
        }
    }

    suspend fun resetLibraryPreferences() {
        val d = AppSettings()
        updateAppSettings {
            it.copy(
                autoScanOnLaunch = d.autoScanOnLaunch,
                minTrackDurationSec = d.minTrackDurationSec,
                minFileSizeKb = d.minFileSizeKb,
                ignoreVoiceNotes = d.ignoreVoiceNotes,
                preferEmbeddedArtwork = d.preferEmbeddedArtwork,
                parseFilenameMetadata = d.parseFilenameMetadata,
                sortOption = d.sortOption,
                sortAscending = d.sortAscending,
            )
        }
    }

    suspend fun resetLookAndFeelSettings() {
        val d = AppSettings()
        updateAppSettings {
            it.copy(
                themeMode = d.themeMode,
                accentPalette = d.accentPalette,
                coverArtStyle = d.coverArtStyle,
                miniPlayerSwipeSkip = d.miniPlayerSwipeSkip,
                showTechnicalBadges = d.showTechnicalBadges,
                keepScreenOnNowPlaying = d.keepScreenOnNowPlaying,
                compactTrackRows = d.compactTrackRows,
            )
        }
    }

    suspend fun resetAllSettings() {
        context.sondraDataStore.edit {
            it.clear()
            it[Keys.SCHEMA_VERSION] = 2
        }
    }

    fun exportToJson(app: AppSettings, dsp: DspSettings): String {
        val root = org.json.JSONObject()
        root.put("app_decoderMode", app.decoderMode.name)
        root.put("app_outputPlugin", app.outputPlugin.name)
        root.put("app_bitDepth", app.outputBitDepth.name)
        root.put("app_float32", app.float32Output)
        root.put("app_sampleRate", app.outputSampleRate.name)
        root.put("app_resamplerQuality", app.resamplerQuality.name)
        root.put("app_routingTarget", app.outputRoutingTarget.name)
        root.put("app_bufferProfile", app.bufferProfile.name)
        root.put("app_dvc", app.directVolumeControl)
        root.put("app_trimSilence", app.trimSilence)
        root.put("app_gapless", app.gaplessPlayback)
        root.put("app_fadePlayPause", app.fadeOnPlayPause)
        root.put("app_crossfadeSec", app.crossfadeSeconds)
        root.put("app_speed", app.playbackSpeed.toDouble())
        root.put("app_pitch", app.playbackPitch.toDouble())
        root.put("app_resumeOnLaunch", app.resumeOnLaunch)
        root.put("app_keepQueue", app.keepQueueOnRestart)
        root.put("app_sleepTimerMin", app.defaultSleepTimerMinutes)
        root.put("app_showNotification", app.showMediaNotification)
        root.put("app_compactNotif", app.notificationCompactMode)
        root.put("app_lockArt", app.showLockscreenArtwork)
        root.put("app_pauseDisconnect", app.pauseOnDisconnect)
        root.put("app_resumeConnect", app.resumeOnConnect)
        root.put("app_headsetDoubleTap", app.headsetDoubleTapNext)
        root.put("app_audioFocus", app.audioFocusBehavior.name)
        root.put("app_autoScan", app.autoScanOnLaunch)
        root.put("app_minDurSec", app.minTrackDurationSec)
        root.put("app_minSizeKb", app.minFileSizeKb)
        root.put("app_ignoreVoice", app.ignoreVoiceNotes)
        root.put("app_embeddedArt", app.preferEmbeddedArtwork)
        root.put("app_parseFilename", app.parseFilenameMetadata)
        root.put("app_sort", app.sortOption.name)
        root.put("app_sortAsc", app.sortAscending)
        root.put("app_theme", app.themeMode.name)
        root.put("app_accent", app.accentPalette.name)
        root.put("app_coverStyle", app.coverArtStyle.name)
        root.put("app_swipeSkip", app.miniPlayerSwipeSkip)
        root.put("app_techBadges", app.showTechnicalBadges)
        root.put("app_keepScreenOn", app.keepScreenOnNowPlaying)
        root.put("app_compactRows", app.compactTrackRows)

        root.put("dsp_bypass", dsp.masterBypass)
        root.put("dsp_eqEnabled", dsp.eqEnabled)
        root.put("dsp_toneEnabled", dsp.toneEnabled)
        root.put("dsp_preset", dsp.activePreset.name)
        root.put("dsp_bands", dsp.eqBandsDb.joinToString(","))
        root.put("dsp_preamp", dsp.preAmpDb.toDouble())
        root.put("dsp_bass", dsp.bassBoostStrength.toDouble())
        root.put("dsp_bassHz", dsp.bassBoostFreqHz)
        root.put("dsp_treble", dsp.trebleStrength.toDouble())
        root.put("dsp_trebleHz", dsp.trebleFreqHz)
        root.put("dsp_spatialW", dsp.spatialWidth.toDouble())
        root.put("dsp_crossfeedMode", dsp.crossfeedMode.name)
        root.put("dsp_crossfeedStr", dsp.crossfeedStrength.toDouble())
        root.put("dsp_reverbMix", dsp.reverbMix.toDouble())
        root.put("dsp_reverbSize", dsp.reverbRoomSize.toDouble())
        root.put("dsp_balance", dsp.balance.toDouble())
        root.put("dsp_mono", dsp.monoDownmix)
        root.put("dsp_swap", dsp.swapChannels)
        root.put("dsp_limiter", dsp.limiterEnabled)
        root.put("dsp_limiterCeiling", dsp.limiterCeilingDb.toDouble())
        root.put("dsp_rgMode", dsp.replayGainMode.name)
        root.put("dsp_rgPreamp", dsp.replayGainPreAmpDb.toDouble())
        root.put("dsp_hwSpatial", dsp.hardwareSpatializerEnabled)
        root.put("dsp_dither", dsp.ditherEnabled)
        return root.toString(2)
    }

    suspend fun importFromJson(jsonText: String): Pair<AppSettings, DspSettings>? {
        val obj = runCatching { org.json.JSONObject(jsonText) }.getOrNull() ?: return null
        var importedApp = AppSettings()
        var importedDsp = DspSettings()
        context.sondraDataStore.edit { prefs ->
            val currentApp = mapToAppSettings(prefs)
            val currentDsp = mapToDspSettings(prefs)
            importedApp = currentApp.copy(
                decoderMode = obj.optString("app_decoderMode").enumOrNull<DecoderMode>() ?: currentApp.decoderMode,
                outputPlugin = obj.optString("app_outputPlugin").enumOrNull<AudioOutputPlugin>() ?: currentApp.outputPlugin,
                outputBitDepth = obj.optString("app_bitDepth").enumOrNull<OutputBitDepth>() ?: currentApp.outputBitDepth,
                float32Output = obj.optBoolean("app_float32", currentApp.float32Output),
                outputSampleRate = obj.optString("app_sampleRate").enumOrNull<OutputSampleRate>() ?: currentApp.outputSampleRate,
                resamplerQuality = obj.optString("app_resamplerQuality").enumOrNull<ResamplerQuality>() ?: currentApp.resamplerQuality,
                outputRoutingTarget = obj.optString("app_routingTarget").enumOrNull<OutputRoutingTarget>() ?: currentApp.outputRoutingTarget,
                bufferProfile = obj.optString("app_bufferProfile").enumOrNull<BufferProfile>() ?: currentApp.bufferProfile,
                directVolumeControl = obj.optBoolean("app_dvc", currentApp.directVolumeControl),
                trimSilence = obj.optBoolean("app_trimSilence", currentApp.trimSilence),
                gaplessPlayback = obj.optBoolean("app_gapless", currentApp.gaplessPlayback),
                fadeOnPlayPause = obj.optBoolean("app_fadePlayPause", currentApp.fadeOnPlayPause),
                crossfadeSeconds = obj.optInt("app_crossfadeSec", currentApp.crossfadeSeconds),
                playbackSpeed = obj.optDouble("app_speed", currentApp.playbackSpeed.toDouble()).toFloat(),
                playbackPitch = obj.optDouble("app_pitch", currentApp.playbackPitch.toDouble()).toFloat(),
                resumeOnLaunch = obj.optBoolean("app_resumeOnLaunch", currentApp.resumeOnLaunch),
                keepQueueOnRestart = obj.optBoolean("app_keepQueue", currentApp.keepQueueOnRestart),
                defaultSleepTimerMinutes = obj.optInt("app_sleepTimerMin", currentApp.defaultSleepTimerMinutes),
                showMediaNotification = obj.optBoolean("app_showNotification", currentApp.showMediaNotification),
                notificationCompactMode = obj.optBoolean("app_compactNotif", currentApp.notificationCompactMode),
                showLockscreenArtwork = obj.optBoolean("app_lockArt", currentApp.showLockscreenArtwork),
                pauseOnDisconnect = obj.optBoolean("app_pauseDisconnect", currentApp.pauseOnDisconnect),
                resumeOnConnect = obj.optBoolean("app_resumeConnect", currentApp.resumeOnConnect),
                headsetDoubleTapNext = obj.optBoolean("app_headsetDoubleTap", currentApp.headsetDoubleTapNext),
                audioFocusBehavior = obj.optString("app_audioFocus").enumOrNull<AudioFocusBehavior>() ?: currentApp.audioFocusBehavior,
                autoScanOnLaunch = obj.optBoolean("app_autoScan", currentApp.autoScanOnLaunch),
                minTrackDurationSec = obj.optInt("app_minDurSec", currentApp.minTrackDurationSec),
                minFileSizeKb = obj.optInt("app_minSizeKb", currentApp.minFileSizeKb),
                ignoreVoiceNotes = obj.optBoolean("app_ignoreVoice", currentApp.ignoreVoiceNotes),
                preferEmbeddedArtwork = obj.optBoolean("app_embeddedArt", currentApp.preferEmbeddedArtwork),
                parseFilenameMetadata = obj.optBoolean("app_parseFilename", currentApp.parseFilenameMetadata),
                sortOption = obj.optString("app_sort").enumOrNull<LibrarySortOption>() ?: currentApp.sortOption,
                sortAscending = obj.optBoolean("app_sortAsc", currentApp.sortAscending),
                themeMode = obj.optString("app_theme").enumOrNull<ThemeMode>() ?: currentApp.themeMode,
                accentPalette = obj.optString("app_accent").enumOrNull<AccentPalette>() ?: currentApp.accentPalette,
                coverArtStyle = obj.optString("app_coverStyle").enumOrNull<CoverArtStyle>() ?: currentApp.coverArtStyle,
                miniPlayerSwipeSkip = obj.optBoolean("app_swipeSkip", currentApp.miniPlayerSwipeSkip),
                showTechnicalBadges = obj.optBoolean("app_techBadges", currentApp.showTechnicalBadges),
                keepScreenOnNowPlaying = obj.optBoolean("app_keepScreenOn", currentApp.keepScreenOnNowPlaying),
                compactTrackRows = obj.optBoolean("app_compactRows", currentApp.compactTrackRows),
            )
            val bandsParsed = obj.optString("dsp_bands")
                .split(",")
                .mapNotNull { it.toFloatOrNull() }
                .takeIf { it.size == 10 } ?: currentDsp.eqBandsDb

            importedDsp = currentDsp.copy(
                masterBypass = obj.optBoolean("dsp_bypass", currentDsp.masterBypass),
                eqEnabled = obj.optBoolean("dsp_eqEnabled", currentDsp.eqEnabled),
                toneEnabled = obj.optBoolean("dsp_toneEnabled", currentDsp.toneEnabled),
                activePreset = obj.optString("dsp_preset").enumOrNull<EqPreset>() ?: currentDsp.activePreset,
                eqBandsDb = bandsParsed,
                preAmpDb = obj.optDouble("dsp_preamp", currentDsp.preAmpDb.toDouble()).toFloat(),
                bassBoostStrength = obj.optDouble("dsp_bass", currentDsp.bassBoostStrength.toDouble()).toFloat(),
                bassBoostFreqHz = obj.optInt("dsp_bassHz", currentDsp.bassBoostFreqHz),
                trebleStrength = obj.optDouble("dsp_treble", currentDsp.trebleStrength.toDouble()).toFloat(),
                trebleFreqHz = obj.optInt("dsp_trebleHz", currentDsp.trebleFreqHz),
                spatialWidth = obj.optDouble("dsp_spatialW", currentDsp.spatialWidth.toDouble()).toFloat(),
                crossfeedMode = obj.optString("dsp_crossfeedMode").enumOrNull<CrossfeedMode>() ?: currentDsp.crossfeedMode,
                crossfeedStrength = obj.optDouble("dsp_crossfeedStr", currentDsp.crossfeedStrength.toDouble()).toFloat(),
                reverbMix = obj.optDouble("dsp_reverbMix", currentDsp.reverbMix.toDouble()).toFloat(),
                reverbRoomSize = obj.optDouble("dsp_reverbSize", currentDsp.reverbRoomSize.toDouble()).toFloat(),
                balance = obj.optDouble("dsp_balance", currentDsp.balance.toDouble()).toFloat(),
                monoDownmix = obj.optBoolean("dsp_mono", currentDsp.monoDownmix),
                swapChannels = obj.optBoolean("dsp_swap", currentDsp.swapChannels),
                limiterEnabled = obj.optBoolean("dsp_limiter", currentDsp.limiterEnabled),
                limiterCeilingDb = obj.optDouble("dsp_limiterCeiling", currentDsp.limiterCeilingDb.toDouble()).toFloat(),
                replayGainMode = obj.optString("dsp_rgMode").enumOrNull<ReplayGainMode>() ?: currentDsp.replayGainMode,
                replayGainPreAmpDb = obj.optDouble("dsp_rgPreamp", currentDsp.replayGainPreAmpDb.toDouble()).toFloat(),
                hardwareSpatializerEnabled = obj.optBoolean("dsp_hwSpatial", currentDsp.hardwareSpatializerEnabled),
                ditherEnabled = obj.optBoolean("dsp_dither", currentDsp.ditherEnabled),
            )
            writeAppSettings(prefs, importedApp)
            writeDspSettings(prefs, importedDsp)
        }
        return importedApp to importedDsp
    }

    private fun mapToAppSettings(prefs: Preferences): AppSettings = AppSettings(
        decoderMode = prefs[Keys.DECODER_MODE]?.enumOrNull<DecoderMode>() ?: DecoderMode.AUTO,
        outputPlugin = prefs[Keys.OUTPUT_PLUGIN]?.enumOrNull<AudioOutputPlugin>() ?: AudioOutputPlugin.AUTO_SMART,
        outputBitDepth = prefs[Keys.OUTPUT_BIT_DEPTH]?.enumOrNull<OutputBitDepth>() ?: OutputBitDepth.AUTO,
        float32Output = prefs[Keys.FLOAT32_OUTPUT] ?: true,
        outputSampleRate = prefs[Keys.OUTPUT_SAMPLE_RATE]?.enumOrNull<OutputSampleRate>() ?: OutputSampleRate.AUTO,
        resamplerQuality = prefs[Keys.RESAMPLER_QUALITY]?.enumOrNull<ResamplerQuality>() ?: ResamplerQuality.SINC_AUDIOPHILE,
        outputRoutingTarget = prefs[Keys.OUTPUT_ROUTING]?.enumOrNull<OutputRoutingTarget>() ?: OutputRoutingTarget.SYSTEM_AUTO,
        bufferProfile = prefs[Keys.BUFFER_PROFILE]?.enumOrNull<BufferProfile>() ?: BufferProfile.BALANCED,
        directVolumeControl = prefs[Keys.DIRECT_VOLUME] ?: true,
        trimSilence = prefs[Keys.TRIM_SILENCE] ?: false,

        gaplessPlayback = prefs[Keys.GAPLESS] ?: true,
        fadeOnPlayPause = prefs[Keys.FADE_PLAY_PAUSE] ?: true,
        crossfadeSeconds = prefs[Keys.CROSSFADE_SEC] ?: 0,
        playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
        playbackPitch = prefs[Keys.PLAYBACK_PITCH] ?: 1.0f,
        resumeOnLaunch = prefs[Keys.RESUME_ON_LAUNCH] ?: true,
        keepQueueOnRestart = prefs[Keys.KEEP_QUEUE] ?: true,
        defaultSleepTimerMinutes = prefs[Keys.DEFAULT_SLEEP_TIMER] ?: 30,

        showMediaNotification = prefs[Keys.SHOW_NOTIFICATION] ?: true,
        notificationCompactMode = prefs[Keys.NOTIFICATION_COMPACT] ?: false,
        showLockscreenArtwork = prefs[Keys.SHOW_LOCKSCREEN_ART] ?: true,
        pauseOnDisconnect = prefs[Keys.PAUSE_ON_DISCONNECT] ?: true,
        resumeOnConnect = prefs[Keys.RESUME_ON_CONNECT] ?: false,
        headsetDoubleTapNext = prefs[Keys.HEADSET_DOUBLE_TAP] ?: true,
        audioFocusBehavior = prefs[Keys.AUDIO_FOCUS]?.enumOrNull<AudioFocusBehavior>() ?: AudioFocusBehavior.DUCK_VOLUME,

        autoScanOnLaunch = prefs[Keys.AUTO_SCAN] ?: true,
        minTrackDurationSec = prefs[Keys.MIN_DURATION_SEC] ?: 5,
        minFileSizeKb = prefs[Keys.MIN_FILE_SIZE_KB] ?: 64,
        ignoreVoiceNotes = prefs[Keys.IGNORE_VOICE_NOTES] ?: true,
        preferEmbeddedArtwork = prefs[Keys.PREFER_EMBEDDED_ART] ?: true,
        parseFilenameMetadata = prefs[Keys.PARSE_FILENAME] ?: true,
        sortOption = prefs[Keys.SORT_OPTION]?.enumOrNull<LibrarySortOption>() ?: LibrarySortOption.TITLE,
        sortAscending = prefs[Keys.SORT_ASC] ?: true,
        safTreeUris = prefs[Keys.SAF_TREE_URIS] ?: emptySet(),
        safFileUris = prefs[Keys.SAF_FILE_URIS] ?: emptySet(),
        favoriteTrackIds = prefs[Keys.FAVORITE_IDS] ?: emptySet(),
        lastTrackId = prefs[Keys.LAST_TRACK_ID].orEmpty(),
        lastPositionMs = prefs[Keys.LAST_POS_MS] ?: 0L,

        themeMode = prefs[Keys.THEME_MODE]?.enumOrNull<ThemeMode>() ?: ThemeMode.OBSIDIAN_DARK,
        accentPalette = prefs[Keys.ACCENT_PALETTE]?.enumOrNull<AccentPalette>() ?: AccentPalette.AMBER_GOLD,
        coverArtStyle = prefs[Keys.COVER_ART_STYLE]?.enumOrNull<CoverArtStyle>() ?: CoverArtStyle.ROUNDED_STUDIO,
        miniPlayerSwipeSkip = prefs[Keys.MINI_PLAYER_SWIPE] ?: true,
        showTechnicalBadges = prefs[Keys.SHOW_TECH_BADGES] ?: true,
        keepScreenOnNowPlaying = prefs[Keys.KEEP_SCREEN_ON] ?: false,
        compactTrackRows = prefs[Keys.COMPACT_ROWS] ?: false,
    )

    private fun mapToDspSettings(prefs: Preferences): DspSettings {
        val defaultBands = EqPreset.STUDIO_MASTER.bandsDb
        val parsedBands = prefs[Keys.DSP_EQ_BANDS]
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 10 }
            ?: defaultBands

        return DspSettings(
            masterBypass = prefs[Keys.DSP_MASTER_BYPASS] ?: false,
            eqEnabled = prefs[Keys.DSP_EQ_ENABLED] ?: true,
            toneEnabled = prefs[Keys.DSP_TONE_ENABLED] ?: true,
            activePreset = prefs[Keys.DSP_EQ_PRESET]?.enumOrNull<EqPreset>() ?: EqPreset.STUDIO_MASTER,
            eqBandsDb = parsedBands,
            preAmpDb = prefs[Keys.DSP_PREAMP] ?: 0.0f,
            bassBoostStrength = prefs[Keys.DSP_BASS_STRENGTH] ?: 0.22f,
            bassBoostFreqHz = prefs[Keys.DSP_BASS_FREQ] ?: 75,
            trebleStrength = prefs[Keys.DSP_TREBLE_STRENGTH] ?: 0.12f,
            trebleFreqHz = prefs[Keys.DSP_TREBLE_FREQ] ?: 8000,
            spatialWidth = prefs[Keys.DSP_SPATIAL_WIDTH] ?: 1.10f,
            crossfeedMode = prefs[Keys.DSP_CROSSFEED_MODE]?.enumOrNull<CrossfeedMode>() ?: CrossfeedMode.NATURAL,
            crossfeedStrength = prefs[Keys.DSP_CROSSFEED_STRENGTH] ?: 0.28f,
            reverbMix = prefs[Keys.DSP_REVERB_MIX] ?: 0.0f,
            reverbRoomSize = prefs[Keys.DSP_REVERB_SIZE] ?: 0.45f,
            balance = prefs[Keys.DSP_BALANCE] ?: 0.0f,
            monoDownmix = prefs[Keys.DSP_MONO] ?: false,
            swapChannels = prefs[Keys.DSP_SWAP] ?: false,
            limiterEnabled = prefs[Keys.DSP_LIMITER_ENABLED] ?: true,
            limiterCeilingDb = prefs[Keys.DSP_LIMITER_CEILING] ?: -0.3f,
            replayGainMode = prefs[Keys.DSP_REPLAY_GAIN_MODE]?.enumOrNull<ReplayGainMode>() ?: ReplayGainMode.TRACK,
            replayGainPreAmpDb = prefs[Keys.DSP_REPLAY_GAIN_PREAMP] ?: 0.0f,
            hardwareSpatializerEnabled = prefs[Keys.DSP_HW_SPATIALIZER] ?: true,
            ditherEnabled = prefs[Keys.DSP_DITHER] ?: true,
        )
    }

    private inline fun <reified T : Enum<T>> String.enumOrNull(): T? =
        runCatching { enumValueOf<T>(this) }.getOrNull()
}
