package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.DspStudioScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SondraTheme

enum class SondraDestination(val label: String) {
    LIBRARY("Library"),
    DSP("DSP"),
    SETTINGS("Settings"),
}

@UnstableApi
@Composable
fun SondraApp(
    viewModel: SondraViewModel,
) {
    val context = LocalContext.current
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val dspSettings by viewModel.dspSettings.collectAsStateWithLifecycle()
    val hardwareSnapshot by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val tracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val libraryTab by viewModel.libraryTab.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var currentDestination by remember { mutableStateOf(SondraDestination.LIBRARY) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var openAudioEngineSettings by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> viewModel.onPermissionResult(granted) }
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            viewModel.updateAppSettings { it.copy(showMediaNotification = granted) }
        }
    )

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris -> viewModel.importSafFiles(uris) }
    )

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri -> viewModel.importSafFolder(uri) }
    )

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri -> viewModel.exportSettingsToUri(uri) }
    )

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> viewModel.importSettingsFromUri(uri) }
    )

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionResult(granted)
    }

    LaunchedEffect(playbackState.playbackError) {
        playbackState.playbackError?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.playerController.clearError()
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    SondraTheme(
        themeMode = appSettings.themeMode,
        accentPalette = appSettings.accentPalette,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 720.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useNavRail && !showNowPlaying) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                progressFlow = viewModel.progressState,
                                swipeEnabled = appSettings.miniPlayerSwipeSkip,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onOpenDsp = { currentDestination = SondraDestination.DSP },
                                onPlayPause = { viewModel.playerController.playPause() },
                                onNext = { viewModel.playerController.next() },
                                onPrevious = { viewModel.playerController.previous() },
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets(0),
                                modifier = Modifier.height(64.dp),
                            ) {
                                SondraDestination.entries.forEach { dest ->
                                    NavigationBarItem(
                                        selected = currentDestination == dest,
                                        onClick = { currentDestination = dest },
                                        alwaysShowLabel = false,
                                        icon = {
                                            Icon(
                                                imageVector = when (dest) {
                                                    SondraDestination.LIBRARY -> Icons.Rounded.LibraryMusic
                                                    SondraDestination.DSP -> Icons.Rounded.GraphicEq
                                                    SondraDestination.SETTINGS -> Icons.Rounded.Settings
                                                },
                                                contentDescription = dest.label,
                                            )
                                        },
                                        modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail && !showNowPlaying) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            SondraDestination.entries.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentDestination == dest,
                                    onClick = { currentDestination = dest },
                                    alwaysShowLabel = false,
                                    icon = {
                                        Icon(
                                            imageVector = when (dest) {
                                                SondraDestination.LIBRARY -> Icons.Rounded.LibraryMusic
                                                SondraDestination.DSP -> Icons.Rounded.GraphicEq
                                                SondraDestination.SETTINGS -> Icons.Rounded.Settings
                                            },
                                            contentDescription = dest.label,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (currentDestination) {
                            SondraDestination.LIBRARY -> LibraryScreen(
                                tracks = tracks,
                                albums = albums,
                                artists = artists,
                                folders = folders,
                                currentTrackId = playbackState.currentTrack?.id,
                                isPlaying = playbackState.isPlaying,
                                isScanning = isScanning,
                                hasAudioPermission = hasAudioPermission,
                                searchQuery = searchQuery,
                                activeTab = libraryTab,
                                settings = appSettings,
                                onSearchChange = viewModel::setSearchQuery,
                                onTabSelected = viewModel::setLibraryTab,
                                onPlayTrack = viewModel::playTrackFromList,
                                onShuffleAll = { list ->
                                    if (list.isNotEmpty()) {
                                        viewModel.playTrackFromList(list.shuffled(), 0)
                                    }
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onRequestPermission = { audioPermissionLauncher.launch(audioPermission) },
                                onRescan = viewModel::rescanLibrary,
                                onPickFiles = { pickFilesLauncher.launch(arrayOf("audio/*", "*/*")) },
                                onPickFolder = { pickFolderLauncher.launch(null) },
                                onSortChange = { option, asc ->
                                    viewModel.updateAppSettings { it.copy(sortOption = option, sortAscending = asc) }
                                },
                            )
                            SondraDestination.DSP -> DspStudioScreen(
                                dsp = dspSettings,
                                telemetryFlow = viewModel.telemetry,
                                hardwareSnapshot = hardwareSnapshot,
                                onOpenOutputSettings = {
                                    openAudioEngineSettings = true
                                    currentDestination = SondraDestination.SETTINGS
                                },
                                onUpdateDsp = viewModel::updateDspSettings,
                                onSelectPreset = viewModel::selectEqPreset,
                                onUpdateBand = viewModel::updateEqBand,
                                onResetDsp = viewModel::resetDsp,
                            )
                            SondraDestination.SETTINGS -> SettingsScreen(
                                settings = appSettings,
                                dsp = dspSettings,
                                hardwareSnapshot = hardwareSnapshot,
                                initialOpenAudioEngine = openAudioEngineSettings,
                                onConsumedInitialOpenAudioEngine = { openAudioEngineSettings = false },
                                onUpdateAppSettings = viewModel::updateAppSettings,
                                onUpdateDspSettings = viewModel::updateDspSettings,
                                onPickSafFolder = { pickFolderLauncher.launch(null) },
                                onRemoveSafFolder = viewModel::removeSafFolder,
                                onRescanLibrary = viewModel::rescanLibrary,
                                onExportBackup = { exportBackupLauncher.launch("sondra_backup_v${com.example.BuildConfig.APP_VERSION_NAME}.json") },
                                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                onClearArtCache = viewModel::clearArtCache,
                                onResetAudioEngine = viewModel::resetAudioEngine,
                                onResetDsp = viewModel::resetDsp,
                                onResetPlayback = viewModel::resetPlayback,
                                onResetHeadsetAndMedia = viewModel::resetHeadsetAndMedia,
                                onResetLibraryPreferences = viewModel::resetLibraryPreferences,
                                onResetLookAndFeel = viewModel::resetLookAndFeel,
                                onResetAllSettings = viewModel::resetAllSettings,
                                onNotificationEnabledRequest = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            viewModel.updateAppSettings { it.copy(showMediaNotification = true) }
                                        } else {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    } else {
                                        viewModel.updateAppSettings { it.copy(showMediaNotification = enable) }
                                    }
                                },
                            )
                        }

                        if (useNavRail && !showNowPlaying && playbackState.currentTrack != null) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                progressFlow = viewModel.progressState,
                                swipeEnabled = appSettings.miniPlayerSwipeSkip,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onOpenDsp = { currentDestination = SondraDestination.DSP },
                                onPlayPause = { viewModel.playerController.playPause() },
                                onNext = { viewModel.playerController.next() },
                                onPrevious = { viewModel.playerController.previous() },
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showNowPlaying,
                enter = slideInVertically(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it },
                ),
                exit = slideOutVertically(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    targetOffsetY = { it },
                ),
            ) {
                NowPlayingScreen(
                    playbackState = playbackState,
                    progressFlow = viewModel.progressState,
                    settings = appSettings,
                    onDismiss = { showNowPlaying = false },
                    onPlayPause = { viewModel.playerController.playPause() },
                    onNext = { viewModel.playerController.next() },
                    onPrevious = { viewModel.playerController.previous() },
                    onSeek = { viewModel.playerController.seekTo(it) },
                    onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                    onCycleRepeat = { viewModel.playerController.cycleRepeatMode() },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onOpenDsp = {
                        showNowPlaying = false
                        currentDestination = SondraDestination.DSP
                    },
                    onJumpToQueueIndex = { viewModel.playerController.jumpToQueueIndex(it) },
                    onSetSleepTimer = { viewModel.playerController.setSleepTimer(it) },
                    onUpdateSpeedPitch = { spd, pitch ->
                        viewModel.updateAppSettings { it.copy(playbackSpeed = spd, playbackPitch = pitch) }
                    },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }
        }
    }
}
