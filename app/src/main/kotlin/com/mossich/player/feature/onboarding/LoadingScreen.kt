package com.mossich.player.feature.onboarding

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mossich.player.R
import com.mossich.player.feature.onboarding.components.FloatingIconsBackground
import com.mossich.player.feature.onboarding.components.TypewriterText
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
/**
 * Loading screen of the splash (subsequent launches).
 *
 * Design:
 * - Floating-icon background (same component and colors as the welcome
 *   screen) behind all content.
 * - Official app logo (ic_app_logo), 160dp, horizontally centered and
 *   placed right above the text. Rendered WITHOUT tint to preserve its
 *   original colors (red background #C1121F and white symbol).
 * - Below the logo (10dp apart), typewriter-effect text: line 1 is the
 *   app name (bold displaySmall) and line 2 is the localized tagline
 *   (italic titleMedium).
 * - The group (logo + text) is centered on the screen via
 *   Alignment.Center, leaving the logo above the center and the text
 *   below it, with the logo immediately on top of the text.
 * - Three loading dots horizontally centered right above the navigation
 *   bar (without drawing over it), with the usual animation and colors
 *   (onBackground in all themes).
 *
 * Transition:
 * - Double-condition logic: [onReady] is called only when the MediaStore
 *   scan has finished AND the text has finished typing.
 *   - If the library finishes before the text: wait for the text.
 *   - If the text finishes before the library: wait for the library.
 * - OnboardingActivity then decides whether to transition to MainActivity
 *   (temporary flag ENABLE_MAIN_ACTIVITY_TRANSITION).
 */
@Composable
fun LoadingScreen(
    onReady: () -> Unit,
    viewModel: LoadingViewModel = viewModel()
) {
    // The library scan runs in LoadingViewModel.
    val libraryLoaded by viewModel.libraryLoaded.collectAsState()
    var textFinished by remember { mutableStateOf(false) }

    // Only transition when both conditions are met.
    LaunchedEffect(libraryLoaded, textFinished) {
        if (libraryLoaded && textFinished) {
            onReady()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MossichTheme.colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // z-order 1: floating icons distributed across the whole screen
        FloatingIconsBackground()

        // z-order 2: logo + typed text, centered as a group
        // (logo right above the text, 10dp apart)
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_app_logo),
                contentDescription = null,
                // No tint: the logo's original colors are preserved
                // (red background #C1121F and white symbol).
                tint = Color.Unspecified,
                modifier = Modifier.size(160.dp)
            )

            Spacer(Modifier.height(10.dp))

            TypewriterText(
                line1 = stringResource(R.string.app_name),
                line2 = stringResource(R.string.loading_tagline),
                line1Style = MaterialTheme.typography.displaySmall
                    .copy(fontWeight = FontWeight.Bold),
                line2Style = MaterialTheme.typography.titleMedium
                    .copy(fontStyle = FontStyle.Italic),
                line1Color = MossichTheme.colors.text.primary,
                line2Color = MossichTheme.colors.text.secondary,
                line1CursorHeight = 32.dp,
                line2CursorHeight = 20.dp,
                onFinished = { textFinished = true }
            )
        }

        // z-order 3: loading dots at the bottom, centered and right above
        // the navigation bar (safeDrawing already excludes that area).
        LoadingDots(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }
}

/**
 * Three dots with a looping light sweep, theme-dependent.
 * The same color slot (onBackground) is used in all 3 themes,
 * as originally defined.
 */
@Composable
private fun LoadingDots(modifier: Modifier = Modifier) {
    val phase = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            phase.animateTo(
                targetValue = 3f,
                animationSpec = tween(durationMillis = 900, easing = LinearEasing)
            )
            phase.snapTo(0f)
        }
    }

    val activeIndex = phase.value.toInt().coerceIn(0, 2)
    val baseColor = MossichTheme.colors.text.primary

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (index in 0..2) {
            val color = if (index == activeIndex) {
                baseColor
            } else {
                baseColor.copy(alpha = 0.3f)
            }
            Box(
                Modifier
                    .size(10.dp)
                    .background(color, CircleShape)
            )
        }
    }
}