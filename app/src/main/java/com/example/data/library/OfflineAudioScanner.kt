package com.example.data.library

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.model.AppSettings
import com.example.data.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class OfflineAudioScanner(private val context: Context) {

    suspend fun scanLibrary(
        hasAudioPermission: Boolean,
        settings: AppSettings,
    ): List<AudioTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<AudioTrack>()
        val seenIds = mutableSetOf<String>()

        if (hasAudioPermission) {
            scanMediaStore(settings, tracks, seenIds)
        }

        // Scan persisted SAF folders
        for (treeUriStr in settings.safTreeUris) {
            runCatching {
                val treeUri = Uri.parse(treeUriStr)
                scanDocumentTree(treeUri, settings, tracks, seenIds)
            }
        }

        // Scan individually picked SAF audio files
        for (fileUriStr in settings.safFileUris) {
            runCatching {
                val fileUri = Uri.parse(fileUriStr)
                val id = "saf_${fileUriStr.hashCode()}"
                if (id !in seenIds) {
                    extractSafTrack(fileUri, id, "Imported Files", settings)?.let { track ->
                        seenIds.add(id)
                        tracks.add(track)
                    }
                }
            }
        }

        tracks
    }

    private fun scanMediaStore(
        settings: AppSettings,
        out: MutableList<AudioTrack>,
        seenIds: MutableSet<String>,
    ) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.TRACK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.BITRATE)
            }
        }.toTypedArray()

        val minMs = settings.minTrackDurationSec * 1000L
        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(minMs.toString())

        context.contentResolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Audio.Media.TITLE} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val displayCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            }
            val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
            } else -1

            val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

            while (cursor.moveToNext()) {
                val idNum = cursor.getLong(idCol)
                val id = "ms_$idNum"
                if (id in seenIds) continue

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    idNum
                )
                val displayName = cursor.getString(displayCol).orEmpty()
                val rawTitle = cursor.getString(titleCol).orEmpty()
                val rawArtist = cursor.getString(artistCol).orEmpty()
                val rawAlbum = cursor.getString(albumCol).orEmpty()
                val albumId = cursor.getLong(albumIdCol)
                val durationMs = cursor.getLong(durationCol)
                val sizeBytes = cursor.getLong(sizeCol)
                if (sizeBytes > 0L && sizeBytes < settings.minFileSizeKb * 1024L) continue
                val mimeType = cursor.getString(mimeCol).orEmpty()
                val dateAdded = cursor.getLong(dateCol)
                val trackNo = cursor.getInt(trackCol)
                val rawPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                if (settings.ignoreVoiceNotes && (rawPath.contains("WhatsApp", true) || rawPath.contains("Recordings", true) || rawPath.contains("Voice", true) || rawPath.contains("Ringtones", true))) {
                    continue
                }
                val rawBitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0

                val ext = displayName.substringAfterLast('.', "").lowercase()
                val formatLabel = resolveFormatLabel(ext, mimeType)

                val (parsedTitle, parsedArtist) = if (settings.parseFilenameMetadata) {
                    parseDisplayMeta(rawTitle, rawArtist, displayName)
                } else {
                    (rawTitle.ifBlank { displayName.substringBeforeLast('.') } to rawArtist.ifBlank { "Unknown Artist" })
                }

                val folderPath = rawPath.trimEnd('/').ifBlank { "Device Storage" }
                val folderName = folderPath.substringAfterLast('/').ifBlank { "Music" }
                val artUri = if (albumId > 0) ContentUris.withAppendedId(albumArtBaseUri, albumId) else null
                val estKbps = if (rawBitrate > 0) rawBitrate / 1000
                else if (durationMs > 0) ((sizeBytes * 8L) / durationMs).toInt().coerceAtLeast(0) else 0

                seenIds.add(id)
                out.add(
                    AudioTrack(
                        id = id,
                        uri = contentUri,
                        title = parsedTitle,
                        artist = parsedArtist,
                        album = rawAlbum.takeUnless { it.isBlank() || it == "<unknown>" } ?: folderName,
                        durationMs = durationMs,
                        sizeBytes = sizeBytes,
                        mimeType = mimeType.ifBlank { "audio/*" },
                        formatLabel = formatLabel,
                        bitrateKbps = estKbps,
                        sampleRateHz = if (formatLabel in AudioTrack.LOSSLESS_FORMATS) 44_100 else 44_100,
                        bitDepth = if (formatLabel in setOf("FLAC", "ALAC", "WAV", "AIFF")) 16 else 0,
                        channelCount = 2,
                        folderPath = folderPath,
                        folderName = folderName,
                        albumArtUri = artUri,
                        dateAddedSec = dateAdded,
                        trackNumber = trackNo,
                        isSafImported = false,
                    )
                )
            }
        }
    }

    private fun scanDocumentTree(
        treeUri: Uri,
        settings: AppSettings,
        out: MutableList<AudioTrack>,
        seenIds: MutableSet<String>,
    ) {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(rootDocId to (rootDocId.substringAfterLast('/').ifBlank { "Imported Folder" }))

        while (queue.isNotEmpty()) {
            val (docId, folderName) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext()) {
                    val childId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        queue.add(childId to name.ifBlank { folderName })
                    } else {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (mime.startsWith("audio/") || ext in AudioTrack.SUPPORTED_EXTENSIONS) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            val trackId = "saf_${docUri.toString().hashCode()}"
                            if (trackId !in seenIds) {
                                extractSafTrack(
                                    uri = docUri,
                                    id = trackId,
                                    folderName = folderName,
                                    settings = settings,
                                    knownDisplayName = name,
                                    knownMime = mime,
                                    knownSize = size
                                )?.let { track ->
                                    if (track.durationMs >= settings.minTrackDurationSec * 1000L || track.durationMs == 0L) {
                                        seenIds.add(trackId)
                                        out.add(track)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun extractSafTrack(
        uri: Uri,
        id: String,
        folderName: String,
        settings: AppSettings,
        knownDisplayName: String? = null,
        knownMime: String? = null,
        knownSize: Long? = null,
    ): AudioTrack? {
        var displayName = knownDisplayName ?: ""
        var sizeBytes = knownSize ?: 0L
        if (displayName.isBlank() || sizeBytes == 0L) {
            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && displayName.isBlank()) displayName = c.getString(nameIdx).orEmpty()
                        if (sizeIdx >= 0 && sizeBytes == 0L) sizeBytes = c.getLong(sizeIdx)
                    }
                }
            }
        }
        val mime = knownMime?.takeIf { it.isNotBlank() } ?: context.contentResolver.getType(uri).orEmpty()
        val ext = displayName.substringAfterLast('.', "").lowercase()
        if (!mime.startsWith("audio/") && ext !in AudioTrack.SUPPORTED_EXTENSIONS) {
            return null
        }

        val retriever = MediaMetadataRetriever()
        var title = ""
        var artist = ""
        var album = ""
        var durationMs = 0L
        var bitrateKbps = 0
        var sampleRateHz = 44_100
        var bitDepth = 0
        var artUri: Uri? = null

        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            bitrateKbps = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                sampleRateHz = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 44_100
                bitDepth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() ?: 0
            }
            if (settings.preferEmbeddedArtwork) {
                retriever.embeddedPicture?.let { artBytes ->
                    artUri = cacheEmbeddedArtwork(id, artBytes)
                }
            }
        } catch (_: Exception) {
            // Exotic formats like DSF/APE/WV may not be probed by MediaMetadataRetriever,
            // but Nextlib FFmpeg will decode them cleanly at playback time!
        } finally {
            runCatching { retriever.release() }
        }

        val formatLabel = resolveFormatLabel(ext, mime)
        val (parsedTitle, parsedArtist) = if (settings.parseFilenameMetadata) {
            parseDisplayMeta(title, artist, displayName)
        } else {
            (title.ifBlank { displayName.substringBeforeLast('.').ifBlank { "Audio Track" } } to artist.ifBlank { "Unknown Artist" })
        }

        return AudioTrack(
            id = id,
            uri = uri,
            title = parsedTitle,
            artist = parsedArtist,
            album = album.ifBlank { folderName },
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            mimeType = mime.ifBlank { "audio/*" },
            formatLabel = formatLabel,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            channelCount = 2,
            folderPath = folderName,
            folderName = folderName,
            albumArtUri = artUri,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            isSafImported = true,
        )
    }

    fun clearArtCache() {
        runCatching {
            File(context.cacheDir, "sondra_art").deleteRecursively()
        }
    }

    private fun cacheEmbeddedArtwork(trackId: String, bytes: ByteArray): Uri? {
        return runCatching {
            val artDir = File(context.cacheDir, "sondra_art").apply { mkdirs() }
            val artFile = File(artDir, "$trackId.jpg")
            if (!artFile.exists()) {
                FileOutputStream(artFile).use { it.write(bytes) }
            }
            Uri.fromFile(artFile)
        }.getOrNull()
    }

    private fun parseDisplayMeta(rawTitle: String, rawArtist: String, displayName: String): Pair<String, String> {
        val cleanArtist = rawArtist.takeUnless { it.isBlank() || it == "<unknown>" }
        val cleanTitle = rawTitle.takeUnless { it.isBlank() || it == "<unknown>" }
        if (cleanTitle != null && cleanArtist != null) {
            return cleanTitle to cleanArtist
        }
        val baseName = displayName.substringBeforeLast('.').ifBlank { cleanTitle ?: "Audio Track" }
        val splitIdx = baseName.indexOf(" - ")
        return if (splitIdx > 0 && cleanArtist == null) {
            val parsedArtist = baseName.substring(0, splitIdx).trim()
            val parsedTitle = baseName.substring(splitIdx + 3).trim()
            (cleanTitle ?: parsedTitle.ifBlank { baseName }) to parsedArtist.ifBlank { "Unknown Artist" }
        } else {
            (cleanTitle ?: baseName) to (cleanArtist ?: "Unknown Artist")
        }
    }

    private fun resolveFormatLabel(ext: String, mime: String): String {
        if (ext.isNotBlank() && ext in AudioTrack.SUPPORTED_EXTENSIONS) {
            return when (ext) {
                "oga" -> "OGG"
                "aif", "aifc" -> "AIFF"
                "m4a" -> "M4A"
                "3gp" -> "AMR/3GP"
                else -> ext.uppercase()
            }
        }
        return when {
            mime.contains("flac") -> "FLAC"
            mime.contains("alac") -> "ALAC"
            mime.contains("wav") || mime.contains("wave") -> "WAV"
            mime.contains("aiff") -> "AIFF"
            mime.contains("opus") -> "OPUS"
            mime.contains("vorbis") || mime.contains("ogg") -> "OGG"
            mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
            mime.contains("mp4") || mime.contains("aac") -> "AAC"
            mime.contains("wma") || mime.contains("ms-wma") -> "WMA"
            mime.contains("ac3") -> "AC3"
            mime.contains("eac3") -> "EAC3"
            mime.contains("dts") -> "DTS"
            mime.contains("matroska") -> "MKA"
            else -> "AUDIO"
        }
    }
}
