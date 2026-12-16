package com.mosich.player.feature.playback.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import kotlinx.coroutines.launch

/** Horizontal breathing room inside the capsule, before the first / after the last button. */
private val PillHorizontalPadding = 8.dp

/** Vertical breathing room inside the capsule. */
private val PillVerticalPadding = 4.dp

/** Decoration hairline around the capsule. */
private val PillBorderWidth = 1.dp

/** Touch target of each pill button (project minimum). Larger than the glyph. */
private val PillButtonTouchSize = 44.dp

/** Glyph size inside the pill (matches the previous secondary actions). */
private val PillButtonIconSize = 24.dp

/** Fully-rounded capsule shape. */
private val PillShape = RoundedCornerShape(percent = 50)

// Two-phase press bounce, identical to the mini player transport buttons.
private const val PillPressScale = 0.86f
private const val PillPressDamping = 1f
private const val PillPressStiffness = 1600f
private const val PillReleaseDamping = 0.38f
private const val PillReleaseStiffness = 520f
private const val PillQuickTapContractMillis = 70
private const val PillPressShownDelta = 0.03f

/**
 * Capsule toolbar with the Now Playing secondary actions.
 *
 * A solid surface pill with a decoration hairline, centered below the transport controls and just
 * above the system gesture bar. Holds edit-audio, lyrics, favorite and queue (the "more" action was
 * removed). Each glyph uses the mini player's two-phase press bounce while its 44dp touch box stays
 * still.
 */
@Composable
internal fun NowPlayingActionsPill(
    onEditAudio: () -> Unit,
    onLyrics: () -> Unit,
    onFavorite: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(MosichTheme.colors.surface, PillShape)
            .border(PillBorderWidth, MosichTheme.colors.border.deco.surface, PillShape)
            .padding(horizontal = PillHorizontalPadding, vertical = PillVerticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NowPlayingPillButton(
            iconRes = R.drawable.ic_edit_audio,
            contentDescription = stringResource(R.string.cd_edit_audio),
            onClick = onEditAudio
        )
        NowPlayingPillButton(
            iconRes = R.drawable.ic_lyrics_filled,
            contentDescription = stringResource(R.string.cd_lyrics),
            onClick = onLyrics
        )
        NowPlayingPillButton(
            iconRes = R.drawable.ic_favorite_outline,
            contentDescription = stringResource(R.string.cd_favorite),
            onClick = onFavorite
        )
        NowPlayingPillButton(
            iconRes = R.drawable.ic_queue_music,
            contentDescription = stringResource(R.string.cd_queue),
            onClick = onQueue
        )
    }
}

/**
 * Pill button: 44dp square touch area with the glyph centered, no ripple.
 *
 * Same bounce as [MiniPlayerIconButton]: an [Animatable] over the raw press interactions drives a
 * stiff critically-damped contraction, an underdamped release with one overshoot, and a forced
 * 70ms contraction for quick taps. Only the glyph scales; the touch box never moves.
 */
@Composable
private fun NowPlayingPillButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interaction) {
        var pressed = 0
        interaction.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    pressed++
                    launch {
                        scale.animateTo(
                            targetValue = PillPressScale,
                            animationSpec = spring(
                                dampingRatio = PillPressDamping,
                                stiffness = PillPressStiffness
                            )
                        )
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    pressed = (pressed - 1).coerceAtLeast(0)
                    if (pressed == 0) {
                        launch {
                            if (scale.value > PillPressScale + PillPressShownDelta) {
                                scale.animateTo(
                                    targetValue = PillPressScale,
                                    animationSpec = tween(
                                        durationMillis = PillQuickTapContractMillis
                                    )
                                )
                            }
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = PillReleaseDamping,
                                    stiffness = PillReleaseStiffness
                                )
                            )
                        }
                    }
                }
            }
        }
    }
    val tint = MosichTheme.colors.icon.active.surface
    Box(
        modifier = Modifier
            .size(PillButtonTouchSize)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(PillButtonIconSize)
                .graphicsLayer {
                    val currentScale = scale.value
                    scaleX = currentScale
                    scaleY = currentScale
                }
        )
    }
}