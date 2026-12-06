package com.mossich.player.feature.tabs.artists

import com.mossich.player.core.designsystem.theme.MossichTheme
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mossich.player.R
import com.mossich.player.feature.tabs.artists.components.ArtistCircle
import com.mossich.player.core.designsystem.theme.screenTitle
import androidx.lifecycle.viewmodel.compose.viewModel
/**
 * Artists screen of Mossich.
 *
 * Shows a 2-column grid with 160dp circles (with the real artist cover
 * when the enrichment pipeline resolved it, or a placeholder in the
 * meantime) and the artist name below. The header (title + count) is
 * part of the scroll along with the circles.
 *
 * **Remote enrichment (MusicBrainz → Fanart.tv → Room → disk → Coil)**:
 * when entering the tab, a [LaunchedEffect] triggers
 * [com.mossich.player.core.data.repository.ArtistImageRepository.enrichArtists]
 * with the distinct artist names. The repository is cache-first (does
 * not repeat already resolved requests) and sequential with ~1.1s
 * between calls (MusicBrainz rate limit). The resolved images reach the
 * cells reactively via
 * [com.mossich.player.core.data.repository.ArtistImageRepository.artistImages].
 *
 * **Separate component**: each grid cell is rendered with [ArtistCircle]
 * (independent file in `artists/components/`), which concentrates the
 * circle geometry and receives the image [java.io.File] when it exists.
 * This screen is reserved for orchestration: data, enrichment, header,
 * fade and grid.
 *
 * **Conditional top fade effect**: a vertical gradient is drawn at the
 * top of the scroll area (from opaque background color to transparent
 * downwards), but ONLY when the user scrolls. At rest (list at the top,
 * no scroll) the fade is off (alpha 0), so it does not affect the count
 * text or the first circle. As soon as scroll is detected, the fade
 * turns on progressively (0 → 1) until it reaches its maximum intensity
 * after 48dp of travel.
 *
 * **Optical geometry identical to TracksScreen**: the title and count
 * use the same paddings (start=24dp, top=8dp, end=15dp) and separations
 * (8dp between title and count, 24dp between count and first circle) as
 * the tracks screen, guaranteeing consistent visual alignment between
 * tabs.
 *
 * @param modifier Optional Compose modifier.
 */
@Composable
fun ArtistsScreen(
    modifier: Modifier = Modifier,
    viewModel: ArtistsViewModel = viewModel()
) {
    // Sorted unique artists and image map: come from the ViewModel
    val artists by viewModel.artists.collectAsState()
    val artistImages by viewModel.artistImages.collectAsState()
    val screenTitleColor = MossichTheme.colors.text.primary
    val tracksCountTextColor = MossichTheme.colors.text.secondary
    val backgroundColor = MossichTheme.colors.bg
    val gridState = rememberLazyGridState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with tab title and artist count as the first scroll item.
            // They scroll up together with the circles.
            // Optical geometry (below the status bar):
            // - Icon base: 35dp
            // - Title: 35 + 20 = 55dp (compensating ~4dp of leading of the 36sp font)
            // - Scroll viewport: 43dp (defined in MainScreen)
            // - Title top padding: 55 - 43 - 4 = 8dp (optical compensation)
            // - Count: 8dp below the title
            // - List: 24dp below the count
            // - start = 24dp: aligned with the menu icon glyph
            //   (12dp of the grid contentPadding + 12dp of its own = 24dp)
            item(
                key = "artists_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 51.dp, end = 3.dp, bottom = 24.dp)
                ) {
                    // Tab title
                    Text(
                        text = stringResource(R.string.artists_screen_placeholder),
                        style = screenTitle(),
                        color = screenTitleColor,
                        textAlign = TextAlign.Start
                    )

                    // Artist count (8dp below the title)
                    Text(
                        text = stringResource(R.string.main_artists_count, artists.size),
                        style = MaterialTheme.typography.bodyLarge,
                        color = tracksCountTextColor,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            // Artist grid: each cell delegates its visual to ArtistCircle
            items(
                items = artists,
                key = { artistName -> artistName }
            ) { artistName ->
                ArtistCircle(
                    artistName = artistName,
                    imageFile = artistImages[artistName]
                )
            }
        }
    }
}