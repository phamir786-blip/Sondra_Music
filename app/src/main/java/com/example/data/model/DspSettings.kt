package com.example.data.model

enum class EqPreset(val displayName: String, val bandsDb: List<Float>) {
    FLAT("Reference Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    STUDIO_MASTER("Studio Master", listOf(1.5f, 1.0f, 0.5f, 0f, 0.5f, 1.5f, 2.0f, 2.5f, 2.0f, 1.5f)),
    BASS_PUNCH("Sub-Bass Punch", listOf(6.0f, 5.0f, 3.5f, 1.5f, 0f, -0.5f, 0.5f, 1.5f, 2.0f, 1.5f)),
    VOCAL_CLARITY("Vocal Clarity", listOf(-2.0f, -1.5f, 0f, 1.5f, 3.0f, 4.0f, 3.5f, 2.0f, 1.0f, 0.5f)),
    ACOUSTIC_WARM("Acoustic Warmth", listOf(2.5f, 2.0f, 1.5f, 1.0f, 0.5f, 0f, 0.5f, 1.5f, 2.0f, 1.0f)),
    ELECTRONIC("Electronic", listOf(4.5f, 4.0f, 2.0f, 0f, -1.5f, 1.0f, 2.5f, 3.5f, 4.5f, 4.0f)),
    CLASSICAL("Orchestral", listOf(2.0f, 1.5f, 0.5f, 0f, 0f, 0f, 1.0f, 2.0f, 2.5f, 3.0f)),
    ROCK("Rock Stage", listOf(3.5f, 2.5f, 1.0f, -0.5f, -1.0f, 0.5f, 2.5f, 3.5f, 3.5f, 3.0f)),
    LATE_NIGHT("Late Night", listOf(3.0f, 2.5f, 1.5f, 1.0f, 0.5f, 1.0f, 1.5f, 1.0f, 0f, -1.0f)),
    CUSTOM("Custom Curve", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
}

enum class CrossfeedMode(val displayName: String, val description: String) {
    OFF("Off", "Pure discrete stereo L/R"),
    NATURAL("Bauer Natural", "Subtle acoustic speaker bleed for headphones"),
    MEIER("Studio Monitor", "Warm near-field studio monitor imaging"),
    WIDE_STAGE("Binaural Stage", "Enhanced spatial depth and phase ambience"),
}

enum class ReplayGainMode(val displayName: String) {
    OFF("Off"),
    TRACK("Track Gain"),
    ALBUM("Album Gain"),
}

data class DspSettings(
    val masterBypass: Boolean = false,
    val eqEnabled: Boolean = true,
    val toneEnabled: Boolean = true,
    val activePreset: EqPreset = EqPreset.STUDIO_MASTER,
    val eqBandsDb: List<Float> = EqPreset.STUDIO_MASTER.bandsDb,
    val preAmpDb: Float = 0.0f,
    val bassBoostStrength: Float = 0.22f,
    val bassBoostFreqHz: Int = 75,
    val trebleStrength: Float = 0.12f,
    val trebleFreqHz: Int = 8000,
    val spatialWidth: Float = 1.10f,
    val crossfeedMode: CrossfeedMode = CrossfeedMode.NATURAL,
    val crossfeedStrength: Float = 0.28f,
    val reverbMix: Float = 0.0f,
    val reverbRoomSize: Float = 0.45f,
    val balance: Float = 0.0f,
    val monoDownmix: Boolean = false,
    val swapChannels: Boolean = false,
    val limiterEnabled: Boolean = true,
    val limiterCeilingDb: Float = -0.3f,
    val replayGainMode: ReplayGainMode = ReplayGainMode.TRACK,
    val replayGainPreAmpDb: Float = 0.0f,
    val hardwareSpatializerEnabled: Boolean = true,
    val ditherEnabled: Boolean = true,
) {
    companion object {
        val EQ_FREQUENCIES_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        val EQ_LABELS = listOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")
    }
}

data class AudioTelemetry(
    val spectrumBands: List<Float> = List(32) { 0f },
    val leftPeakDb: Float = -60f,
    val rightPeakDb: Float = -60f,
    val gainReductionDb: Float = 0f,
    val activeSampleRateHz: Int = 48_000,
    val activeChannels: Int = 2,
    val isFloat32Active: Boolean = true,
    val activeDecoderName: String = "Standby",
    val audioSessionId: Int = 0,
)
