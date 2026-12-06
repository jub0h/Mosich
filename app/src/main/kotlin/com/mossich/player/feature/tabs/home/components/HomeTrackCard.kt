package com.mossich.player.feature.tabs.home.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
 * Track card for the horizontal LazyRow in HomeScreen.
 * Shows a 108x108dp cover, title and artist.
 *
 * @param title Song/album title.
 * @param subtitle Subtitle (artist).
 * @param coverFile Cover file on disk, null if it has none.
 * @param onClick Callback when the card is tapped.
 */
@Composable
fun HomeTrackCard(
    title: String,
    subtitle: String,
    coverFile: File?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val surfaceL2 = MossichTheme.colors.e1
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val placeholderIconColor = MossichTheme.colors.icon.deco.e1

    Column(
        modifier = modifier
            .width(108.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.Start
    ) {
        // 108x108dp cover
        Box(
            modifier = Modifier
                .size(108.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(surfaceL2),
            contentAlignment = Alignment.Center
        ) {
            // Placeholder icon
            Icon(
                painter = painterResource(id = R.drawable.ic_music_note_filled),
                contentDescription = null,
                tint = placeholderIconColor,
                modifier = Modifier.size(26.dp)
            )

            // Real cover on top
            if (coverFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(coverFile)
                        .size(Size(108 * 3, 108 * 3))
                        .build(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(108.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Title
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = titleColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Subtitle (artist)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = subtitleColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}