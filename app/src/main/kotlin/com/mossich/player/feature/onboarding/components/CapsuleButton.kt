package com.mossich.player.feature.onboarding.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mossich.player.R

/**
 * Reusable Splash capsule (Start / Finish).
 *
 * - [filled] = true: solid capsule with surface background (layer 1
 *   in all 3 themes), text and arrow in text.primary, and an inner
 *   circle with MossichTheme.colors.e1 (layer 2, elevated surface
 *   level 2 according to the color document). Includes a circular
 *   icon with arrow at the end of the text.
 * - [filled] = false: capsule with border, for secondary actions.
 *
 * All colors come from theme semantic slots or the new
 * CompositionLocals (MossichTheme.colors.e1), so the button
 * automatically adapts to the three themes without needing
 * conditional logic by ThemeMode.
 */
@Composable
fun CapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true
) {
    val capsuleColor = if (filled) {
        MossichTheme.colors.surface
    } else {
        Color.Transparent
    }
    val contentColor = if (filled) {
        MossichTheme.colors.text.primary
    } else {
        MossichTheme.colors.text.primary
    }
    val circleBgColor = MossichTheme.colors.e1

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = capsuleColor,
        contentColor = contentColor,
        border = if (filled) {
            null
        } else {
            BorderStroke(1.dp, MossichTheme.colors.border.deco.bg)
        }
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 52.dp)
                .padding(start = 28.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor
            )

            if (filled) {
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(circleBgColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}