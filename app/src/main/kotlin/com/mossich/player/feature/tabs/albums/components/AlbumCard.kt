package com.mossich.player.feature.tabs.albums.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextAlign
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

private val CardCornerSize = 20.dp
private val CoverCornerSize = 14.dp
private val CardPadding = 10.dp
private val CoverToInfoSpacing = 12.dp
private val PlaceholderIconSize = 100.dp
private val DecoBorderWidth = 1.dp

/**
 * Album card (AlbumsScreen / Home grid).
 * Path+Stroke borders; no "New" badge.
 */
@Composable
fun AlbumCard(
    title: String,
    artist: String,
    year: Int?,
    trackCount: Int,
    coverFile: File?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val metaColor = MossichTheme.colors.text.tertiary
    val placeholderBg = MossichTheme.colors.e1
    val placeholderIconColor = MossichTheme.colors.icon.deco.e1
    val surfaceL1 = MossichTheme.colors.surface
    val borderL1 = MossichTheme.colors.border.deco.surface
    val borderL2 = MossichTheme.colors.border.deco.e1
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(CardCornerSize)
    val coverShape = RoundedCornerShape(CoverCornerSize)

    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(surfaceL1)
            .decoBorder(borderL1, CardCornerSize)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(CardPadding)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(coverShape)
                .background(placeholderBg)
                .decoBorder(borderL2, CoverCornerSize),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_album_filled),
                contentDescription = null,
                tint = placeholderIconColor,
                modifier = Modifier.size(PlaceholderIconSize)
            )
            if (coverFile != null) {
                val thumbnailPx = (170 * density.density).toInt()
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(coverFile)
                        .size(Size(thumbnailPx, thumbnailPx))
                        .build(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(coverShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(CoverToInfoSpacing))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    letterSpacing = (-0.02).sp
                ),
                color = titleColor,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = artist,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (year != null) {
                    stringResource(R.string.album_year_tracks, year, trackCount)
                } else {
                    stringResource(R.string.album_tracks_count, trackCount)
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    letterSpacing = 0.01.sp
                ),
                color = metaColor,
                maxLines = 1,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
        }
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