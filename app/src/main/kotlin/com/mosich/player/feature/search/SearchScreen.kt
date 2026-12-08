package com.mosich.player.feature.search

import com.mosich.player.core.designsystem.theme.MosichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.designsystem.components.PlaylistRow
import com.mosich.player.core.designsystem.components.TrackRow
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Global search screen of Mosich.
 *
 * Allows searching songs (by title, artist or album) and playlists
 * (by name) in real time with a 300ms debounce.
 *
 * ## Behavior
 * - Text field with a 300ms debounce: the search runs 300ms after the
 *   user stops typing.
 * - Two result sections:
 *   - **Songs**: reuses [TrackRow] (same component as TracksScreen).
 *     Tapping a song plays it in the QUEUE_SEARCH queue (search results
 *     in alphabetical order).
 *   - **Playlists**: reuses [PlaylistRow] (same component as
 *     PlaylistScreen). Navigation callbacks are empty for now.
 * - Empty state when there are no results or when the field is empty
 *   (different message in each case).
 * - Results are reactive: if the library changes while the user is on
 *   this screen, the results update automatically.
 *
 * ## Current track indicator
 * Each [TrackRow] receives `isCurrentTrack` connected to the
 * `currentMediaId` Flow of [PlaybackController], so the indicator
 * updates in real time even if playback started from another screen.
 *
 * ## Insets
 * The shell draws edge to edge, so this overlay takes the status bar inset itself: the background
 * still covers the whole window while the field and the results stay below the bar.
 *
 * @param onClose Callback invoked when the user closes the search
 *                screen.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun SearchScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = viewModel()
) {
    val titleColor = MosichTheme.colors.text.primary
    val subtitleColor = MosichTheme.colors.text.secondary
    val backgroundColor = MosichTheme.colors.bg

    val currentPlayingMediaId by viewModel.currentMediaId.collectAsState()

    // Field text and results (already debounced) come from the ViewModel
    val query by viewModel.query.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val songs = state.songs
    val playlists = state.playlists
    val debouncedQuery = state.debouncedQuery

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        // Search field
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::onQueryChange,
            label = { Text(stringResource(R.string.search_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Results or empty state
        if (debouncedQuery.isBlank()) {
            // Empty field: instruction message
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.search_empty_query),
                    style = MaterialTheme.typography.bodyLarge,
                    color = subtitleColor,
                    textAlign = TextAlign.Center
                )
            }
        } else if (songs.isEmpty() && playlists.isEmpty()) {
            // Search with no results
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.search_no_results),
                    style = MaterialTheme.typography.bodyLarge,
                    color = subtitleColor,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            // There are results: scrollable list
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                // Songs section
                if (songs.isNotEmpty()) {
                    item(key = "songs_header") {
                        Text(
                            text = stringResource(R.string.search_section_songs),
                            style = MaterialTheme.typography.titleMedium,
                            color = titleColor,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    items(
                        items = songs,
                        key = { "song-${it.id}" }
                    ) { song ->
                        val coverFile = viewModel.coverFile(song.path)
                        // Is this song the one currently playing?
                        val isCurrentTrack = song.id.toString() == currentPlayingMediaId

                        TrackRow(
                            song = song,
                            coverFile = coverFile,
                            isCurrentTrack = isCurrentTrack,
                            onClick = { viewModel.onSongClick(song, songs) },
                            onMoreClick = { /* context menu: later phase */ }
                        )
                    }

                    item(key = "songs-spacer") {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                // Playlists section
                if (playlists.isNotEmpty()) {
                    item(key = "playlists-header") {
                        Text(
                            text = stringResource(R.string.search_section_playlists),
                            style = MaterialTheme.typography.titleMedium,
                            color = titleColor,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    items(
                        items = playlists,
                        key = { "playlist-${it.id}" }
                    ) { playlist ->
                        PlaylistRow(playlist = playlist)
                    }
                }
            }
        }
    }
}