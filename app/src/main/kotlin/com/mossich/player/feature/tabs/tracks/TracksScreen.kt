package com.mossich.player.feature.tabs.tracks

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mossich.player.R
import com.mossich.player.core.designsystem.components.TrackRow
import com.mossich.player.core.designsystem.theme.screenTitle
import androidx.lifecycle.viewmodel.compose.viewModel
/**
 * Tracks screen of Mossich.
 *
 * Shows the full list of scanned songs sorted by date added descending
 * (most recent first). Tapping a song starts playback via
 * [PlaybackController] connected to the PlaybackService, building the
 * queue with queueId QUEUE_TRACKS_BY_DATE so that the playback order
 * respects the visual order.
 *
 * **Current track indicator**: each [TrackRow] receives a boolean
 * [TrackRow.isCurrentTrack] that indicates whether that song is the one
 * currently playing. The indicator updates in real time through the
 * `currentMediaId` Flow of [PlaybackController], responding to track
 * changes from any source (taps on other rows, automatic transitions,
 * external controls).
 *
 * **Conditional top fade effect**: a vertical gradient is drawn at the
 * top of the scroll area (from opaque background color to transparent
 * downwards), but ONLY when the user scrolls. At rest (list at the top,
 * no scroll) the fade is off (alpha 0), so it does not affect the count
 * text or the first track. As soon as scroll is detected, the fade
 * turns on progressively (0 → 1) until it reaches its maximum intensity
 * after 48dp of travel. It stays active while the user is inside the
 * list, and turns off automatically when returning to the top (first
 * track visible with offset 0). The scroll viewport starts 43dp below
 * the status bar (35dp glyph base + 8dp of breathing room, defined in
 * MainScreen), so no content passes behind the icons.
 *
 * **Title, count and track rows inside the scroll**: all three are part
 * of the LazyColumn, so they scroll up together with the songs. The top
 * bar icons (TopActionBar) remain fixed in MainScreen.
 *
 * **Covers via Coil**: each row ([TrackRow]) shows the cover that TagLib
 * extracted during the scan and that
 * [com.mossich.player.core.data.repository.CoverRepository] saved to
 * disk. If a song has no cover, a placeholder with a music note icon is
 * shown. Covers never get mixed between songs thanks to the stable key
 * of the LazyColumn and Coil's caching by file path.
 *
 * **State in the ViewModel**. The sorted list, the current track and
 * playback come from [TracksViewModel]. The CoverRepository is the Hilt
 * singleton, shared with the playback service.
 *
 * **This screen does not perform cover extraction.**
 * Extraction already happened during the scan in [AudioRepository].
 */
@Composable
fun TracksScreen(
    modifier: Modifier = Modifier,
    viewModel: TracksViewModel = viewModel()
) {
    // Songs already sorted by date added (most recent first)
    val sortedSongs by viewModel.songs.collectAsState()
    val screenTitleColor = MossichTheme.colors.text.primary
    val tracksCountTextColor = MossichTheme.colors.text.secondary
    val backgroundColor = MossichTheme.colors.bg
    val listState = rememberLazyListState()

    // Reactive Flow from the controller: mediaId of the track currently playing
    val currentPlayingMediaId by viewModel.currentMediaId.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
        ) {
            // Header with tab title and track count as the first scroll item.
            // They scroll up together with the songs.
            // Optical geometry (below the status bar):
            // - Icon base: 35dp
            // - Title: 35 + 20 = 55dp (compensating ~4dp of leading of the 36sp font)
            // - Scroll viewport: 43dp (defined in MainScreen)
            // - Title top padding: 51dp (43 viewport + 8 inset; MainScreen top=0) (optical compensation)
            // - Count: 8dp below the title
            // - List: 24dp below the count
            // - start = 24dp: aligned with the menu icon glyph
            //   (15dp of the Row + 9dp of centering of the 26dp glyph in a 44dp area)
            item(key = "tracks_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, top = 51.dp, end = 15.dp)
                ) {
                    // Tab title
                    Text(
                        text = stringResource(R.string.tracks_screen_placeholder),
                        style = screenTitle(),
                        color = screenTitleColor,
                        textAlign = TextAlign.Start
                    )

                    // Track count (8dp below the title)
                    Text(
                        text = stringResource(R.string.main_songs_count, sortedSongs.size),
                        style = MaterialTheme.typography.bodyLarge,
                        color = tracksCountTextColor,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
                    )
                }
            }

            // Track list with individual containers and covers via Coil.
            // key = song.id guarantees a stable identity for each row, preventing
            // Coil from mixing covers when recycling rows during scroll.
            itemsIndexed(
                items = sortedSongs,
                key = { _, song -> song.id }
            ) { _, song ->
                // Cover file on disk (synchronous, no on-demand extraction).
                // null if the song has no cover extracted by TagLib.
                // Now uses the coverFile() cache of CoverRepository to avoid
                // repeated disk stats when recomposing visible rows.
                val coverFile = remember(song.path) {
                    viewModel.coverFile(song.path)
                }

                // Is this song the one currently playing?
                // Comparison by mediaId (stable, does not depend on the visual order).
                val isCurrentTrack = song.id.toString() == currentPlayingMediaId

                TrackRow(
                    song = song,
                    coverFile = coverFile,
                    isCurrentTrack = isCurrentTrack,
                    onClick = { viewModel.onSongClick(song) },
                    onMoreClick = {
                        // TODO: future track options menu
                        // (add to playlist, share, details, etc.).
                        // For now the icon is only visual.
                    }
                )
            }
        }
    }
}