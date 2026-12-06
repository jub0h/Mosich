package com.mossich.player.core.designsystem.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mossich.player.R
import com.mossich.player.core.model.Playlist

/** Height of each playlist row in dp. */
private val PlaylistRowHeight = 64.dp

/** Size of the playlist icon in dp. */
private val PlaylistIconSize = 40.dp

/**
 * Individual playlist row (shell).
 *
 * Displays the playlist name and its song count. The geometry is
 * identical to TrackRow (64dp tall, consistent paddings) to maintain
 * visual coherence across tabs.
 *
 * **Internal visibility**: allows reuse from SearchScreen to display
 * playlist search results without duplicating code.
 *
 * ## Coming soon (polished UI phase)
 * - Custom icon (mosaic of cover arts from the first songs, or
 *   thematic icon).
 * - more_vert action button to edit/delete.
 * - Navigation to the playlist detail screen.
 */
@Composable
internal fun PlaylistRow(
    playlist: Playlist,
    modifier: Modifier = Modifier
) {
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val placeholderBg = MossichTheme.colors.surface

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(PlaylistRowHeight)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Playlist icon placeholder (shell; in the polished UI phase
        // it will be a cover mosaic or a thematic icon)
        Box(
            modifier = Modifier
                .size(PlaylistIconSize)
                .background(placeholderBg, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_playlist_play),
                contentDescription = null,
                tint = MossichTheme.colors.icon.deco.surface,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.main_songs_count, playlist.songCount),
                style = MaterialTheme.typography.bodyMedium,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}