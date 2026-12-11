package com.mosich.player.feature.tabs.tracks

import android.icu.text.Collator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mosich.player.core.data.repository.AudioRepository
import com.mosich.player.core.data.repository.CoverRepository
import com.mosich.player.core.datastore.AppPreferences
import com.mosich.player.core.locale.LocaleManager
import com.mosich.player.core.model.Song
import com.mosich.player.core.model.SortCriterion
import com.mosich.player.core.model.SortDirection
import com.mosich.player.feature.playback.PlaybackController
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
 *   a background dispatcher, never in composition.
 * - [sortCriterion] / [sortDirection]: the current selection, persisted in DataStore so it survives
 *   process death and app restarts. Changing either one re-sorts the list.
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
            queueSongs = songs.value
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * Orders [songs] by [criterion] in [direction], with locale-aware title comparison.
 *
 * Rows that carry no usable value for the criterion are appended at the end in BOTH directions, so
 * flipping the arrow never buries the real data under a block of unknowns. Within equal criterion
 * values the order is stable and always ascending: collated title, then the MediaStore id.
 */
private fun sortSongs(
    songs: List<Song>,
    criterion: SortCriterion,
    direction: SortDirection,
    language: String
): List<Song> {
    if (songs.isEmpty()) return emptyList()

    // A fresh collator per sort: an unfrozen ICU Collator is mutable and not thread-safe, and this
    // instance is only ever used inside this single background sort. Secondary strength ignores
    // case and treats accents as a secondary difference, so "Anima" and "Ánima" stay together.
    val collator = Collator.getInstance(LocaleManager.localeFor(language))
    collator.strength = Collator.SECONDARY

    val ascending = direction == SortDirection.ASCENDING

    val present = ArrayList<Song>(songs.size)
    val missing = ArrayList<Song>()
    for (song in songs) {
        if (hasSortValue(song, criterion)) present.add(song) else missing.add(song)
    }

    // Stable tie break, independent of the direction.
    val byTitleThenId = Comparator<Song> { a, b ->
        val byTitle = collator.compare(a.title, b.title)
        if (byTitle != 0) byTitle else a.id.compareTo(b.id)
    }

    val byCriterion = Comparator<Song> { a, b ->
        val primary = compareByCriterion(a, b, criterion, collator)
        val directed = if (ascending) primary else -primary
        if (directed != 0) directed else byTitleThenId.compare(a, b)
    }

    return present.sortedWith(byCriterion) + missing.sortedWith(byTitleThenId)
}

/** Whether the song carries a usable value for [criterion]; unknown values sort last. */
private fun hasSortValue(song: Song, criterion: SortCriterion): Boolean = when (criterion) {
    SortCriterion.YEAR -> song.year != null && song.year != 0
    SortCriterion.NAME -> song.title.isNotBlank()
    SortCriterion.DURATION -> song.duration > 0L
    SortCriterion.ADDED -> song.dateAdded > 0L
    SortCriterion.MODIFIED -> song.dateModified > 0L
}

/** Compares the raw criterion value, before the direction is applied. */
private fun compareByCriterion(
    a: Song,
    b: Song,
    criterion: SortCriterion,
    collator: Collator
): Int = when (criterion) {
    SortCriterion.YEAR -> (a.year ?: 0).compareTo(b.year ?: 0)
    SortCriterion.NAME -> collator.compare(a.title, b.title)
    SortCriterion.DURATION -> a.duration.compareTo(b.duration)
    SortCriterion.ADDED -> a.dateAdded.compareTo(b.dateAdded)
    SortCriterion.MODIFIED -> a.dateModified.compareTo(b.dateModified)
}