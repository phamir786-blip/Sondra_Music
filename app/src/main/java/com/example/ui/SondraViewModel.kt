package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.audio.PlaybackProgress
import com.example.audio.PlaybackUiState
import com.example.audio.ServiceBridge
import com.example.audio.SondraPlayerController
import com.example.data.library.OfflineAudioScanner
import com.example.data.model.AlbumGroup
import com.example.data.model.AppSettings
import com.example.data.model.ArtistGroup
import com.example.data.model.AudioTelemetry
import com.example.data.model.AudioTrack
import com.example.data.model.DspSettings
import com.example.data.model.EqPreset
import com.example.data.model.FolderGroup
import com.example.data.model.HardwareOutputSnapshot
import com.example.data.model.LibrarySortOption
import com.example.data.preferences.SondraPreferencesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
    TRACKS("Tracks"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
    FAVORITES("Favorites"),
}

@UnstableApi
class SondraViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = SondraPreferencesRepository(application)
    private val scanner = OfflineAudioScanner(application)
    val playerController = SondraPlayerController(application, viewModelScope)

    val appSettings: StateFlow<AppSettings> = prefsRepo.appSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _dspSettings = MutableStateFlow(DspSettings())
    val dspSettings: StateFlow<DspSettings> = _dspSettings.asStateFlow()
    private var dspPersistJob: Job? = null
    private var restoredLastTrack = false

    val playbackState: StateFlow<PlaybackUiState> = playerController.state
    val progressState: StateFlow<PlaybackProgress> = playerController.progress

    private val _telemetry = MutableStateFlow(AudioTelemetry())
    val telemetry: StateFlow<AudioTelemetry> = _telemetry.asStateFlow()

    private val _hardwareSnapshot = MutableStateFlow(HardwareOutputSnapshot())
    val hardwareSnapshot: StateFlow<HardwareOutputSnapshot> = _hardwareSnapshot.asStateFlow()

    private val _rawTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _libraryTab = MutableStateFlow(LibraryTab.TRACKS)
    val libraryTab: StateFlow<LibraryTab> = _libraryTab.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(false)
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val filteredTracks: StateFlow<List<AudioTrack>> = combine(
        _rawTracks,
        _searchQuery,
        _libraryTab,
        appSettings,
    ) { tracks, query, tab, settings ->
        var list = if (tab == LibraryTab.FAVORITES) {
            tracks.filter { it.id in settings.favoriteTrackIds }
        } else {
            tracks
        }

        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            list = list.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q) ||
                    it.formatLabel.lowercase().contains(q) ||
                    it.folderName.lowercase().contains(q)
            }
        }

        val comparator: Comparator<AudioTrack> = when (settings.sortOption) {
            LibrarySortOption.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            LibrarySortOption.ARTIST -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist }
            LibrarySortOption.ALBUM -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.album }
            LibrarySortOption.FORMAT_QUALITY -> compareByDescending<AudioTrack> { it.isHiRes }
                .thenByDescending { it.isLossless }
                .thenByDescending { it.bitrateKbps }
            LibrarySortOption.DURATION -> compareBy { it.durationMs }
            LibrarySortOption.DATE_ADDED -> compareBy { it.dateAddedSec }
            LibrarySortOption.SIZE -> compareBy { it.sizeBytes }
        }
        val sorted = list.sortedWith(comparator)
        if (settings.sortAscending) sorted else sorted.reversed()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<AlbumGroup>> = filteredTracks.combine(appSettings) { tracks, _ ->
        tracks.groupBy { it.album }
            .map { (albumName, items) ->
                AlbumGroup(
                    name = albumName,
                    artist = items.firstOrNull()?.artist ?: "Unknown Artist",
                    tracks = items.sortedBy { it.trackNumber },
                    artUri = items.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                )
            }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<ArtistGroup>> = filteredTracks.combine(appSettings) { tracks, _ ->
        tracks.groupBy { it.artist }
            .map { (artistName, items) ->
                ArtistGroup(
                    name = artistName,
                    tracks = items,
                    albumCount = items.map { it.album }.distinct().size,
                )
            }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderGroup>> = filteredTracks.combine(appSettings) { tracks, _ ->
        tracks.groupBy { it.folderPath }
            .map { (path, items) ->
                FolderGroup(
                    path = path,
                    name = items.firstOrNull()?.folderName ?: path,
                    tracks = items,
                )
            }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        playerController.connect()
        viewModelScope.launch {
            prefsRepo.ensureSchemaMigrated()
            val initialDsp = prefsRepo.dspSettingsFlow.first()
            _dspSettings.value = initialDsp
            ServiceBridge.pushLiveDsp(initialDsp)
        }
        viewModelScope.launch {
            appSettings.collect { settings ->
                playerController.updateRuntimeOptions(
                    showArtwork = settings.showLockscreenArtwork,
                    crossfadeSec = settings.crossfadeSeconds,
                    fadePlayPause = settings.fadeOnPlayPause,
                )
            }
        }
        viewModelScope.launch {
            playbackState.collect { st ->
                val track = st.currentTrack
                if (track != null && appSettings.value.resumeOnLaunch && track.id != appSettings.value.lastTrackId) {
                    prefsRepo.updateAppSettings {
                        it.copy(lastTrackId = track.id, lastPositionMs = progressState.value.positionMs)
                    }
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val flow = ServiceBridge.getTelemetryFlow()
                if (flow != null) {
                    flow.collect { _telemetry.value = it }
                } else {
                    delay(400)
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val hwFlow = ServiceBridge.getHardwareSnapshotFlow()
                if (hwFlow != null) {
                    hwFlow.collect { _hardwareSnapshot.value = it }
                } else {
                    delay(400)
                }
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _hasAudioPermission.value = granted
        if (appSettings.value.autoScanOnLaunch || granted) {
            rescanLibrary()
        }
    }

    fun rescanLibrary() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            runCatching {
                val scanned = scanner.scanLibrary(_hasAudioPermission.value, appSettings.value)
                _rawTracks.value = scanned
                val settings = appSettings.value
                if (!restoredLastTrack && settings.resumeOnLaunch && playbackState.value.currentTrack == null && settings.lastTrackId.isNotBlank()) {
                    restoredLastTrack = true
                    val idx = scanned.indexOfFirst { it.id == settings.lastTrackId }
                    if (idx >= 0) {
                        playerController.prepareQueuePaused(scanned, idx, settings.lastPositionMs)
                    }
                }
            }
            _isScanning.value = false
        }
    }

    fun importSafFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val cr = getApplication<Application>().contentResolver
        viewModelScope.launch {
            uris.forEach { uri ->
                runCatching {
                    cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            prefsRepo.updateAppSettings { current ->
                current.copy(safFileUris = current.safFileUris + uris.map { it.toString() })
            }
            rescanLibrary()
        }
    }

    fun importSafFolder(treeUri: Uri?) {
        if (treeUri == null) return
        val cr = getApplication<Application>().contentResolver
        viewModelScope.launch {
            runCatching {
                cr.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            prefsRepo.updateAppSettings { current ->
                current.copy(safTreeUris = current.safTreeUris + treeUri.toString())
            }
            rescanLibrary()
        }
    }

    fun openExternalAudioUri(uri: Uri) {
        viewModelScope.launch {
            val id = "ext_${uri.toString().hashCode()}"
            val track = scanner.extractSafTrack(uri, id, "External Audio", appSettings.value)
            if (track != null) {
                val existing = _rawTracks.value.filterNot { it.id == track.id }
                _rawTracks.value = listOf(track) + existing
                playerController.playQueue(listOf(track), 0)
            }
        }
    }

    fun removeSafFolder(uriStr: String) {
        viewModelScope.launch {
            prefsRepo.updateAppSettings { current ->
                current.copy(safTreeUris = current.safTreeUris - uriStr)
            }
            rescanLibrary()
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setLibraryTab(tab: LibraryTab) {
        _libraryTab.value = tab
    }

    fun playTrackFromList(tracks: List<AudioTrack>, index: Int) {
        playerController.playQueue(tracks, index)
    }

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch {
            prefsRepo.updateAppSettings { current ->
                val updated = if (trackId in current.favoriteTrackIds) {
                    current.favoriteTrackIds - trackId
                } else {
                    current.favoriteTrackIds + trackId
                }
                current.copy(favoriteTrackIds = updated)
            }
        }
    }

    fun updateAppSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { prefsRepo.updateAppSettings(transform) }
    }

    fun updateDspSettings(transform: (DspSettings) -> DspSettings) {
        val next = transform(_dspSettings.value)
        _dspSettings.value = next
        ServiceBridge.pushLiveDsp(next)
        dspPersistJob?.cancel()
        dspPersistJob = viewModelScope.launch {
            delay(160L)
            prefsRepo.updateDspSettings { next }
        }
    }

    fun selectEqPreset(preset: EqPreset) {
        updateDspSettings {
            it.copy(
                activePreset = preset,
                eqBandsDb = preset.bandsDb,
                eqEnabled = true,
            )
        }
    }

    fun updateEqBand(index: Int, gainDb: Float) {
        updateDspSettings { current ->
            val updated = current.eqBandsDb.toMutableList()
            if (index in updated.indices) {
                updated[index] = gainDb.coerceIn(-15f, 15f)
            }
            current.copy(
                activePreset = EqPreset.CUSTOM,
                eqBandsDb = updated,
                eqEnabled = true,
            )
        }
    }

    fun resetAudioEngine() {
        viewModelScope.launch {
            prefsRepo.resetAudioEngineSettings()
            _statusMessage.value = "Audio engine defaults restored"
        }
    }

    fun resetDsp() {
        dspPersistJob?.cancel()
        val defaults = DspSettings()
        _dspSettings.value = defaults
        ServiceBridge.pushLiveDsp(defaults)
        viewModelScope.launch {
            prefsRepo.resetDspSettings()
            _statusMessage.value = "DSP & Equalizer defaults restored"
        }
    }

    fun resetPlayback() {
        viewModelScope.launch {
            prefsRepo.resetPlaybackSettings()
            _statusMessage.value = "Playback defaults restored"
        }
    }

    fun resetHeadsetAndMedia() {
        viewModelScope.launch {
            prefsRepo.resetHeadsetAndMediaSettings()
            _statusMessage.value = "Headset & notification defaults restored"
        }
    }

    fun resetLibraryPreferences() {
        viewModelScope.launch {
            prefsRepo.resetLibraryPreferences()
            rescanLibrary()
            _statusMessage.value = "Library scan & sort defaults restored"
        }
    }

    fun resetLookAndFeel() {
        viewModelScope.launch {
            prefsRepo.resetLookAndFeelSettings()
            _statusMessage.value = "Look & feel defaults restored"
        }
    }

    fun clearArtCache() {
        scanner.clearArtCache()
        rescanLibrary()
        _statusMessage.value = "Album art cache cleared"
    }

    fun resetAllSettings() {
        dspPersistJob?.cancel()
        val defaults = DspSettings()
        _dspSettings.value = defaults
        ServiceBridge.pushLiveDsp(defaults)
        viewModelScope.launch {
            prefsRepo.resetAllSettings()
            scanner.clearArtCache()
            rescanLibrary()
            _statusMessage.value = "All Sondra settings reset to factory defaults"
        }
    }

    fun exportSettingsToUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val ok = runCatching {
                val json = prefsRepo.exportToJson(appSettings.value, _dspSettings.value)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.isSuccess
            _statusMessage.value = if (ok) "Settings backup exported" else "Failed to export backup"
        }
    }

    fun importSettingsFromUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val text = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            val imported = text?.let { prefsRepo.importFromJson(it) }
            if (imported != null) {
                _dspSettings.value = imported.second
                ServiceBridge.pushLiveDsp(imported.second)
                rescanLibrary()
                _statusMessage.value = "Settings backup restored"
            } else {
                _statusMessage.value = "Invalid Sondra backup file"
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    override fun onCleared() {
        playerController.disconnect()
        super.onCleared()
    }
}
