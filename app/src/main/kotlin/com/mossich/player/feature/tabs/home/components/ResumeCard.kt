package com.mossich.player.feature.tabs.home.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
 * "Keep listening" card — shows the last played song with cover, title,
 * artist, context and a chevron on the right indicating that the
 * context can be navigated to.
 *
 * @param title Song title.
 * @param artist Artist name.
 * @param context Context text (e.g. "Playing from Album").
 * @param coverFile Cover file on disk, null if it has none.
 * @param onCardClick Callback when the card is tapped (navigate to the
 *        context).
 */
@Composable
fun ResumeCard(
    title: String,
    artist: String,
    context: String,
    coverFile: File?,
    modifier: Modifier = Modifier,
    onCardClick: () -> Unit = {}
) {
    val surfaceL1 = MossichTheme.colors.surface
    val surfaceL2 = MossichTheme.colors.e1
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val placeholderIconColor = MossichTheme.colors.icon.deco.e1
    val chevronColor = MossichTheme.colors.icon.inactive.surface

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceL1)
            .clickable(onClick = onCardClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 54x54dp cover
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(surfaceL2),
            contentAlignment = Alignment.Center
        ) {
            // Placeholder icon
            Icon(
                painter = painterResource(id = R.drawable.ic_music_note_filled),
                contentDescription = null,
                tint = placeholderIconColor,
                modifier = Modifier.size(22.dp)
            )

            // Real cover on top
            if (coverFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(coverFile)
                        .size(Size(54 * 3, 54 * 3))
                        .build(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Info
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = context,
                style = MaterialTheme.typography.labelSmall,
                color = subtitleColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = titleColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = artist,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Navigation indicator chevron
        Icon(
            painter = painterResource(id = R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = chevronColor,
            modifier = Modifier.size(20.dp)
        )
    }
}