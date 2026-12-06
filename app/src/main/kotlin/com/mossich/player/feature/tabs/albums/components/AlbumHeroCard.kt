package com.mossich.player.feature.tabs.albums.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.mossich.player.R
import com.mossich.player.core.designsystem.theme.MossichTheme
import java.io.File

private val HeroCoverSize = 116.dp
private val HeroCardCorner = 24.dp
private val HeroCoverCorner = 18.dp
private val HeroCardPadding = 14.dp
private val DecoBorderWidth = 1.dp

/**
 * Hero card of the album detail.
 * Cover + title/artist + chips (year, tracks, duration).
 * Path+Stroke borders; no "New" badge.
 */
@Composable
fun AlbumHeroCard(
    title: String,
    artist: String,
    year: Int?,
    trackCount: Int,
    totalDurationMs: Long,
    coverFile: File?,
    modifier: Modifier = Modifier
) {
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val surfaceL1 = MossichTheme.colors.surface
    val surfaceL2 = MossichTheme.colors.e1
    val borderL1 = MossichTheme.colors.border.deco.surface
    val borderL2 = MossichTheme.colors.border.deco.e1
    val placeholderIconColor = MossichTheme.colors.icon.deco.e1
    val density = LocalDensity.current
    val cardShape = RoundedCornerShape(HeroCardCorner)
    val coverShape = RoundedCornerShape(HeroCoverCorner)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(surfaceL1)
            .decoBorder(borderL1, HeroCardCorner)
            .padding(HeroCardPadding)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(HeroCoverSize)
                    .clip(coverShape)
                    .background(surfaceL2)
                    .decoBorder(borderL2, HeroCoverCorner),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_album_filled),
                    contentDescription = null,
                    tint = placeholderIconColor,
                    modifier = Modifier.size(48.dp)
                )
                if (coverFile != null) {
                    val thumbnailPx = with(density) { HeroCoverSize.roundToPx() }
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(coverFile)
                            .size(Size(thumbnailPx, thumbnailPx))
                            .build(),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(HeroCoverSize)
                            .clip(coverShape)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 22.sp,
                        letterSpacing = (-0.035).sp
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (year != null) {
                SpecChip(text = year.toString())
            }
            SpecChip(
                text = stringResource(R.string.album_detail_tracks_count_format, trackCount)
            )
            SpecChip(text = formatAlbumDuration(totalDurationMs))
        }
    }
}

@Composable
private fun SpecChip(text: String) {
    val surfaceL2 = MossichTheme.colors.e1
    val borderL2 = MossichTheme.colors.border.deco.e1
    val textColor = MossichTheme.colors.text.secondary

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(surfaceL2)
            .decoBorder(borderL2, 999.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                letterSpacing = 0.04.sp
            ),
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Composable
private fun formatAlbumDuration(durationMs: Long): String {
    val totalMinutes = durationMs / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        stringResource(
            R.string.album_detail_total_duration_hours_minutes,
            hours.toInt(),
            minutes.toInt()
        )
    } else {
        stringResource(R.string.album_detail_total_duration_minutes, minutes.toInt())
    }
}

private fun Modifier.decoBorder(color: Color, corner: Dp): Modifier = this.drawWithContent {
    drawContent()
    val stroke = DecoBorderWidth.toPx()
    val inset = stroke / 2f
    val r = (corner.toPx() - inset).coerceAtLeast(0f)
    val path = Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(
                    left = inset,
                    top = inset,
                    right = size.width - inset,
                    bottom = size.height - inset
                ),
                cornerRadius = CornerRadius(r, r)
            )
        )
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}