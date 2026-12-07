package com.example.data.model

import android.net.Uri

data class AudioTrack(
    val id: String,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val formatLabel: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val channelCount: Int,
    val folderPath: String,
    val folderName: String,
    val albumArtUri: Uri? = null,
    val dateAddedSec: Long = 0L,
    val trackNumber: Int = 0,
    val isSafImported: Boolean = false,
) {
    val isHiRes: Boolean
        get() = sampleRateHz >= 48_000 && (bitDepth >= 24 || formatLabel in HI_RES_FORMATS)

    val isLossless: Boolean
        get() = formatLabel in LOSSLESS_FORMATS

    val technicalBadge: String
        get() = buildString {
            append(formatLabel)
            if (sampleRateHz > 0) {
                val khz = sampleRateHz / 1000.0
                val formattedKhz = if (khz % 1.0 == 0.0) "${khz.toInt()}" else String.format(java.util.Locale.US, "%.1f", khz)
                append(" • ${formattedKhz}kHz")
            }
            if (bitDepth > 0) {
                append(" • ${bitDepth}bit")
            } else if (bitrateKbps > 0) {
                append(" • ${bitrateKbps}k")
            }
        }

    val fullSpecLine: String
        get() = buildList {
            add(formatLabel)
            if (sampleRateHz > 0) add("${String.format(java.util.Locale.US, "%.1f", sampleRateHz / 1000.0)} kHz")
            if (bitDepth > 0) add("${bitDepth}-bit")
            if (bitrateKbps > 0) add("$bitrateKbps kbps")
            add(
                when (channelCount) {
                    1 -> "Mono"
                    2 -> "Stereo"
                    6 -> "5.1 Surround"
                    8 -> "7.1 Surround"
                    else -> if (channelCount > 0) "${channelCount}ch" else "Stereo"
                }
            )
        }.joinToString(" • ")

    companion object {
        val LOSSLESS_FORMATS = setOf("FLAC", "ALAC", "WAV", "AIFF", "APE", "WV", "DSF", "DFF", "PCM", "TAK", "TTA")
        val HI_RES_FORMATS = setOf("FLAC", "ALAC", "WAV", "AIFF", "DSF", "DFF", "WV", "APE")

        val SUPPORTED_EXTENSIONS = setOf(
            "mp3", "flac", "wav", "aac", "m4a", "ogg", "oga", "opus",
            "alac", "aiff", "aif", "aifc", "wma", "ape", "wv", "dsf",
            "dff", "ac3", "eac3", "dts", "mka", "webm", "amr", "3gp",
            "mp2", "mp1", "caf", "tak", "tta", "mpc", "spx", "pcm"
        )
    }
}

data class AlbumGroup(
    val name: String,
    val artist: String,
    val tracks: List<AudioTrack>,
    val artUri: Uri?,
)

data class ArtistGroup(
    val name: String,
    val tracks: List<AudioTrack>,
    val albumCount: Int,
)

data class FolderGroup(
    val path: String,
    val name: String,
    val tracks: List<AudioTrack>,
)
