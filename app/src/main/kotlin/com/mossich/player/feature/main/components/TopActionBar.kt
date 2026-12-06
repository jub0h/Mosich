package com.mossich.player.feature.main.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mossich.player.R
import com.mossich.player.core.designsystem.theme.MossichTheme

/** Diameter of the menu circle and height of the right pill. */
private val ControlSize = 40.dp

/** Size of the glyphs inside circle / pill. */
private val GlyphSize = 22.dp

/** Same thickness as BottomPanelTopBorder in MainScreen. */
private val DecoBorderWidth = 1.dp

/**
 * Top action bar.
 *
 * - Left: menu in circle (`surface` + Path+Stroke border).
 * - Right: search + settings pill (same border).
 *
 * No own top padding: the parent applies `statusBarsPadding`.
 * Fixed controls (don't scroll); no scrim/fade behind.
 */
@Composable
fun TopActionBar(
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    val iconColor = MossichTheme.colors.icon.active.surface
    val controlBg = MossichTheme.colors.surface
    val borderColor = MossichTheme.colors.border.deco.surface

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Menu — circle with Path+Stroke border
        Box(
            modifier = Modifier
                .size(ControlSize)
                .clip(CircleShape)
                .background(controlBg)
                .circleDecoBorder(borderColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onMenuClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_menu),
                contentDescription = stringResource(R.string.cd_menu),
                tint = iconColor,
                modifier = Modifier.size(GlyphSize)
            )
        }

        // Search + settings — pill with Path+Stroke border
        Row(
            modifier = Modifier
                .height(ControlSize)
                .clip(RoundedCornerShape(percent = 50))
                .background(controlBg)
                .pillDecoBorder(borderColor),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(ControlSize)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSearchClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_search),
                    contentDescription = stringResource(R.string.cd_search),
                    tint = iconColor,
                    modifier = Modifier.size(GlyphSize)
                )
            }
            Box(
                modifier = Modifier
                    .size(ControlSize)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSettingsClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_settings_filled),
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = iconColor,
                    modifier = Modifier.size(GlyphSize)
                )
            }
        }
    }
}

private fun Modifier.circleDecoBorder(color: Color): Modifier = this.drawWithContent {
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
        color = color,
        style = Stroke(width = stroke, cap = StrokeCap.Round)
    )
}

private fun Modifier.pillDecoBorder(color: Color): Modifier = this.drawWithContent {
    drawContent()
    val stroke = DecoBorderWidth.toPx()
    val inset = stroke / 2f
    val r = (size.minDimension / 2f - inset).coerceAtLeast(0f)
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