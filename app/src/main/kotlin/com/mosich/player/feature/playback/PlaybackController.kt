package com.mosich.player.feature.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.mosich.player.core.data.repository.CoverRepository
import com.mosich.player.core.model.Song
import com.mosich.player.feature.playback.engine.MpvPlayerAdapter
import com.mosich.player.feature.playback.service.PlaybackService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Playback loop / current track repeat mode. */
enum class RepeatMode {
    /** Plays the queue and stops at the last track. */
    OFF,
    /** Loops the entire queue. */
    ALL,
    /** Repeats only the current track. */
    ONE
}

/** Entry in the current playback queue. */
data class QueueEntry(
    val mediaId: String,
    val title: String,
    val artist: String
)

/**
 * Centralized playback controller for the entire app.
 *
 * Manages MediaController ↔ PlaybackService and exposes Flows + control
 * API (play, seek, shuffle, repeat, queue).
 *
 * ## Position policy
 * The service (MpvPlayerAdapter) is the single owner of the playback
 * position. This controller only propagates the session's position to
 * [currentPositionMs]; it never "repairs" it. Playback-state callbacks
 * update duration only, and the position flow is reset to zero exclusively
 * on real discontinuities (media item transition, idle, stop-and-clear).
 */
@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val coverRepository: CoverRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var mediaController: MediaController? = null
    private var isConnecting: Boolean = false
    private var pendingPlay: (() -> Unit)? = null
    private var positionJob: Job? = null

    // -- UI Flows --

    private val _currentMediaId = MutableStateFlow<String?>(null)
    val currentMediaId: StateFlow<String?> = _currentMediaId.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatMode.OFF)
    val repeatMode: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    val queue: StateFlow<List<QueueEntry>> = _queue.asStateFlow()

    private val _playbackOrigin = MutableStateFlow<PlaybackOrigin>(PlaybackOrigin.Unknown)
    val playbackOrigin: StateFlow<PlaybackOrigin> = _playbackOrigin.asStateFlow()

    // -- Listener --

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _currentMediaId.value = mediaItem?.mediaId
            _currentPositionMs.value = 0L
            _playbackOrigin.value = mediaItem?.playbackOrigin() ?: PlaybackOrigin.Unknown
            mediaItem?.let { item ->
                val d = mediaController?.duration ?: 0L
                _durationMs.value = if (d > 0) {
                    d
                } else {
                    item.mediaMetadata.extras?.getLong("duration", 0L) ?: 0L
                }
            }
            mediaController?.let { refreshQueue(it) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            if (isPlaying) {
                // Do NOT read ctrl.currentPosition here: the service polls
                // mpv directly and publishes fresh values; the ticker below
                // propagates them. Reading synchronously here could capture
                // a stale remote value during the resume handshake.
                startPositionTicker()
            } else {
                stopPositionTicker()
                // On pause, capture the final position the adapter published.
                // This freezes the UI at the correct spot.
                mediaController?.let { ctrl ->
                    _currentPositionMs.value = ctrl.currentPosition.coerceAtLeast(0L)
                    if (ctrl.duration > 0) _durationMs.value = ctrl.duration
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_IDLE -> {
                    _currentMediaId.value = null
                    _isPlaying.value = false
                    _currentPositionMs.value = 0L
                    _durationMs.value = 0L
                    _queue.value = emptyList()
                    _playbackOrigin.value = PlaybackOrigin.Unknown
                    stopPositionTicker()
                }
                Player.STATE_READY, Player.STATE_BUFFERING -> {
                    // Duration only. The position flow must NOT be overwritten
                    // from the controller here: a stale remote position would
                    // overwrite the fresh value published by the service
                    // (resume-to-zero bug). Position propagates via the ticker
                    // and the explicit discontinuity resets only.
                    mediaController?.let { ctrl ->
                        if (ctrl.duration > 0) _durationMs.value = ctrl.duration
                    }
                }
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _repeatMode.value = media3ToRepeatMode(repeatMode)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _shuffleEnabled.value = shuffleModeEnabled
        }
    }

    // -- Position --

    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive) {
                mediaController?.let { ctrl ->
                    _currentPositionMs.value = ctrl.currentPosition.coerceAtLeast(0L)
                    if (ctrl.duration > 0) _durationMs.value = ctrl.duration
                }
                delay(POSITION_TICK_MS)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }

    // -- Connection --

    private fun ensureConnected() {
        if (mediaController != null || isConnecting) return

        isConnecting = true
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            isConnecting = false
            if (future.isDone && !future.isCancelled) {
                mediaController = runCatching { future.get() }.getOrNull()
                mediaController?.let { ctrl ->
                    ctrl.addListener(playerListener)
                    _currentMediaId.value = ctrl.currentMediaItem?.mediaId
                    _playbackOrigin.value = ctrl.currentMediaItem?.playbackOrigin() ?: PlaybackOrigin.Unknown
                    _isPlaying.value = ctrl.isPlaying
                    _currentPositionMs.value = ctrl.currentPosition
                    _durationMs.value = ctrl.duration
                    _repeatMode.value = media3ToRepeatMode(ctrl.repeatMode)
                    _shuffleEnabled.value = ctrl.shuffleModeEnabled
                    refreshQueue(ctrl)
                    if (ctrl.isPlaying) startPositionTicker()

                    val action = pendingPlay
                    pendingPlay = null
                    action?.invoke()
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // -- Queue --

    private fun refreshQueue(ctrl: MediaController) {
        val count = ctrl.mediaItemCount
        if (count <= 0) {
            _queue.value = emptyList()
            return
        }
        val entries = ArrayList<QueueEntry>(count)
        for (i in 0 until count) {
            val item = ctrl.getMediaItemAt(i)
            val meta = item.mediaMetadata
            entries.add(
                QueueEntry(
                    mediaId = item.mediaId,
                    title = meta.title?.toString().orEmpty(),
                    artist = meta.artist?.toString().orEmpty()
                )
            )
        }
        _queue.value = entries
    }

    // -- Public API --

    fun playSong(
        song: Song,
        queueId: String,
        queueSongs: List<Song>,
        origin: PlaybackOrigin
    ) {
        val playAction: () -> Unit = playAction@{
            val ctrl = mediaController ?: return@playAction

            scope.launch {
                val startIndex = queueSongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)

                val mediaItems = withContext(Dispatchers.IO) {
                    queueSongs.mapIndexed { i, s ->
                        val item = s.toMediaItem(coverRepository)
                        // Store the origin on every item so it remains recoverable after
                        // transitions and Media3 session reconnection.
                        val extras = Bundle().apply {
                            origin.writeTo(this)
                            if (i == 0) {
                                putString(MpvPlayerAdapter.EXTRA_QUEUE_ID, queueId)
                            }
                        }
                        MediaItem.Builder()
                            .setMediaId(item.mediaId)
                            .setUri(item.localConfiguration?.uri)
                            .setMediaMetadata(
                                item.mediaMetadata.buildUpon()
                                    .setExtras(extras)
                                    .build()
                            )
                            .setTag(if (i == 0) queueId else null)
                            .build()
                    }
                }

                // Preserve current modes when loading a new queue
                val keepRepeat = ctrl.repeatMode
                val keepShuffle = ctrl.shuffleModeEnabled

                _playbackOrigin.value = origin
                ctrl.setMediaItems(mediaItems, startIndex, 0L)
                ctrl.repeatMode = keepRepeat
                ctrl.shuffleModeEnabled = keepShuffle
                ctrl.prepare()
                ctrl.play()
                refreshQueue(ctrl)
            }
        }

        if (mediaController != null) {
            playAction()
        } else {
            pendingPlay = playAction
            ensureConnected()
        }
    }

    fun pause() {
        mediaController?.pause()
    }

    fun resume() {
        mediaController?.play()
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) pause() else resume()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs)
    }

    fun skipToNext() {
        mediaController?.seekToNextMediaItem()
    }

    fun skipToPrevious() {
        mediaController?.seekToPreviousMediaItem()
    }

    /** Jumps to the track at [index] in the current queue (0-based). */
    fun skipToQueueIndex(index: Int) {
        val ctrl = mediaController ?: return
        if (index in 0 until ctrl.mediaItemCount) {
            ctrl.seekTo(index, 0L)
        }
    }

    /**
     * Cycle: OFF → ALL → ONE → OFF.
     *
     * - OFF: plays the queue and stops at the end.
     * - ALL: loops the entire queue.
     * - ONE: repeats only the current track.
     */
    fun cycleRepeatMode() {
        val ctrl = mediaController ?: return
        val next = when (_repeatMode.value) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        ctrl.repeatMode = repeatModeToMedia3(next)
        _repeatMode.value = next
    }

    /** Enables / disables random queue mode. */
    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        val next = !_shuffleEnabled.value
        ctrl.shuffleModeEnabled = next
        _shuffleEnabled.value = next
    }

    fun stopAndClear() {
        stopPositionTicker()
        mediaController?.let { ctrl ->
            ctrl.stop()
            ctrl.clearMediaItems()
        }
        _currentMediaId.value = null
        _isPlaying.value = false
        _currentPositionMs.value = 0L
        _durationMs.value = 0L
        _queue.value = emptyList()
        _playbackOrigin.value = PlaybackOrigin.Unknown
        // Don't reset shuffle/repeat: they persist across queue sessions
    }

    fun release() {
        stopPositionTicker()
        pendingPlay = null
        isConnecting = false
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        mediaController = null
    }

    private fun media3ToRepeatMode(mode: Int): RepeatMode = when (mode) {
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        else -> RepeatMode.OFF
    }

    private fun repeatModeToMedia3(mode: RepeatMode): Int = when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    private companion object {
        /**
         * Position ticker interval that feeds the UI (progress bar of
         * the mini player and Now Playing).
         *
         * 200 ms (5 updates/second) is more than enough for a progress
         * bar to look smooth; no need for more than that. Previously it
         * was 16 ms (~60/sec): each tick recombines the [uiState] of
         * [PlayerViewModel], so such a short interval multiplied by ~12
         * the unnecessary work while music plays, with no visual benefit.
         */
        const val POSITION_TICK_MS = 200L
    }
}