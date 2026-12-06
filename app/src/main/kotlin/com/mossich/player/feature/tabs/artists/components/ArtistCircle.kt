package com.mossich.player.feature.tabs.artists.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.mossich.player.R
import java.io.File

/** Diameter of the artist circle (cover via MusicBrainz/Fanart.tv). */
private val ArtistCircleSize = 160.dp

/** Size of the placeholder icon centered inside the circle. */
private val ArtistPlaceholderIconSize = 100.dp

/** Vertical separation between the bottom edge of the circle and the name. */
private val CircleToNameSpacing = 6.dp

/**
 * Visual component of an individual artist in the grid of the Artists
 * tab.
 *
 * Renders the real artist cover when [imageFile] exists (resolved by
 * the MusicBrainz → Fanart.tv → Room → disk pipeline and loaded with
 * Coil), or a circular placeholder in the meantime, keeping exactly
 * the same dimensions in both cases.
 *
 * ## Optical geometry
 * - Circle: 160dp × 160dp with [CircleShape].
 * - Real image: [ContentScale.Crop] clipping inside the circle, with
 *   Coil downsampling to 160dp in pixels (same memory pattern as
 *   TrackRow: avoids decoding the full image).
 * - Placeholder icon: 100dp centered vertically and horizontally.
 * - Circle → name separation: 6dp.
 * - Name: centered, [MaterialTheme.typography.bodyMedium],
 *   `onBackground` color, maximum 2 lines, horizontal padding of 8dp
 *   so it does not touch the edges of its column.
 * - The vertical separation between rows (12dp) does NOT live here:
 *   the parent grid decides it via `verticalArrangement`, because it
 *   is a property of the grid, not of the component.
 *
 * ## Colors
 * The placeholder reuses the same colors as the track cover
 * placeholders: `surface` background and icon with
 * [MossichTheme.colors.icon.deco], keeping visual consistency across
 * the themes (Light / Dark / Night).
 *
 * @param artistName Name of the artist to show below the circle.
 * @param imageFile Image file on disk resolved by
 *                  [com.mossich.player.core.data.repository.ArtistImageRepository];
 *                  null if the artist does not have an image yet
 *                  (placeholder).
 * @param modifier External modifier applied by the parent (grid).
 */
@Composable
fun ArtistCircle(
    artistName: String,
    imageFile: File? = null,
    modifier: Modifier = Modifier
) {
    val placeholderBg = MossichTheme.colors.surface
    val placeholderIconColor = MossichTheme.colors.icon.deco.surface
    val density = LocalDensity.current

    // Thumbnail size in pixels for Coil: downsampling during decode
    // (inSampleSize) instead of decoding the full image, reducing the
    // memory peak in long grids.
    val thumbnailPx = remember(density) {
        (ArtistCircleSize.value * density.density).toInt()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        // 160dp circle: cropped real image or placeholder with icon
        Box(
            modifier = Modifier
                .size(ArtistCircleSize)
                .clip(CircleShape)
                .background(placeholderBg),
            contentAlignment = Alignment.Center
        ) {
            // Placeholder icon (always drawn underneath)
            Icon(
                painter = painterResource(id = R.drawable.ic_artist_filled),
                contentDescription = null,
                tint = placeholderIconColor,
                modifier = Modifier.size(ArtistPlaceholderIconSize)
            )

            // Real cover on top of the placeholder (only if it exists on disk)
            if (imageFile != null) {
                val request = ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                    .data(imageFile)
                    .size(Size(thumbnailPx, thumbnailPx))
                    .build()
                AsyncImage(
                    model = request,
                    contentDescription = artistName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 6dp separation between circle and name
        Spacer(modifier = Modifier.size(CircleToNameSpacing))

        // Artist name centered below the circle
        Text(
            text = artistName,
            style = MaterialTheme.typography.bodyMedium,
            color = MossichTheme.colors.text.primary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}