package com.mossich.player.feature.tabs.albums

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mossich.player.R
import com.mossich.player.core.model.Album
import com.mossich.player.core.model.Song
import com.mossich.player.feature.tabs.albums.components.AlbumDetailTopBar
import com.mossich.player.feature.tabs.albums.components.AlbumDetailTrackRow
import com.mossich.player.feature.tabs.albums.components.AlbumHeroCard
import androidx.lifecycle.viewmodel.compose.viewModel
/**
 * Detail screen of a specific album.
 *
 * Shows the selected album with all its information: cover, title,
 * artist, metadata (year, tracks, total duration), action buttons
 * (Play, Shuffle) and the full list of songs sorted by track number
 * (or alphabetically if they have none).
 *
 * ## Composition (top to bottom)
 * 1. **TopBar** with back button + "ALBUM" breadcrumb
 * 2. **Hero card** (AlbumHeroCard) with cover, info and chips
 * 3. **Action row** with Play and Shuffle buttons
 * 4. **"Songs" header** (20sp, bold)
 * 5. **Song list** using AlbumDetailTrackRow (with track number
 *    instead of cover)
 *
 * ## Navigation
 * Receives [onBack] as a callback to return to the album list.
 * The parent screen (AlbumsScreen) manages the navigation state.
 *
 * ## Playback
 * - Play button: calls `playbackController.playSong()` with the first
 *   song of the album as the target, and the full list as the queue
 *   (queueId = QUEUE_ALBUM).
 * - Shuffle button: placeholder TODO to implement in a future phase.
 *
 * ## Current track indicator
 * Each AlbumDetailTrackRow observes the `currentMediaId` of the
 * PlaybackController and draws the bordered box if it matches its
 * song.id.
 *
 * @param album Album to show (domain model).
 * @param onBack Callback to return to the album list.
 * @param modifier External modifier.
 * @param viewModel ViewModel shared with [AlbumsScreen] (same
 *        instance): provides the album's songs and playback.
 */
@Composable
fun AlbumDetailScreen(
    album: Album,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlbumsViewModel = viewModel()
) {
    // Album songs (sorted), total duration and current track
    // come from the ViewModel.
    val detail by viewModel.albumDetail.collectAsState()
    val albumSongs = detail.songs
    val totalDurationMs = detail.totalDurationMs
    val currentMediaId by viewModel.currentMediaId.collectAsState()

    val titleColor = MossichTheme.colors.text.primary
    val backgroundColor = MossichTheme.colors.bg

    val coverFile = album.coverPath?.let { viewModel.coverFile(it) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 8.dp,
                bottom = 24.dp
            )
        ) {
            // TopBar
            item(key = "topbar") {
                AlbumDetailTopBar(onBack = onBack)
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Hero card
            item(key = "hero") {
                AlbumHeroCard(
                    title = album.title,
                    artist = album.artist,
                    year = album.year,
                    trackCount = album.trackCount,
                    totalDurationMs = totalDurationMs,
                    coverFile = coverFile
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Action row (Play + Shuffle)
            item(key = "actions") {
                AlbumActionsRow(
                    onPlayClick = viewModel::playAlbum,
                    onShuffleClick = { /* TODO: implement shuffle */ }
                )
                Spacer(modifier = Modifier.height(28.dp))
            }

            // "Songs" header
            item(key = "tracks_header") {
                Text(
                    text = stringResource(R.string.album_detail_tracks_header),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        letterSpacing = (-0.02).sp
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = titleColor,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            // Song list
            itemsIndexed(
                items = albumSongs,
                key = { _, song -> song.id }
            ) { index, song ->
                AlbumDetailTrackRow(
                    song = song,
                    trackIndex = index + 1,
                    isCurrentTrack = currentMediaId == song.id.toString(),
                    onClick = { viewModel.playSong(song) },
                    onMoreClick = { /* TODO: options menu */ }
                )
            }
        }
    }
}

/**
 * Row of action buttons: "Play" (filled, high contrast) and
 * Shuffle (icon button, surface L1).
 *
 * @param onPlayClick Callback when "Play" is tapped.
 * @param onShuffleClick Callback when the shuffle button is tapped.
 * @param modifier External modifier.
 */
@Composable
private fun AlbumActionsRow(
    onPlayClick: () -> Unit,
    onShuffleClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val surfaceL1 = MossichTheme.colors.surface
    val borderL1 = MossichTheme.colors.border.deco.surface
    val highContrastColor = MossichTheme.colors.text.primary
    val inverseColor = MossichTheme.colors.bg
    val iconColor = MossichTheme.colors.icon.active.surface
    val playInteractionSource = remember { MutableInteractionSource() }
    val shuffleInteractionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Play button (filled, high contrast)
        Row(
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(highContrastColor)
                .clickable(
                    interactionSource = playInteractionSource,
                    indication = null,
                    onClick = onPlayClick
                )
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_play_arrow_filled),
                contentDescription = null,
                tint = inverseColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.size(10.dp))
            Text(
                text = stringResource(R.string.album_detail_play),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp
                ),
                fontWeight = FontWeight.Bold,
                color = inverseColor
            )
        }

        // Shuffle button (icon button)
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(surfaceL1)
                .border(1.dp, borderL1, RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = shuffleInteractionSource,
                    indication = null,
                    onClick = onShuffleClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_shuffle),
                contentDescription = stringResource(R.string.album_detail_cd_shuffle),
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}