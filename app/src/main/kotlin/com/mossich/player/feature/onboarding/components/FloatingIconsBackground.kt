package com.mossich.player.feature.onboarding.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mossich.player.R
import kotlin.math.sin
import kotlin.random.Random

/**
 * Icon resources available for the floating background.
 * 5 unique music/sound-related icons; each one appears only once
 * on the screen (no repeats).
 */
private val floatingIconResources = listOf(
    R.drawable.ic_album_filled,        // vinyl record
    R.drawable.ic_music_note2,        // double music note
    R.drawable.ic_earbud2_filled,  // earbuds
    R.drawable.ic_equalizer,   // equalizer bars
    R.drawable.ic_headphones_filled      // headset
)

/**
 * Specification of a single floating icon.
 *
 * [xFraction] and [yFraction] are normalized 0..1 values that
 * represent the relative position inside the parent container.
 * [phaseOffsetX] and [phaseOffsetY] are phase offsets so that each
 * icon has its own rhythm within the shared global animation.
 * [frequencyMultiplierX] and [frequencyMultiplierY] vary the speed
 * to avoid visual synchronization.
 */
private data class FloatingIconSpec(
    val iconRes: Int,
    val xFraction: Float,
    val yFraction: Float,
    val sizeDp: Float,
    val rotationDegrees: Float,
    val alpha: Float,
    val phaseOffsetX: Float,
    val phaseOffsetY: Float,
    val frequencyMultiplierX: Float,
    val frequencyMultiplierY: Float
)

/** Size of the giant icons (80-120dp). */
private const val MIN_ICON_SIZE_DP = 80f
private const val MAX_ICON_SIZE_DP = 120f
private const val MIN_ALPHA = 0.12f
private const val MAX_ALPHA = 0.28f
private const val MIN_ANIM_DURATION_MS = 4000
private const val MAX_ANIM_DURATION_MS = 7000
private const val FLOAT_AMPLITUDE_DP = 8f
private const val MIN_GAP_DP = 40f

/**
 * Predefined positions for the 5 giant icons.
 * Strategically distributed across the screen to avoid the center
 * (where the main content goes) and cover the corners and sides.
 */
private val predefinedPositions = listOf(
    0.15f to 0.18f,  // top-left
    0.85f to 0.25f,  // top-right
    0.20f to 0.75f,  // bottom-left
    0.80f to 0.82f,  // bottom-right
    0.50f to 0.50f   // center (behind the content)
)

/**
 * Fixed seed for the random generator.
 * Guarantees that rotations, sizes and phases are consistent
 * every time the welcome screen is entered.
 */
private const val RANDOM_SEED = 42L

/**
 * Floating-icon background for the welcome screen.
 *
 * Behavior:
 * - Places exactly 5 giant icons (80-120dp) distributed across the
 *   screen at predefined positions (corners and center).
 * - Each icon appears only once (no repeats).
 * - Subtle infinite floating animation (±8dp sway).
 * - All icons use the custom floatingIcon color of the active theme
 *   (MossichTheme.colors.icon.deco), automatically adapting to the
 *   3 themes.
 * - Positions are fixed, but rotation, size and animation phase are
 *   random within defined ranges.
 *
 * **Optimization: a single shared `infiniteTransition`**.
 * One `rememberInfiniteTransition` generates a global phase, and each
 * icon derives its offset by applying its own phase and frequency.
 * There is only 1 animation on Compose's clock instead of 10
 * independent animations.
 */
@Composable
fun FloatingIconsBackground(modifier: Modifier = Modifier) {
    val floatingIconColor = MossichTheme.colors.icon.deco.bg
    val density = LocalDensity.current

    val specs = remember {
        generateFixedIcons(random = Random(RANDOM_SEED))
    }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    // SINGLE infinite animation for the whole background
    val infiniteTransition = rememberInfiniteTransition(label = "floatingGlobal")
    val globalPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = MAX_ANIM_DURATION_MS,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "globalPhase"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
    ) {
        if (containerSize != IntSize.Zero) {
            specs.forEach { spec ->
                StaticFloatingIcon(
                    spec = spec,
                    globalPhase = globalPhase,
                    floatingIconColor = floatingIconColor,
                    containerWidthPx = containerSize.width,
                    containerHeightPx = containerSize.height,
                    density = density.density
                )
            }
        }
    }
}

/**
 * Individual floating icon with an offset derived from the shared
 * global phase. Each icon applies its own phase and frequency to get
 * an independent movement.
 */
@Composable
private fun StaticFloatingIcon(
    spec: FloatingIconSpec,
    globalPhase: Float,
    floatingIconColor: androidx.compose.ui.graphics.Color,
    containerWidthPx: Int,
    containerHeightPx: Int,
    density: Float
) {
    val phaseX = (globalPhase * spec.frequencyMultiplierX + spec.phaseOffsetX) * 2f * Math.PI.toFloat()
    val phaseY = (globalPhase * spec.frequencyMultiplierY + spec.phaseOffsetY) * 2f * Math.PI.toFloat()

    val offsetX = sin(phaseX) * FLOAT_AMPLITUDE_DP
    val offsetY = sin(phaseY) * FLOAT_AMPLITUDE_DP

    val baseXDp = (spec.xFraction * containerWidthPx / density)
    val baseYDp = (spec.yFraction * containerHeightPx / density)

    Icon(
        painter = painterResource(spec.iconRes),
        contentDescription = null,
        tint = floatingIconColor.copy(alpha = spec.alpha),
        modifier = Modifier
            .offset(x = baseXDp.dp, y = baseYDp.dp)
            .graphicsLayer {
                translationX = offsetX * density
                translationY = offsetY * density
                rotationZ = spec.rotationDegrees
            }
            .size(spec.sizeDp.dp)
    )
}

/**
 * Generates the 5 floating icons with predefined positions but
 * random rotations, sizes and phases.
 */
private fun generateFixedIcons(random: Random): List<FloatingIconSpec> {
    val specs = mutableListOf<FloatingIconSpec>()

    floatingIconResources.forEachIndexed { index, iconRes ->
        val (xFraction, yFraction) = predefinedPositions[index]

        val sizeDp = random.nextFloat() * (MAX_ICON_SIZE_DP - MIN_ICON_SIZE_DP) + MIN_ICON_SIZE_DP
        val freqX = 0.6f + random.nextFloat() * 0.8f
        val freqY = 0.6f + random.nextFloat() * 0.8f
        val phaseX = random.nextFloat()
        val phaseY = random.nextFloat()

        specs.add(
            FloatingIconSpec(
                iconRes = iconRes,
                xFraction = xFraction,
                yFraction = yFraction,
                sizeDp = sizeDp,
                rotationDegrees = random.nextFloat() * 360f,
                alpha = random.nextFloat() * (MAX_ALPHA - MIN_ALPHA) + MIN_ALPHA,
                phaseOffsetX = phaseX,
                phaseOffsetY = phaseY,
                frequencyMultiplierX = freqX,
                frequencyMultiplierY = freqY
            )
        )
    }

    return specs
}