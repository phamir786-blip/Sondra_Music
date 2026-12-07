package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.AudioTrack
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentTrack: AudioTrack? = null,
    val queue: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val sleepTimerRemainingSec: Int = 0,
    val playbackError: String? = null,
)

data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

@UnstableApi
class SondraPlayerController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    // Isolated high-frequency progress flow so ticking position NEVER recomposes the whole app!
    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null

    private var trackLookup: Map<String, AudioTrack> = emptyMap()
    private var showLockscreenArtwork: Boolean = true
    private var crossfadeSeconds: Int = 0
    private var fadeOnPlayPause: Boolean = true

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
            if (isPlaying) startProgressPolling() else stopProgressPolling()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentMediaItem()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = controller ?: return
            _progress.value = PlaybackProgress(
                positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                durationMs = ctrl.duration.coerceAtLeast(0L),
            )
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.value = _state.value.copy(shuffleEnabled = shuffleModeEnabled)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.value = _state.value.copy(repeatMode = repeatMode)
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                playbackError = error.localizedMessage ?: "Unsupported audio stream"
            )
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            context,
            ComponentName(context, SondraPlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val ctrl = future.get()
                controller = ctrl
                ctrl.addListener(playerListener)
                syncFromController(ctrl)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun disconnect() {
        stopProgressPolling()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }

    fun updateRuntimeOptions(showArtwork: Boolean, crossfadeSec: Int, fadePlayPause: Boolean) {
        showLockscreenArtwork = showArtwork
        crossfadeSeconds = crossfadeSec
        fadeOnPlayPause = fadePlayPause
    }

    fun prepareQueuePaused(tracks: List<AudioTrack>, startIndex: Int, startPositionMs: Long) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        trackLookup = tracks.associateBy { it.id }

        val ctrl = controller
        if (ctrl == null) {
            connect()
            scope.launch {
                delay(250)
                controller?.let { readyCtrl ->
                    if (readyCtrl.mediaItemCount == 0) {
                        val mediaItems = tracks.map { it.toMediaItem(showLockscreenArtwork) }
                        readyCtrl.setMediaItems(mediaItems, safeIndex, startPositionMs.coerceAtLeast(0L))
                        readyCtrl.prepare()
                    }
                }
            }
        } else if (ctrl.mediaItemCount == 0) {
            val mediaItems = tracks.map { it.toMediaItem(showLockscreenArtwork) }
            ctrl.setMediaItems(mediaItems, safeIndex, startPositionMs.coerceAtLeast(0L))
            ctrl.prepare()
        }
        _state.value = _state.value.copy(
            queue = tracks,
            currentIndex = safeIndex,
            currentTrack = tracks[safeIndex],
            playbackError = null,
        )
        _progress.value = PlaybackProgress(
            positionMs = startPositionMs.coerceIn(0L, tracks[safeIndex].durationMs.coerceAtLeast(0L)),
            durationMs = tracks[safeIndex].durationMs,
        )
    }

    fun playQueue(tracks: List<AudioTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        trackLookup = tracks.associateBy { it.id }

        val ctrl = controller
        if (ctrl == null) {
            connect()
            scope.launch {
                delay(200)
                controller?.let { readyCtrl ->
                    applyQueueAndPlay(readyCtrl, tracks, safeIndex)
                }
            }
            return
        }
        applyQueueAndPlay(ctrl, tracks, safeIndex)
    }

    private fun applyQueueAndPlay(ctrl: MediaController, tracks: List<AudioTrack>, startIndex: Int) {
        val mediaItems = tracks.map { it.toMediaItem(showLockscreenArtwork) }
        ctrl.setMediaItems(mediaItems, startIndex, 0L)
        ctrl.prepare()
        if (crossfadeSeconds > 0) {
            ctrl.volume = 0.05f
            ctrl.play()
            scope.launch {
                val steps = 16
                val stepMs = (crossfadeSeconds * 1000L / steps).coerceAtLeast(30L)
                for (i in 1..steps) {
                    ctrl.volume = i.toFloat() / steps
                    delay(stepMs)
                }
                ctrl.volume = 1f
            }
        } else {
            ctrl.volume = 1f
            ctrl.play()
        }
        _state.value = _state.value.copy(
            queue = tracks,
            currentIndex = startIndex,
            currentTrack = tracks[startIndex],
            playbackError = null,
        )
        _progress.value = PlaybackProgress(0L, tracks[startIndex].durationMs)
    }

    fun playPause() {
        val ctrl = controller ?: return
        if (ctrl.isPlaying) {
            if (fadeOnPlayPause) {
                scope.launch {
                    for (step in 4 downTo 1) {
                        ctrl.volume = step / 5f
                        delay(20)
                    }
                    ctrl.pause()
                    ctrl.volume = 1f
                }
            } else {
                ctrl.pause()
            }
        } else {
            if (fadeOnPlayPause) {
                ctrl.volume = 0.1f
                ctrl.play()
                scope.launch {
                    for (step in 1..5) {
                        ctrl.volume = step / 5f
                        delay(20)
                    }
                }
            } else {
                ctrl.volume = 1f
                ctrl.play()
            }
        }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        val ctrl = controller ?: return
        if (ctrl.currentPosition > 3500L) ctrl.seekTo(0L) else ctrl.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        val pos = positionMs.coerceAtLeast(0L)
        controller?.seekTo(pos)
        _progress.value = _progress.value.copy(positionMs = pos)
    }

    fun toggleShuffle() {
        val ctrl = controller ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val ctrl = controller ?: return
        ctrl.repeatMode = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val ctrl = controller ?: return
        if (index in 0 until ctrl.mediaItemCount) {
            ctrl.seekTo(index, 0L)
            ctrl.play()
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(playbackError = null)
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerRemainingSec = 0)
            return
        }
        val totalSec = minutes * 60
        _state.value = _state.value.copy(sleepTimerRemainingSec = totalSec)
        sleepTimerJob = scope.launch {
            var remaining = totalSec
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining--
                _state.value = _state.value.copy(sleepTimerRemainingSec = remaining)
            }
            if (remaining == 0) {
                controller?.pause()
            }
        }
    }

    private fun syncFromController(ctrl: MediaController) {
        _state.value = _state.value.copy(
            isPlaying = ctrl.isPlaying,
            shuffleEnabled = ctrl.shuffleModeEnabled,
            repeatMode = ctrl.repeatMode,
        )
        _progress.value = PlaybackProgress(
            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
            durationMs = ctrl.duration.coerceAtLeast(0L),
        )
        syncCurrentMediaItem()
        if (ctrl.isPlaying) startProgressPolling()
    }

    private fun syncCurrentMediaItem() {
        val ctrl = controller ?: return
        val id = ctrl.currentMediaItem?.mediaId
        val track = id?.let { trackLookup[it] } ?: _state.value.queue.getOrNull(ctrl.currentMediaItemIndex)
        _state.value = _state.value.copy(
            currentIndex = ctrl.currentMediaItemIndex,
            currentTrack = track ?: _state.value.currentTrack,
        )
        _progress.value = PlaybackProgress(
            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
            durationMs = ctrl.duration.coerceAtLeast(track?.durationMs ?: 0L),
        )
    }

    private fun startProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val ctrl = controller
                if (ctrl != null) {
                    _progress.value = PlaybackProgress(
                        positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                        durationMs = ctrl.duration.coerceAtLeast(0L),
                    )
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun AudioTrack.toMediaItem(includeArtwork: Boolean): MediaItem {
        val extras = Bundle().apply {
            putString("sondra_format", formatLabel)
            putInt("sondra_sr", sampleRateHz)
        }
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setExtras(extras)
            .apply {
                if (includeArtwork && albumArtUri != null) {
                    setArtworkUri(albumArtUri)
                }
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setMediaMetadata(meta)
            .build()
    }
}
