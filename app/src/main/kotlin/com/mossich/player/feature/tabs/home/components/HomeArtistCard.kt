package com.mossich.player.feature.tabs.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.mossich.player.R
import com.mossich.player.core.designsystem.theme.MossichTheme
import java.io.File

/** Same thickness as BottomPanelTopBorder in MainScreen. */
private val DecoBorderWidth = 1.dp

@Composable
fun HomeArtistCard(
    artistName: String,
    imageFile: File?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val fillColor = MossichTheme.colors.e1
    val titleColor = MossichTheme.colors.text.primary
    val placeholderIconColor = MossichTheme.colors.icon.deco.e1
    val borderColor = MossichTheme.colors.border.deco.e1

    Column(
        modifier = modifier
            .width(76.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(fillColor)
                .drawWithContent {
                    drawContent()
                    val stroke = DecoBorderWidth.toPx()
                    val inset = stroke / 2f
                    val path = Path().apply {
                        addOval(
                            Rect(
                                left = inset,
                                top = inset,
                                right = size.width - inset,
                                bottom = size.height - inset
                            )
                        )
                    }
                    drawPath(
                        path = path,
                        color = borderColor,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_artist_filled),
                contentDescription = null,
                tint = placeholderIconColor,
                modifier = Modifier.size(28.dp)
            )
            if (imageFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(imageFile)
                        .size(Size(72 * 3, 72 * 3))
                        .build(),
                    contentDescription = artistName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        Text(
            text = artistName,
            style = MaterialTheme.typography.bodySmall,
            color = titleColor,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}