package com.mosich.player.feature.playback.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mosich.player.core.data.repository.CoverRepository
import com.mosich.player.core.database.AppDatabase
import com.mosich.player.feature.playback.PlaybackController
import com.mosich.player.feature.playback.PlaybackOrigin
import com.mosich.player.feature.playback.QueueEntry
import com.mosich.player.feature.playback.RepeatMode
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerUiState(
    val isVisible: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val coverFile: File? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progress: Float = 0f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queue: List<QueueEntry> = emptyList(),
    val currentMediaId: String? = null,
    val playbackOrigin: PlaybackOrigin = PlaybackOrigin.Unknown
)

/**
 * Title, artist and cover of the current track. Resolved once per song
 * change (see [currentSongInfo]), never on every position tick.
 */
private data class SongInfo(
    val title: String,
    val artist: String,
    val coverFile: File?
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val playbackController: PlaybackController,
    database: AppDatabase,
    private val coverRepository: CoverRepository
) : ViewModel() {

    private val songDao = database.songDao()

    /**
     * Title, artist and cover of the current track.
     *
     * Depends only on [PlaybackController.currentMediaId], so it is
     * recomputed only when the song changes (not on every position tick,
     * which happens several times per second while music plays). The Room
     * query and the cover resolution ([CoverRepository.coverFile], which
     * does disk I/O) run on `Dispatchers.IO`.
     */
    private val currentSongInfo = playbackController.currentMediaId
        .mapLatest { mediaId ->
            val id = mediaId?.toLongOrNull() ?: return@mapLatest null
            withContext(Dispatchers.IO) {
                val entity = songDao.getById(id) ?: return@withContext null
                SongInfo(
                    title = entity.title,
                    artist = entity.artist,
                    coverFile = coverRepository.coverFile(entity.path)
                )
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<PlayerUiState> = combine(
        playbackController.currentMediaId,
        playbackController.isPlaying,
        playbackController.currentPositionMs,
        playbackController.durationMs,
        currentSongInfo,
        playbackController.shuffleEnabled,
        playbackController.repeatMode,
        playbackController.queue,
        playbackController.playbackOrigin
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val mediaId = values[0] as String?
        val isPlaying = values[1] as Boolean
        val positionMs = values[2] as Long
        val durationMs = values[3] as Long
        val songInfo = values[4] as SongInfo?
        val shuffle = values[5] as Boolean
        val repeat = values[6] as RepeatMode
        val queue = values[7] as List<QueueEntry>
        val playbackOrigin = values[8] as PlaybackOrigin

        val progress = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        // songInfo already carries the resolved coverFile: no I/O here.
        PlayerUiState(
            isVisible = mediaId != null,
            title = songInfo?.title.orEmpty(),
            artist = songInfo?.artist.orEmpty(),
            coverFile = songInfo?.coverFile,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            progress = progress,
            shuffleEnabled = shuffle,
            repeatMode = repeat,
            queue = queue,
            currentMediaId = mediaId,
            playbackOrigin = playbackOrigin
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlayerUiState()
    )

    fun togglePlayPause() = playbackController.togglePlayPause()

    fun skipToNext() = playbackController.skipToNext()

    fun skipToPrevious() = playbackController.skipToPrevious()

    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)

    fun toggleShuffle() = playbackController.toggleShuffle()

    fun cycleRepeatMode() = playbackController.cycleRepeatMode()

    fun skipToQueueIndex(index: Int) = playbackController.skipToQueueIndex(index)

    fun dismissAndStop() {
        viewModelScope.launch {
            playbackController.stopAndClear()
        }
    }
}