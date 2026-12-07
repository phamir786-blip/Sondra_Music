package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AlbumGroup
import com.example.data.model.AppSettings
import com.example.data.model.ArtistGroup
import com.example.data.model.AudioTrack
import com.example.data.model.FolderGroup
import com.example.data.model.LibrarySortOption
import com.example.ui.LibraryTab
import com.example.ui.components.SondraAlbumArt
import java.util.Locale

@Composable
fun LibraryScreen(
    tracks: List<AudioTrack>,
    albums: List<AlbumGroup>,
    artists: List<ArtistGroup>,
    folders: List<FolderGroup>,
    currentTrackId: String?,
    isPlaying: Boolean,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    searchQuery: String,
    activeTab: LibraryTab,
    settings: AppSettings,
    onSearchChange: (String) -> Unit,
    onTabSelected: (LibraryTab) -> Unit,
    onPlayTrack: (List<AudioTrack>, Int) -> Unit,
    onShuffleAll: (List<AudioTrack>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onSortChange: (LibrarySortOption, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedGroupTitle by remember { mutableStateOf<String?>(null) }
    var selectedGroupTracks by remember { mutableStateOf<List<AudioTrack>?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }

    if (selectedGroupTracks != null) {
        BackHandler {
            selectedGroupTracks = null
            selectedGroupTitle = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (selectedGroupTracks != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(onClick = {
                        selectedGroupTracks = null
                        selectedGroupTitle = null
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = selectedGroupTitle.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sondra",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "${activeTab.label} · ${tracks.size}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedGroupTracks == null) {
                    IconButton(
                        onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) onSearchChange("")
                        },
                        modifier = Modifier.testTag("toggle_search_btn"),
                    ) {
                        Icon(
                            imageVector = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search_library),
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("library_more_btn"),
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Library options")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (selectedGroupTracks == null) {
                            DropdownMenuItem(
                                text = { Text("Sort By (${settings.sortOption.displayName})") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    sortMenuExpanded = true
                                },
                            )
                            HorizontalDivider()
                        }
                        DropdownMenuItem(
                            text = { Text("Import Audio Files") },
                            leadingIcon = { Icon(Icons.Rounded.AudioFile, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPickFiles()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Add Music Folder") },
                            leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPickFolder()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Rescan Library") },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRescan()
                            },
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        LibrarySortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    val indicator = if (settings.sortOption == option) {
                                        if (settings.sortAscending) " ↑" else " ↓"
                                    } else ""
                                    Text("${option.displayName}$indicator")
                                },
                                onClick = {
                                    val nextAsc = if (settings.sortOption == option) !settings.sortAscending else true
                                    onSortChange(option, nextAsc)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = isScanning) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        AnimatedVisibility(visible = searchVisible && selectedGroupTracks == null) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("library_search_input"),
                placeholder = { Text("Filter tracks, artists, formats...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }

        if (selectedGroupTracks == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LibraryTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val icon = when (tab) {
                        LibraryTab.TRACKS -> Icons.Rounded.MusicNote
                        LibraryTab.ALBUMS -> Icons.Rounded.Album
                        LibraryTab.ARTISTS -> Icons.Rounded.Person
                        LibraryTab.FOLDERS -> Icons.Rounded.Folder
                        LibraryTab.FAVORITES -> Icons.Rounded.Favorite
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable { onTabSelected(tab) }
                            .padding(vertical = 8.dp)
                            .testTag("library_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        if (!hasAudioPermission && selectedGroupTracks == null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Scan Device Audio Library", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Allow offline audio access to scan local tracks, or import files/folders directly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRequestPermission,
                            modifier = Modifier.testTag("grant_audio_permission_btn"),
                        ) { Text("Allow Audio Scan") }
                        OutlinedButton(onClick = onPickFiles) { Text("Pick Files") }
                    }
                }
            }
        }

        val activeTrackList = selectedGroupTracks
        if (activeTrackList != null) {
            TrackListContent(
                tracks = activeTrackList,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                settings = settings,
                onPlayTrack = onPlayTrack,
                onShuffleAll = onShuffleAll,
                onToggleFavorite = onToggleFavorite,
            )
        } else {
            when (activeTab) {
                LibraryTab.TRACKS, LibraryTab.FAVORITES -> {
                    if (tracks.isEmpty()) {
                        EmptyLibraryState(
                            isFavorites = activeTab == LibraryTab.FAVORITES,
                            onPickFiles = onPickFiles,
                            onPickFolder = onPickFolder,
                        )
                    } else {
                        TrackListContent(
                            tracks = tracks,
                            currentTrackId = currentTrackId,
                            isPlaying = isPlaying,
                            settings = settings,
                            onPlayTrack = onPlayTrack,
                            onShuffleAll = onShuffleAll,
                            onToggleFavorite = onToggleFavorite,
                        )
                    }
                }
                LibraryTab.ALBUMS -> {
                    if (albums.isEmpty()) {
                        EmptyLibraryState(false, onPickFiles, onPickFolder)
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(albums, key = { it.name }) { album ->
                                GroupRowCard(
                                    title = album.name,
                                    subtitle = "${album.artist} · ${album.tracks.size} tracks",
                                    artUri = album.artUri,
                                    icon = Icons.Rounded.Album,
                                    onClick = {
                                        selectedGroupTitle = album.name
                                        selectedGroupTracks = album.tracks
                                    }
                                )
                            }
                        }
                    }
                }
                LibraryTab.ARTISTS -> {
                    if (artists.isEmpty()) {
                        EmptyLibraryState(false, onPickFiles, onPickFolder)
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(artists, key = { it.name }) { artist ->
                                GroupRowCard(
                                    title = artist.name,
                                    subtitle = "${artist.albumCount} albums · ${artist.tracks.size} tracks",
                                    artUri = artist.tracks.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                                    icon = Icons.Rounded.Person,
                                    onClick = {
                                        selectedGroupTitle = artist.name
                                        selectedGroupTracks = artist.tracks
                                    }
                                )
                            }
                        }
                    }
                }
                LibraryTab.FOLDERS -> {
                    if (folders.isEmpty()) {
                        EmptyLibraryState(false, onPickFiles, onPickFolder)
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(folders, key = { it.path }) { folder ->
                                GroupRowCard(
                                    title = folder.name,
                                    subtitle = "${folder.path} · ${folder.tracks.size} tracks",
                                    artUri = null,
                                    icon = Icons.Rounded.Folder,
                                    onClick = {
                                        selectedGroupTitle = folder.name
                                        selectedGroupTracks = folder.tracks
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackListContent(
    tracks: List<AudioTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    settings: AppSettings,
    onPlayTrack: (List<AudioTrack>, Int) -> Unit,
    onShuffleAll: (List<AudioTrack>) -> Unit,
    onToggleFavorite: (String) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(if (settings.compactTrackRows) 4.dp else 6.dp),
    ) {
        item(key = "header_actions", contentType = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onPlayTrack(tracks, 0) },
                    modifier = Modifier.weight(1f).testTag("play_all_btn"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play All")
                }
                OutlinedButton(
                    onClick = { onShuffleAll(tracks) },
                    modifier = Modifier.weight(1f).testTag("shuffle_all_btn"),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Shuffle")
                }
            }
        }

        itemsIndexed(
            items = tracks,
            key = { _, track -> track.id },
            contentType = { _, _ -> "track" }
        ) { index, track ->
            val isCurrent = track.id == currentTrackId
            val isFav = track.id in settings.favoriteTrackIds
            TrackRowItem(
                track = track,
                isCurrent = isCurrent,
                isPlaying = isCurrent && isPlaying,
                isFavorite = isFav,
                showTechBadge = settings.showTechnicalBadges,
                compact = settings.compactTrackRows,
                onClick = { onPlayTrack(tracks, index) },
                onToggleFavorite = { onToggleFavorite(track.id) },
            )
        }
    }
}

@Composable
private fun TrackRowItem(
    track: AudioTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    showTechBadge: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val bgColor = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (compact) 7.dp else 10.dp)
            .testTag("track_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SondraAlbumArt(
            artUri = track.albumArtUri,
            cornerRadius = 10.dp,
            targetSizePx = 160,
            modifier = Modifier.size(if (compact) 42.dp else 48.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${track.artist} · ${formatDuration(track.durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showTechBadge) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isCurrent && isPlaying) "Playing · ${track.technicalBadge}" else track.technicalBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (track.isLossless) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = stringResource(R.string.cd_favorite),
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GroupRowCard(
    title: String,
    subtitle: String,
    artUri: android.net.Uri?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (artUri != null) {
            SondraAlbumArt(artUri = artUri, targetSizePx = 160, modifier = Modifier.size(48.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyLibraryState(
    isFavorites: Boolean,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isFavorites) Icons.Rounded.Favorite else Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (isFavorites) "No Favorite Tracks Yet" else "No Local Audio Found",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isFavorites) {
                "Tap the heart on any track to pin it here."
            } else {
                "Import FLAC, ALAC, WAV, MP3, Opus, OGG, AIFF, WMA, APE, or DSD files from your device."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!isFavorites) {
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPickFiles) { Text("Import Files") }
                OutlinedButton(onClick = onPickFolder) { Text("Add Folder") }
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%d:%02d", mins, secs)
    }
}
