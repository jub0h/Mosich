package com.mossich.player.feature.onboarding

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mossich.player.R
import com.mossich.player.feature.onboarding.components.CapsuleButton
import com.mossich.player.feature.onboarding.components.FloatingIconsBackground
import kotlinx.coroutines.delay

/**
 * Durations and delays of the staggered entrance animations.
 * Each element appears with a progressive delay to create a sequential
 * reveal effect without a typewriter.
 */
private const val FADE_IN_DURATION_MS = 400
private const val DELAY_LOGO_MS = 0L
private const val DELAY_TITLE_MS = 200L
private const val DELAY_TAGLINE_MS = 400L
private const val DELAY_DESCRIPTION_MS = 600L
private const val DELAY_FEATURES_MS = 800L
private const val DELAY_BUTTON_MS = 1000L

/**
 * Specification of a feature (icon + label) in the bottom row.
 */
private data class FeatureSpec(
    val iconRes: Int,
    val labelRes: Int
)

/**
 * Welcome screen of the splash (first install only).
 *
 * Redesigned layout with vertical centering:
 * - Floating-icon background (5 unique giant icons distributed with
 *   non-collision logic).
 * - App logo (ic_app_logo with its original colors preserved).
 * - Two-tone title ("Open" in text.primary, "Player" in text.secondary).
 * - Bold tagline (e.g. "Your music, your way.").
 * - Two-line description with a bounded width for an elegant wrap.
 * - Row of 4 features with vertical separators (local music, no ads,
 *   open source, customizable).
 * - "Start" button horizontally centered.
 *
 * Static entrance with staggered fade-in (no typewriter):
 * - Logo appears first (delay 0ms)
 * - Title + tagline (delay 200ms / 400ms)
 * - Description (delay 600ms)
 * - Features (delay 800ms)
 * - Start button (delay 1000ms)
 *
 * Z-order (back to front):
 * 1. Solid background
 * 2. Floating icons (behind the content)
 * 3. Centered main content (logo, texts, features, button)
 *
 * The "Start" capsule automatically adapts to the theme through the
 * semantic slots of the colorScheme.
 */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    val backgroundColor = MossichTheme.colors.bg
    val highContrastColor = MossichTheme.colors.text.primary
    val secondaryColor = MossichTheme.colors.text.secondary
    val separatorColor = MossichTheme.colors.border.deco.bg
    val appName = stringResource(R.string.app_name)
    val scrollState = rememberScrollState()

    // Staggered appearance control for each section
    var showLogo by remember { mutableStateOf(false) }
    var showTitle by remember { mutableStateOf(false) }
    var showTagline by remember { mutableStateOf(false) }
    var showDescription by remember { mutableStateOf(false) }
    var showFeatures by remember { mutableStateOf(false) }
    var showButton by remember { mutableStateOf(false) }

    // Staggered animation: each section appears with a progressive delay
    LaunchedEffect(Unit) {
        showLogo = true
        delay(DELAY_TITLE_MS)
        showTitle = true
        delay(DELAY_TAGLINE_MS - DELAY_TITLE_MS)
        showTagline = true
        delay(DELAY_DESCRIPTION_MS - DELAY_TAGLINE_MS)
        showDescription = true
        delay(DELAY_FEATURES_MS - DELAY_DESCRIPTION_MS)
        showFeatures = true
        delay(DELAY_BUTTON_MS - DELAY_FEATURES_MS)
        showButton = true
    }

    // List of features with their icons and localized labels
    val features = remember {
        listOf(
            FeatureSpec(R.drawable.ic_folder_filled, R.string.welcome_feature_local),
            FeatureSpec(R.drawable.ic_block_outline, R.string.welcome_feature_no_ads),
            FeatureSpec(R.drawable.ic_code, R.string.welcome_feature_open_source),
            FeatureSpec(R.drawable.ic_settings_filled, R.string.welcome_feature_customizable)
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // z-order 1: giant floating icons distributed across the screen
        FloatingIconsBackground()

        // z-order 2: centered main content with a safety scroll for short
        // screens (content is never cut off)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // App logo (preserves its original colors with tint = Unspecified)
            AnimatedVisibility(
                visible = showLogo,
                enter = fadeIn(animationSpec = tween(FADE_IN_DURATION_MS))
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_app_logo),
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.size(96.dp)
                )
            }

            Spacer(Modifier.height(24.dp))

            // Two-tone title ("Open" / "Player")
            AnimatedVisibility(
                visible = showTitle,
                enter = fadeIn(animationSpec = tween(FADE_IN_DURATION_MS))
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Open",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = highContrastColor
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Player",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = secondaryColor
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Bold tagline
            AnimatedVisibility(
                visible = showTagline,
                enter = fadeIn(animationSpec = tween(FADE_IN_DURATION_MS))
            ) {
                Text(
                    text = stringResource(R.string.welcome_tagline),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = highContrastColor,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(16.dp))

            // Two-line description with a bounded width
            AnimatedVisibility(
                visible = showDescription,
                enter = fadeIn(animationSpec = tween(FADE_IN_DURATION_MS))
            ) {
                Text(
                    text = stringResource(R.string.welcome_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 320.dp)
                )
            }

            Spacer(Modifier.height(40.dp))

            // Row of 4 features with vertical separators
            AnimatedVisibility(
                visible = showFeatures,
                enter = fadeIn(animationSpec = tween(FADE_IN_DURATION_MS))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    features.forEachIndexed { index, feature ->
                        FeatureItem(
                            iconRes = feature.iconRes,
                            labelRes = feature.labelRes,
                            iconColor = secondaryColor,
                            labelColor = highContrastColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (index < features.lastIndex) {
                            // Vertical separator between features
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(36.dp)
                                    .background(separatorColor)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(48.dp))

            // Centered "Start" button
            AnimatedVisibility(
                visible = showButton,
                enter = fadeIn(animationSpec = tween(FADE_IN_DURATION_MS))
            ) {
                CapsuleButton(
                    text = stringResource(R.string.start_button),
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .widthIn(max = 320.dp)
                )
            }
        }
    }
}

/**
 * Individual feature item: centered 22dp icon + two-line label below.
 * Used inside the row of 4 features.
 */
@Composable
private fun FeatureItem(
    iconRes: Int,
    labelRes: Int,
    iconColor: androidx.compose.ui.graphics.Color,
    labelColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 14.sp
        )
    }
}