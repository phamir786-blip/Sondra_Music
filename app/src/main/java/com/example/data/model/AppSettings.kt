package com.example.data.model

enum class DecoderMode(val displayName: String, val summary: String) {
    AUTO("Auto Hybrid", "Hardware first, automatic FFmpeg fallback for lossless & exotic codecs"),
    FFMPEG_PREFERRED("FFmpeg Float32", "Prioritize Nextlib FFmpeg 32-bit float decoding for all formats"),
    PLATFORM_ONLY("Platform Native", "Android MediaCodec hardware decoders only"),
}

enum class AudioOutputPlugin(val displayName: String, val summary: String) {
    AUTO_SMART("Auto Hybrid", "Bit-Perfect USB on Android 14+ DACs; Hi-Res Float/PCM elsewhere"),
    HIRES_AUDIOTRACK("Hi-Res AudioTrack", "Deep-buffer 24/32-bit Float or Packed PCM via AudioTrack"),
    USB_BIT_PERFECT("USB Bit-Perfect (Android 14+)", "Bypass Android mixer via AudioMixerAttributes on supported USB DACs"),
    LOW_LATENCY_FAST("Low-Latency Fast Path", "AudioTrack PERFORMANCE_MODE_LOW_LATENCY (FastMixer / MMAP)"),
    STANDARD_MIXER("Standard 16-bit Mixer", "Maximum compatibility 16-bit system mixer path"),
}

enum class OutputBitDepth(val displayName: String, val bits: Int) {
    AUTO("Auto (Best Supported)", 32),
    PCM_16("16-bit PCM", 16),
    PCM_24("24-bit Packed (Android 12+)", 24),
    PCM_FLOAT("32-bit Float (Studio)", 32),
    PCM_32("32-bit Integer (Android 12+)", 32),
}

enum class BufferProfile(val displayName: String, val minBufferMs: Int, val maxBufferMs: Int, val playbackMs: Int) {
    LOW_LATENCY("Low Latency", 1500, 8000, 500),
    BALANCED("Balanced Studio", 5000, 30000, 1500),
    AUDIOPHILE("Audiophile Large", 15000, 90000, 3000),
}

enum class OutputSampleRate(val displayName: String, val hz: Int) {
    AUTO("Source Native (No Resample)", 0),
    DEVICE_MAX("Match Connected DAC Max", -1),
    RATE_44_1("44.1 kHz (CD)", 44_100),
    RATE_48("48 kHz (Studio)", 48_000),
    RATE_88_2("88.2 kHz (2x CD)", 88_200),
    RATE_96("96 kHz (Hi-Res)", 96_000),
    RATE_176_4("176.4 kHz (4x CD)", 176_400),
    RATE_192("192 kHz (Master)", 192_000),
    RATE_384("384 kHz (DXD)", 384_000),
}

enum class ResamplerQuality(val displayName: String, val taps: Int) {
    SINC_AUDIOPHILE("Lanczos-4 Windowed Sinc (Audiophile)", 8),
    HERMITE_CUBIC("Cubic Hermite (Balanced)", 4),
    FAST_LINEAR("Linear Interpolation (Low CPU)", 2),
}

enum class OutputRoutingTarget(val displayName: String) {
    SYSTEM_AUTO("Follow System Routing"),
    USB_DAC("Prefer USB-C DAC"),
    WIRED_HEADSET("Prefer Wired Headphones"),
    BLUETOOTH("Prefer Bluetooth Audio"),
    SPEAKER("Built-in Speaker"),
}

enum class AudioFocusBehavior(val displayName: String) {
    PAUSE_AND_RESUME("Pause & Resume"),
    DUCK_VOLUME("Duck Volume"),
    IGNORE("Ignore Focus Requests"),
}

enum class ThemeMode(val displayName: String) {
    OBSIDIAN_DARK("Obsidian Velvet"),
    AMOLED_BLACK("AMOLED Pure Black"),
    MIDNIGHT_SLATE("Midnight Slate"),
    STUDIO_LIGHT("Studio Daylight"),
    MATERIAL_YOU("Dynamic System"),
}

enum class AccentPalette(val displayName: String) {
    AMBER_GOLD("Amber Gold"),
    ACOUSTIC_CYAN("Acoustic Cyan"),
    STUDIO_CRIMSON("Crimson VU"),
    VIOLET_PRO("Violet Mastering"),
    EMERALD("Studio Emerald"),
}

enum class CoverArtStyle(val displayName: String) {
    ROUNDED_STUDIO("Rounded Studio"),
    VINYL_DISC("Vinyl Disc"),
    FULL_BLEED("Edge-to-Edge"),
}

enum class LibrarySortOption(val displayName: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    FORMAT_QUALITY("Format & Hi-Res"),
    DURATION("Duration"),
    DATE_ADDED("Date Added"),
    SIZE("File Size"),
}

data class HardwareOutputSnapshot(
    val activeDeviceName: String = "System Default Output",
    val activeDeviceType: String = "Speaker / Default",
    val deviceSupportedRatesHz: List<Int> = emptyList(),
    val deviceSupportedEncodings: List<String> = emptyList(),
    val bitPerfectSupported: Boolean = false,
    val bitPerfectActive: Boolean = false,
    val nativeHalRateHz: Int = 48_000,
    val requestedRateHz: Int = 0,
    val negotiatedRateHz: Int = 48_000,
    val negotiatedFormatLabel: String = "32-bit Float",
    val negotiatedBufferFrames: Int = 0,
    val negotiatedPerfMode: String = "Standard",
    val pipelineStatus: String = "Standby · Ready",
)

data class AppSettings(
    // Audio Engine & Hardware Output
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val outputPlugin: AudioOutputPlugin = AudioOutputPlugin.AUTO_SMART,
    val outputBitDepth: OutputBitDepth = OutputBitDepth.AUTO,
    val float32Output: Boolean = true,
    val outputSampleRate: OutputSampleRate = OutputSampleRate.AUTO,
    val resamplerQuality: ResamplerQuality = ResamplerQuality.SINC_AUDIOPHILE,
    val outputRoutingTarget: OutputRoutingTarget = OutputRoutingTarget.SYSTEM_AUTO,
    val bufferProfile: BufferProfile = BufferProfile.BALANCED,
    val directVolumeControl: Boolean = true,
    val trimSilence: Boolean = false,

    // Playback & Queue
    val gaplessPlayback: Boolean = true,
    val fadeOnPlayPause: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val resumeOnLaunch: Boolean = true,
    val keepQueueOnRestart: Boolean = true,
    val defaultSleepTimerMinutes: Int = 30,

    // Headset, Bluetooth & System Media
    val showMediaNotification: Boolean = true,
    val notificationCompactMode: Boolean = false,
    val showLockscreenArtwork: Boolean = true,
    val pauseOnDisconnect: Boolean = true,
    val resumeOnConnect: Boolean = false,
    val headsetDoubleTapNext: Boolean = true,
    val audioFocusBehavior: AudioFocusBehavior = AudioFocusBehavior.DUCK_VOLUME,

    // Library & Scanner
    val autoScanOnLaunch: Boolean = true,
    val minTrackDurationSec: Int = 5,
    val minFileSizeKb: Int = 64,
    val ignoreVoiceNotes: Boolean = true,
    val preferEmbeddedArtwork: Boolean = true,
    val parseFilenameMetadata: Boolean = true,
    val sortOption: LibrarySortOption = LibrarySortOption.TITLE,
    val sortAscending: Boolean = true,
    val safTreeUris: Set<String> = emptySet(),
    val safFileUris: Set<String> = emptySet(),
    val favoriteTrackIds: Set<String> = emptySet(),
    val lastTrackId: String = "",
    val lastPositionMs: Long = 0L,

    // Look, Feel & Gestures
    val themeMode: ThemeMode = ThemeMode.OBSIDIAN_DARK,
    val accentPalette: AccentPalette = AccentPalette.AMBER_GOLD,
    val coverArtStyle: CoverArtStyle = CoverArtStyle.ROUNDED_STUDIO,
    val miniPlayerSwipeSkip: Boolean = true,
    val showTechnicalBadges: Boolean = true,
    val keepScreenOnNowPlaying: Boolean = false,
    val compactTrackRows: Boolean = false,
)

data class ChangelogEntry(
    val version: String,
    val date: String,
    val title: String,
    val highlights: List<String>,
)

object SondraReleaseHistory {
    val entries = listOf(
        ChangelogEntry(
            version = "1.0.1",
            date = "Production Release",
            title = "Sondra Mastering Engine & Studio DSP",
            highlights = listOf(
                "100% offline all-format playback via Media3 + Nextlib FFmpeg (FLAC, ALAC, WAV, AIFF, Opus, OGG, MP3, AAC, WMA, APE, WV, DSF/DFF, AC3, DTS, TrueHD).",
                "32-bit Float software DSP console: 10-band biquad EQ, Bass & Treble rotary shelves, Stereo Expand, Bauer Crossfeed, Reverb, TPDF Dither, and True-Peak Limiter.",
                "Zero-jank real-time 32-band spectrum & L/R peak dBFS telemetry isolated to leaf Canvas components.",
                "Full system media session integration (lock screen, Quick Settings, Bluetooth AVRCP) with optional notification toggle.",
                "Complete pro-player Settings suite organized by category with separate Backup & Reset tools by Amir.Inc."
            )
        )
    )
}
