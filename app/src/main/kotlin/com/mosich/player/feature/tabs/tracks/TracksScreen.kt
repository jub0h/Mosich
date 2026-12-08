package com.mosich.player.feature.tabs.tracks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.mosich.player.core.designsystem.components.TrackRow
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.tabs.tracks.components.TracksHeader
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Tracks screen of Mosich.
 *
 * Shows the full list of scanned songs sorted by date added descending (most recent first).
 * Tapping a song starts playback via [PlaybackController] connected to the PlaybackService,
 * building the queue with queueId QUEUE_TRACKS_BY_DATE so that the playback order respects
 * the visual order.
 *
 * **Header transformation**: the header starts expanded (title + count) and transforms to
 * compact (just title with blur background) as the user scrolls. The transformation is driven
 * by the scroll progress of the LazyColumn.
 *
 * **Current track indicator**: each [TrackRow] receives a boolean [TrackRow.isCurrentTrack]
 * that indicates whether that song is the one currently playing. The indicator updates in
 * real time through the `currentMediaId` Flow of [PlaybackController], responding to track
 * changes from any source (taps on other rows, automatic transitions, external controls).
 *
 * **Row appearance animation**: each row fades in with a subtle vertical offset and scale
 * when it first enters composition during a session. The animation runs only once per row
 * per session, not on every recomposition.
 *
 * **Covers via Coil**: each row ([TrackRow]) shows the cover that TagLib extracted during
 * the scan and that [com.mosich.player.core.data.repository.CoverRepository] saved to disk.
 * If a song has no cover, a placeholder with a music note icon is shown. Covers never get
 * mixed between songs thanks to the stable key of the LazyColumn and Coil's caching by
 * file path.
 *
 * **State in the ViewModel**. The sorted list, the current track and playback come from
 * [TracksViewModel]. The CoverRepository is the Hilt singleton, shared with the playback
 * service.
 *
 * **This screen does not perform cover extraction.** Extraction already happened during
 * the scan in [AudioRepository].
 */
@Composable
fun TracksScreen(
    modifier: Modifier = Modifier,
    viewModel: TracksViewModel = viewModel()
) {
    // Songs already sorted by date added (most recent first)
    val sortedSongs by viewModel.songs.collectAsState()
    val backgroundColor = MosichTheme.colors.bg
    val listState = rememberLazyListState()

    // Reactive Flow from the controller: mediaId of the track currently playing
    val currentPlayingMediaId by viewModel.currentMediaId.collectAsState()

    // Calculate scroll progress for the header transformation
    val headerHeightPx = with(LocalDensity.current) { 130.dp.toPx() }
    val scrollProgressState = remember(headerHeightPx) {
        derivedStateOf {
            if (headerHeightPx <= 0f) {
                0f
            } else {
                val offset: Float = if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    headerHeightPx
                }
                (offset / headerHeightPx).coerceIn(0f, 1f)
            }
        }
    }
    val scrollProgressProvider: () -> Float = remember(scrollProgressState) {
        { scrollProgressState.value }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        // Fixed header that transforms on scroll
        TracksHeader(
            trackCount = sortedSongs.size,
            scrollProgress = scrollProgressProvider
        )

        // Track list
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                items = sortedSongs,
                key = { _, song -> song.id }
            ) { _, song ->
                // Cover file on disk (synchronous, no on-demand extraction).
                // null if the song has no cover extracted by TagLib.
                val coverFile = remember(song.path) {
                    viewModel.coverFile(song.path)
                }

                // Is this song the one currently playing?
                val isCurrentTrack = song.id.toString() == currentPlayingMediaId

                TrackRow(
                    song = song,
                    coverFile = coverFile,
                    isCurrentTrack = isCurrentTrack,
                    onClick = { viewModel.onSongClick(song) },
                    onMoreClick = { /* TODO: future track options menu */ }
                )
            }
        }
    }
}