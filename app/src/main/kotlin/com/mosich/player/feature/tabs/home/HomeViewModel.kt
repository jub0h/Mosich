package com.mosich.player.feature.tabs.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mosich.player.R
import com.mosich.player.core.data.repository.ArtistImageRepository
import com.mosich.player.core.data.repository.AudioRepository
import com.mosich.player.core.data.repository.CoverRepository
import com.mosich.player.core.data.repository.PlaybackHistoryRepository
import com.mosich.player.core.database.dao.TotalStats
import com.mosich.player.core.model.Album
import com.mosich.player.core.model.Song
import com.mosich.player.feature.tabs.home.model.HomeHeroItem
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val songCount: Int = 0,
    val totalStats: TotalStats = TotalStats(0, 0, 0L),
    val recentlyPlayed: List<Song> = emptyList(),
    /** 5 most recent artists by library dateAdded (not by plays). */
    val recentArtists: List<String> = emptyList(),
    /** 4 most recent albums by library dateAdded. */
    val recentAlbums: List<Album> = emptyList()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    audioRepository: AudioRepository,
    playbackHistoryRepository: PlaybackHistoryRepository,
    private val coverRepository: CoverRepository,
    private val artistImageRepository: ArtistImageRepository
) : ViewModel() {

    /**
     * Seed of the hero selection. It lives as long as this ViewModel, so the offered tracks stay
     * the same while the user moves around Home and only change on a fresh process.
     */
    private val heroSeed: Long = Random.nextLong()

    val uiState: StateFlow<HomeUiState> = combine(
        audioRepository.songs,
        playbackHistoryRepository.totalStats,
        playbackHistoryRepository.getRecentlyPlayed(RECENTLY_PLAYED_LIMIT)
    ) { songs, totalStats, recentlyPlayed ->
        HomeUiState(
            songCount = songs.size,
            totalStats = totalStats,
            recentlyPlayed = recentlyPlayed,
            recentArtists = buildRecentArtists(songs),
            recentAlbums = buildRecentAlbums(songs)
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    /**
     * Tracks offered by the Home hero, picked at random from the local library.
     *
     * Kept apart from [uiState] on purpose: play statistics change on every play, and rebuilding
     * the selection there would reshuffle the carousel while the user is looking at it. This flow
     * only re-emits when the library itself changes.
     */
    val heroItems: StateFlow<List<HomeHeroItem>> = audioRepository.songs
        .map { songs -> buildHeroItems(songs, heroSeed) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    fun coverFile(path: String): File? = coverRepository.coverFile(path)

    fun artistImageFile(name: String): File? = artistImageRepository.artistImageFile(name)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val RECENTLY_PLAYED_LIMIT = 3
        const val ARTISTS_LIMIT = 5
        const val ALBUMS_LIMIT = 4
    }
}

/**
 * 5 artists whose material was added to the library most recently.
 * Criterion: max(dateAdded) of each artist's tracks.
 * [Song.dateAdded] is in seconds (MediaStore DATE_ADDED).
 * Does not use playback history.
 */
private fun buildRecentArtists(songs: List<Song>): List<String> {
    if (songs.isEmpty()) return emptyList()
    return songs
        .asSequence()
        .filter { it.artist.isNotBlank() }
        .groupBy { it.artist }
        .mapValues { (_, list) -> list.maxOf { it.dateAdded } }
        .entries
        .sortedByDescending { it.value }
        .take(ARTISTS_LIMIT)
        .map { it.key }
}

/**
 * 4 most recent albums by max(dateAdded) of the group.
 * dateAdded is in seconds (MediaStore DATE_ADDED).
 */
private fun buildRecentAlbums(songs: List<Song>): List<Album> {
    if (songs.isEmpty()) return emptyList()

    return songs
        .groupBy { albumKeyOf(it) }
        .map { (key, groupSongs) ->
            val firstSong = groupSongs.first()
            val title = firstSong.album?.takeIf { it.isNotBlank() } ?: firstSong.artist
            val artist = firstSong.albumArtist?.takeIf { it.isNotBlank() }
                ?: firstSong.artist
            val year = groupSongs.firstNotNullOfOrNull { it.year }
            val trackCount = groupSongs.size
            val coverPath = groupSongs.firstOrNull { it.path.isNotBlank() }?.path
            val maxDateAdded = groupSongs.maxOfOrNull { it.dateAdded } ?: 0L
            Album(
                key = key,
                title = title,
                artist = artist,
                year = year,
                trackCount = trackCount,
                coverPath = coverPath
            ) to maxDateAdded
        }
        .sortedByDescending { it.second }
        .take(ALBUMS_LIMIT)
        .map { it.first }
}

private fun albumKeyOf(song: Song): String {
    val albumName = song.album?.takeIf { it.isNotBlank() }
    val artistName = song.albumArtist?.takeIf { it.isNotBlank() }
        ?: song.artist.takeIf { it.isNotBlank() }
        ?: "Unknown Artist"
    return if (albumName != null) "$albumName|$artistName" else "|$artistName"
}

/** Number of cards the hero offers at once. */
private const val HERO_ITEMS_LIMIT = 5

/**
 * Editorial lines shown above the hero title.
 *
 * They are decorative copy, not the output of a recommender: the picks are uniformly random tracks
 * from the local library, so nothing here claims to know how the listener's taste was modelled.
 * The pool is larger than [HERO_ITEMS_LIMIT] so a dealt set never repeats a line.
 */
private val HeroLabelPool = listOf(
    R.string.home_hero_label_for_you,
    R.string.home_hero_label_your_style,
    R.string.home_hero_label_try_this,
    R.string.home_hero_label_worth_a_listen,
    R.string.home_hero_label_from_your_library,
    R.string.home_hero_label_break_routine
)

/**
 * Up to [HERO_ITEMS_LIMIT] tracks picked at random with a fixed [seed], each with its own
 * editorial line.
 *
 * The seed is what keeps the offer stable: the same library always yields the same cards, so a
 * library re-emission or a return to Home never reshuffles the pager under the user's eyes.
 * Tracks without a title are skipped; artwork is left to the UI, which resolves [Song.path]
 * through `CoverRepository` and falls back when a file has no embedded cover.
 */
private fun buildHeroItems(songs: List<Song>, seed: Long): List<HomeHeroItem> {
    val candidates = songs.filter { it.title.isNotBlank() }
    if (candidates.isEmpty()) return emptyList()

    val random = Random(seed)
    val labels = HeroLabelPool.shuffled(random)
    return candidates.shuffled(random)
        .take(HERO_ITEMS_LIMIT)
        .mapIndexed { index, song ->
            HomeHeroItem(
                key = "hero-track-${song.id}",
                songId = song.id,
                coverPath = song.path.takeIf { it.isNotBlank() },
                labelRes = labels[index % labels.size],
                title = song.title,
                subtitle = song.artist.takeIf { it.isNotBlank() },
                actionRes = R.string.home_hero_action_listen
            )
        }
}

private const val ARTISTS_LIMIT = 5
private const val ALBUMS_LIMIT = 4