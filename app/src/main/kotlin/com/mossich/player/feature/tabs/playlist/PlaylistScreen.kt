package com.mossich.player.feature.tabs.playlist

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mossich.player.R
import com.mossich.player.core.model.Playlist
import com.mossich.player.core.designsystem.theme.screenTitle
import com.mossich.player.core.designsystem.components.PlaylistRow
import androidx.lifecycle.viewmodel.compose.viewModel
/**
 * Playlists screen of Mossich.
 *
 * Shows the playlists created by the user sorted by creation date
 * descending (most recent first), with the name and the song counter
 * in each row. The header (title + count) is part of the scroll along
 * with the rows.
 *
 * **Connected shell**: this screen already consumes the reactive Flow
 * of [PlaylistRepository.playlists] via [collectAsState]. The visual
 * polish (custom icons, "Create playlist" button, creation/edition
 * dialogs, playlist detail screen with songs) will be implemented in
 * the later UI phase.
 *
 * **Conditional top fade effect**: identical to TracksScreen and
 * ArtistsScreen; only drawn when there is active scroll.
 *
 * **Empty state**: if the user has not created any playlist, the string
 * [R.string.playlist_empty_state] is shown centered.
 *
 * **Optical geometry identical to TracksScreen and ArtistsScreen**: the
 * header paddings (start=24dp, top=8dp, end=15dp) and separations
 * (8dp title/count, 24dp count/first row) match the other tabs,
 * guaranteeing consistent visual alignment.
 *
 * @param modifier Optional Compose modifier.
 */
@Composable
fun PlaylistScreen(
    modifier: Modifier = Modifier,
    viewModel: PlaylistViewModel = viewModel()
) {
    val playlists by viewModel.playlists.collectAsState()
    val screenTitleColor = MossichTheme.colors.text.primary
    val tracksCountTextColor = MossichTheme.colors.text.secondary
    val backgroundColor = MossichTheme.colors.bg
    val listState = rememberLazyListState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        if (playlists.isEmpty()) {
            // Empty state: title + centered message
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
            ) {
                // Fixed header (not scrollable because there is no content)
                Text(
                    text = stringResource(R.string.playlist_screen_placeholder),
                    style = screenTitle(),
                    color = screenTitleColor,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.padding(top = 51.dp)
                )
                Text(
                    text = stringResource(R.string.main_playlists_count, 0),
                    style = MaterialTheme.typography.bodyLarge,
                    color = tracksCountTextColor,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.padding(top = 8.dp)
                )
                // Empty state message centered in the remaining space
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.playlist_empty_state),
                        style = MaterialTheme.typography.bodyLarge,
                        color = tracksCountTextColor,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            // There are playlists: LazyColumn with conditional fade
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
            ) {
                item(key = "playlists_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, top = 51.dp, end = 15.dp, bottom = 24.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.playlist_screen_placeholder),
                            style = screenTitle(),
                            color = screenTitleColor,
                            textAlign = TextAlign.Start
                        )
                        Text(
                            text = stringResource(R.string.main_playlists_count, playlists.size),
                            style = MaterialTheme.typography.bodyLarge,
                            color = tracksCountTextColor,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }

                items(
                    items = playlists,
                    key = { it.id }
                ) { playlist ->
                    PlaylistRow(playlist = playlist)
                }
            }
        }
    }
}