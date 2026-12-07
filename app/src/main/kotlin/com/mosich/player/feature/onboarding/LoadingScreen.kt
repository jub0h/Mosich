package com.mosich.player.feature.onboarding

import com.mosich.player.core.designsystem.theme.MosichTheme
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.feature.onboarding.components.TypewriterText
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Loading screen of the onboarding (subsequent launches).
 *
 * Design:
 * - Mosich isotype (ic_mosich_isotype), 160dp, horizontally centered and
 *   placed right above the text. It is monochrome and tinted with the
 *   icon.active.bg token, so it reads at full contrast on the background
 *   layer in light, dark and night.
 * - Below the isotype (10dp apart), typewriter-effect text: line 1 is the
 *   app name (bold displaySmall) and line 2 is the localized tagline
 *   (italic titleMedium).
 * - The group (isotype + text) is centered on the screen via
 *   Alignment.Center, leaving the mark above the center and the text
 *   below it, with the isotype immediately on top of the text.
 * - Three loading dots horizontally centered right above the navigation
 *   bar (without drawing over it).
 *
 * Background: this screen is TRANSPARENT. The animated typography backdrop is
 * drawn once by OnboardingActivity behind every phase, so it keeps running
 * while the library is scanned.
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
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Isotype + typed text, centered as a group
        // (isotype right above the text, 10dp apart)
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mosich_isotype),
                contentDescription = null,
                tint = MosichTheme.colors.icon.active.bg,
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
                line1Color = MosichTheme.colors.text.primary,
                line2Color = MosichTheme.colors.text.secondary,
                line1CursorHeight = 32.dp,
                line2CursorHeight = 20.dp,
                onFinished = { textFinished = true }
            )
        }

        // Loading dots at the bottom, centered and right above the
        // navigation bar (safeDrawing already excludes that area).
        LoadingDots(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }
}

/**
 * Three dots with a looping light sweep, theme-dependent.
 * The primary text token is used in all 3 themes.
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
    val baseColor = MosichTheme.colors.text.primary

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