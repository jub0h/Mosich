package com.mossich.player.feature.onboarding.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mossich.player.R
/**
 * State of a permission on a splash card.
 * - [GRANTED]: permission granted, shows a green check icon.
 * - [DENIED]: permission not granted, shows a red X icon.
 * - `null`: no icon (used on language cards).
 */
enum class PermissionState {
    GRANTED,
    DENIED
}

/**
 * Reusable splash card, following the reference style: circular icon
 * on the left, title and description.
 *
 * Used for both permission cards and language cards.
 * - [selected]: highlights the border with [MossichTheme.colors.border.active]
 *   (maximum contrast in all 3 themes) for the active language.
 * - [permissionState]: shows the permission state icon with a smooth
 *   transition (Crossfade) between a red X (DENIED) and a green check
 *   (GRANTED). `null` for cards without a state icon (languages).
 * - [iconAsFlag]: when true, the icon fills the full 44dp of the circle
 *   with a circular clip and no tint (preserves the original flag
 *   colors). When false, the icon is 22dp with the icon.active.e1 tint
 *   (standard behavior).
 * - [roundTop] / [roundBottom]: control corner rounding to build
 *   "joined panel" groups: the first card of the group rounds the top,
 *   the last rounds the bottom, and the middle ones stay square and
 *   aligned.
 *
 * The circle containing the icon uses MossichTheme.colors.e1 (elevated
 * surface token). The icon inside the circle and the card title use
 * icon.active.e1 / text.primary (maximum contrast in all 3 themes),
 * except when iconAsFlag is true (flags keep their original colors).
 */
@Composable
fun SetupCard(
    @DrawableRes icon: Int,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    selected: Boolean = false,
    permissionState: PermissionState? = null,
    iconAsFlag: Boolean = false,
    roundTop: Boolean = true,
    roundBottom: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val border = if (selected) {
        BorderStroke(2.dp, MossichTheme.colors.border.active.surface)
    } else {
        null
    }

    val shape = RoundedCornerShape(
        topStart = if (roundTop) 20.dp else 0.dp,
        topEnd = if (roundTop) 20.dp else 0.dp,
        bottomStart = if (roundBottom) 20.dp else 0.dp,
        bottomEnd = if (roundBottom) 20.dp else 0.dp
    )

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        MossichTheme.colors.e1,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (iconAsFlag) {
                    // Flag mode: the icon fills the full 44dp of the circle,
                    // with a circular clip and no tint (preserves original colors).
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    )
                } else {
                    // Standard mode: 22dp icon with the icon.active.e1 tint.
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = MossichTheme.colors.icon.active.e1,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MossichTheme.colors.text.primary
                )
                if (body != null) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MossichTheme.colors.text.secondary
                    )
                }
            }

            // Permission state icon with a smooth transition (Crossfade)
            // between a red X (DENIED) and a green check (GRANTED).
            if (permissionState != null) {
                Spacer(Modifier.width(8.dp))
                Crossfade(
                    targetState = permissionState,
                    animationSpec = tween(durationMillis = 200)
                ) { state ->
                    val (iconRes, tint) = when (state) {
                        PermissionState.GRANTED -> R.drawable.ic_check_circle_filled to MossichTheme.colors.success.fg
                        PermissionState.DENIED -> R.drawable.ic_cancel_filled to MossichTheme.colors.error.fg
                    }
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MossichTheme.colors.surface,
            contentColor = MossichTheme.colors.text.primary,
            border = border,
            content = content
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MossichTheme.colors.surface,
            contentColor = MossichTheme.colors.text.primary,
            border = border,
            content = content
        )
    }
}