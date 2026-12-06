package com.mossich.player.feature.tabs.albums

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mossich.player.R
import com.mossich.player.core.model.Album
import com.mossich.player.core.model.Song
import com.mossich.player.feature.tabs.albums.components.AlbumCard
import com.mossich.player.core.designsystem.theme.screenTitle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
/**
 * Bottom padding of the album grid. Guarantees that when scrolling to
 * the end, the last row of cards has at least this separation from the
 * bottom navigation bar, preventing the cards from being drawn right
 * at the edge of the panel.
 */
private val GridBottomPadding = 8.dp

/**
 * Albums screen of Mossich.
 *
 * Internally manages navigation between two states:
 * - **Album list** (default): 2-column grid with all the cards.
 * - **Album detail**: full screen with hero + track list.
 *
 * The transition between both states uses `AnimatedContent` with a
 * 300ms fade, same as the transition between tabs of MainScreen.
 *
 * ## Navigation flow
 * 1. User taps an AlbumCard → `selectedAlbum` is set.
 * 2. AnimatedContent shows AlbumDetailScreen with fade in.
 * 3. User taps "Back" → `selectedAlbum` returns to null.
 * 4. AnimatedContent shows the list with fade in.
 *
 * The scroll state of the list is preserved because the
 * `LazyVerticalGrid` stays alive in memory (it is not destroyed when
 * navigating to the detail, only hidden under AnimatedContent).
 *
 * @param modifier Optional Compose modifier.
 * @param viewModel ViewModel of the tab (grouped list and selected album).
 */
@Composable
fun AlbumsScreen(
    modifier: Modifier = Modifier,
    viewModel: AlbumsViewModel = viewModel()
) {
    // The list already comes grouped and sorted by the ViewModel.
    val albums by viewModel.albums.collectAsState()

    // Internal navigation state: null = list, Album = detail.
    // Lives in the ViewModel, so it survives a rotation.
    val selectedAlbum by viewModel.selectedAlbum.collectAsState()

    AnimatedContent(
        targetState = selectedAlbum,
        transitionSpec = {
            fadeIn(animationSpec = tween(300)) togetherWith
                    fadeOut(animationSpec = tween(300))
        },
        label = "albumsNavigation",
        modifier = modifier.fillMaxSize()
    ) { album ->
        if (album == null) {
            AlbumsListContent(
                albums = albums,
                coverFileOf = viewModel::coverFile,
                onAlbumClick = viewModel::selectAlbum
            )
        } else {
            AlbumDetailScreen(
                album = album,
                onBack = viewModel::clearSelection
            )
        }
    }
}

/**
 * Content of the album list: header + 2-column grid.
 */
@Composable
private fun AlbumsListContent(
    albums: List<Album>,
    coverFileOf: (String) -> File?,
    onAlbumClick: (Album) -> Unit
) {
    val screenTitleColor = MossichTheme.colors.text.primary
    val tracksCountTextColor = MossichTheme.colors.text.secondary
    val backgroundColor = MossichTheme.colors.bg
    val gridState = rememberLazyGridState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                bottom = GridBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(
                key = "albums_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 51.dp, end = 3.dp, bottom = 24.dp)
                ) {
                    Text(
                        text = stringResource(R.string.albums_screen_placeholder),
                        style = screenTitle(),
                        color = screenTitleColor,
                        textAlign = TextAlign.Start
                    )

                    Text(
                        text = stringResource(R.string.main_albums_count, albums.size),
                        style = MaterialTheme.typography.bodyLarge,
                        color = tracksCountTextColor,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            items(
                items = albums,
                key = { it.key }
            ) { album ->
                val coverFile = album.coverPath?.let { coverFileOf(it) }
                AlbumCard(
                    title = album.title,
                    artist = album.artist,
                    year = album.year,
                    trackCount = album.trackCount,
                    coverFile = coverFile,
                    onClick = { onAlbumClick(album) }
                )
            }
        }
    }
}