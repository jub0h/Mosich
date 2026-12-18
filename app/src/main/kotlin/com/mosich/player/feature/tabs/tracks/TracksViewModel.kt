package com.mosich.player.feature.tabs.tracks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mosich.player.core.data.repository.AudioRepository
import com.mosich.player.core.data.repository.CoverRepository
import com.mosich.player.core.datastore.AppPreferences
import com.mosich.player.core.locale.LocaleManager
import com.mosich.player.core.model.Song
import com.mosich.player.core.model.SortCriterion
import com.mosich.player.core.model.SortDirection
import com.mosich.player.core.model.sortSongs
import com.mosich.player.feature.playback.PlaybackController
import com.mosich.player.feature.playback.PlaybackOrigin
import com.mosich.player.feature.playback.engine.MpvPlayerAdapter
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel of the Tracks tab.
 *
 * - [songs]: the library ordered by the selected criterion and direction. The order is computed on
 *   a background dispatcher, never in composition. The sorting logic lives in
 *   [sortSongs] so the playback service can produce the same order for the active queue.
 * - [sortCriterion] / [sortDirection]: the current selection, persisted in DataStore so it survives
 *   process death and app restarts. Changing either one re-sorts the list and, via the service
 *   subscription, the live queue.
 * - [currentMediaId]: id of the track that is playing, for the travelling indicator.
 * - [onSongClick]: plays the track with the whole visible list as the queue, so next and previous
 *   follow the order the user is looking at when they tap.
 *
 * The language flow is part of the combine on purpose: ordering by name uses locale-aware collation,
 * so switching the app language re-sorts the list without any extra wiring.
 */
@HiltViewModel
class TracksViewModel @Inject constructor(
    audioRepository: AudioRepository,
    private val playbackController: PlaybackController,
    private val coverRepository: CoverRepository,
    private val preferences: AppPreferences
) : ViewModel() {

    /** Criterion currently applied to the list. */
    val sortCriterion: StateFlow<SortCriterion> = preferences.tracksSortCriterion
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            SortCriterion.DEFAULT
        )

    /** Direction currently applied to the list. */
    val sortDirection: StateFlow<SortDirection> = preferences.tracksSortDirection
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            SortDirection.DEFAULT
        )

    val songs: StateFlow<List<Song>> = combine(
        audioRepository.songs,
        preferences.tracksSortCriterion,
        preferences.tracksSortDirection,
        preferences.language
    ) { list, criterion, direction, language ->
        sortSongs(list, criterion, direction, language)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val currentMediaId: StateFlow<String?> = playbackController.currentMediaId

    /** Cover file on disk (cached lookup); null when the song has none. */
    fun coverFile(path: String): File? = coverRepository.coverFile(path)

    /** Applies and persists a new sort criterion. */
    fun onSortCriterionChange(criterion: SortCriterion) {
        viewModelScope.launch { preferences.setTracksSortCriterion(criterion) }
    }

    /** Applies and persists a new sort direction. */
    fun onSortDirectionChange(direction: SortDirection) {
        viewModelScope.launch { preferences.setTracksSortDirection(direction) }
    }

    fun onSongClick(song: Song) {
        playbackController.playSong(
            song = song,
            queueId = MpvPlayerAdapter.QUEUE_TRACKS_BY_DATE,
            queueSongs = songs.value,
            origin = PlaybackOrigin.Tracks
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}