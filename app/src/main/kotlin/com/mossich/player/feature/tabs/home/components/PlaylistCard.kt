package com.mossich.player.feature.tabs.home.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.mossich.player.R
import java.io.File

/**
 * Playlist card with a 2x2 mosaic of covers + title + counter.
 *
 * @param title Playlist name.
 * @param countText Formatted text (e.g. "32 songs").
 * @param coverFiles List of up to 4 cover files for the mosaic.
 * @param onClick Callback when the card is tapped.
 */
@Composable
fun PlaylistCard(
    title: String,
    countText: String,
    coverFiles: List<File?>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val surfaceL1 = MossichTheme.colors.surface
    val surfaceL2 = MossichTheme.colors.e1
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val placeholderIconColor = MossichTheme.colors.icon.deco.e1

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceL1)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 2x2 mosaic
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(surfaceL2)
        ) {
            // Check if there is at least one cover
            val hasAnyCover = coverFiles.any { it != null }

            if (!hasAnyCover) {
                // Centered placeholder
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_playlist_play),
                        contentDescription = null,
                        tint = placeholderIconColor,
                        modifier = Modifier.fillMaxSize(0.4f)
                    )
                }
            } else {
                // 2x2 grid of covers
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        MosaicCell(
                            coverFile = coverFiles.getOrNull(0),
                            modifier = Modifier.weight(1f)
                        )
                        MosaicCell(
                            coverFile = coverFiles.getOrNull(1),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        MosaicCell(
                            coverFile = coverFiles.getOrNull(2),
                            modifier = Modifier.weight(1f)
                        )
                        MosaicCell(
                            coverFile = coverFiles.getOrNull(3),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Title
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = titleColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Counter
        Text(
            text = countText,
            style = MaterialTheme.typography.labelSmall,
            color = subtitleColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Individual cell of the playlist's 2x2 mosaic.
 * Shows the cover or an L2 background if there is no cover.
 */
@Composable
private fun MosaicCell(
    coverFile: File?,
    modifier: Modifier = Modifier
) {
    val surfaceL2 = MossichTheme.colors.e1

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(4.dp))
            .background(surfaceL2)
    ) {
        if (coverFile != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(coverFile)
                    .size(Size(100, 100))
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}