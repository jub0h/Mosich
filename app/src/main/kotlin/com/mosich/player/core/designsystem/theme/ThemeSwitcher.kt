package com.mosich.player.core.designsystem.theme

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.mosich.player.R
import com.mosich.player.core.locale.LocaleManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.sqrt

/** Duration (ms) of the theme change animation: circle + icon. */
private const val ThemeSwitchDurationMillis = 500

/**
 * Allows any component to request a theme change indicating the origin
 * point (window coordinates) from which the circular animation will expand.
 */
val LocalThemeSwitch = compositionLocalOf<(Offset) -> Unit> { {} }

/**
 * Theme change state exposed to child components.
 * - [isAnimating]: true while the change animation is in progress
 *   (taps on the theme button are ignored during this time).
 * - [displayedTheme]: the theme being visually displayed (may be the
 *   target theme during the animation, before being confirmed).
 * - [progress]: LINEAR time progress of the animation, from 0 to 1.
 *   It is a [State] so that components can read it in the draw phase
 *   (inside `graphicsLayer`) without recomposing on every frame. When
 *   there is no animation it is 0.
 */
data class ThemeSwitchState(
    val isAnimating: Boolean,
    val displayedTheme: ThemeMode,
    val progress: State<Float>
)

private val IdleProgress: State<Float> = mutableFloatStateOf(0f)

val LocalThemeSwitchState = compositionLocalOf {
    ThemeSwitchState(
        isAnimating = false,
        displayedTheme = ThemeMode.NIGHT,
        progress = IdleProgress
    )
}

/** Circular shape used to reveal the new theme. */
private class CircleRevealShape(
    private val center: Offset,
    private val radius: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path().apply {
            addOval(
                Rect(
                    left = center.x - radius,
                    top = center.y - radius,
                    right = center.x + radius,
                    bottom = center.y + radius
                )
            )
        }
        return Outline.Generic(path)
    }
}

/** Maximum distance from a point to the container corners. */
private fun maxDistance(point: Offset, size: Size): Float {
    if (size == Size.Zero) return 3000f
    val dx = max(point.x, size.width - point.x)
    val dy = max(point.y, size.height - point.y)
    return sqrt(dx * dx + dy * dy)
}

/**
 * Application host: language direction, typography, system bars and the
 * theme layer.
 *
 * Mosich has a single palette, so the circular reveal below no longer
 * changes anything on screen. The whole switching mechanism is kept only
 * until the mode plumbing is dismantled, and goes away with it.
 *
 * RTL:
 * - [currentLanguage] is used to determine if the current language
 *   requires right-to-left writing.
 * - LocalLayoutDirection = Rtl is applied to all content when
 *   appropriate (via LocaleManager.isRtl), forcing the visual layout
 *   inversion in Compose. Compatible with API 27–37 without depending
 *   on applyOverrideConfiguration().
 *
 * Typography by language:
 * - [currentLanguage] is used to determine the font family: IBM Plex
 *   Sans Arabic if the language is "ar", IBM Plex Sans by default.
 * - LocalAppFontFamily is provided so that all typography components
 *   automatically use the correct family.
 *
 * System bars:
 * - The palette is always dark, so the status and navigation bar icons
 *   are always light, on transparent bars, in every activity that uses
 *   this host. They never follow the device's own light/dark setting.
 *
 * @param currentTheme active theme mode; no longer affects the palette.
 * @param currentLanguage language code saved by the user.
 * @param systemIsDark indicates if the system is in dark mode.
 * @param onThemeCommitted callback invoked when the change animation
 *   covers the entire screen.
 * @param content Compose tree of the application.
 */
@Composable
fun ThemeSwitcherHost(
    currentTheme: ThemeMode,
    currentLanguage: String,
    systemIsDark: Boolean,
    onThemeCommitted: (ThemeMode) -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity

    var containerSize by remember { mutableStateOf(Size.Zero) }
    var pendingTarget by remember { mutableStateOf<ThemeMode?>(null) }
    var center by remember { mutableStateOf(Offset.Zero) }
    var isAnimating by remember { mutableStateOf(false) }
    var revealTargetRadius by remember { mutableFloatStateOf(0f) }
    val progress = remember { Animatable(0f) }
    var animationJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    // The theme being visually displayed (may be the target during
    // the animation, before being confirmed).
    val displayedTheme = pendingTarget ?: currentTheme

    // Lambda to change the theme: ignores taps if there is already an
    // animation in progress, avoiding the use of return@Unit which
    // causes compilation problems in some Kotlin/AGP versions.
    val switchTheme: (Offset) -> Unit = { tap ->
        if (!isAnimating) {
            animationJob?.cancel()
            val target = ThemeMode.next(currentTheme, systemIsDark)
            pendingTarget = target
            center = tap
            isAnimating = true
            revealTargetRadius = maxDistance(tap, containerSize)
            animationJob = scope.launch {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = ThemeSwitchDurationMillis,
                        easing = LinearEasing
                    )
                )
                // Only confirmed if the animation covered the entire screen.
                pendingTarget?.let(onThemeCommitted)
                pendingTarget = null
                isAnimating = false
                progress.snapTo(0f)
            }
        }
    }

    // Layout direction according to the current language: RTL for
    // Arabic and other right-to-left languages, LTR for the rest.
    val layoutDirection = if (LocaleManager.isRtl(currentLanguage)) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    // Font family according to the current language: IBM Plex Sans
    // Arabic if the language is "ar", IBM Plex Sans by default.
    val fontFamily = if (currentLanguage == LocaleManager.LANGUAGE_AR) {
        IBMPlexSansArabicFamily
    } else {
        IBMPlexSansFamily
    }

    // The palette is always dark: light icons on transparent bars, once,
    // regardless of the mode any activity passes in.
    LaunchedEffect(Unit) {
        activity?.let { act ->
            val insetsController = WindowCompat.getInsetsController(act.window, act.window.decorView)
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false
        }
    }

    val switchState = ThemeSwitchState(
        isAnimating = isAnimating,
        displayedTheme = displayedTheme,
        progress = progress.asState()
    )

    CompositionLocalProvider(
        LocalThemeSwitch provides switchTheme,
        LocalLayoutDirection provides layoutDirection,
        LocalThemeSwitchState provides switchState,
        LocalAppFontFamily provides fontFamily
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    containerSize = Size(size.width.toFloat(), size.height.toFloat())
                }
        ) {
            MosichMusicTheme(themeMode = currentTheme) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MosichTheme.colors.bg)
                ) {
                    content()
                }
            }

            val target = pendingTarget
            if (target != null) {
                // Circle radius: linear progress with FastOutSlowIn easing.
                val currentRadius =
                    FastOutSlowInEasing.transform(progress.value) * revealTargetRadius
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleRevealShape(center, currentRadius))
                ) {
                    MosichMusicTheme(themeMode = target) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(MosichTheme.colors.bg)
                        ) {
                            content()
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// Icon motion curves (Material 3 motion)
// =========================================================================

/** Icon spin: starts smooth, accelerates and settles with long deceleration. */
private val IconSpinEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** New icon enter (opacity and scale): fast at start, brakes on arrival. */
private val IconEnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Previous icon exit (opacity and scale): starts slow and accelerates. */
private val IconExitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/** Time fraction when the previous icon finishes fading out. */
private const val IconExitEnd = 0.3f

/** Time fraction when the new icon starts appearing. */
private const val IconEnterStart = 0.12f

/** Time fraction the new icon takes to appear completely. */
private const val IconEnterSpan = 0.5f

/** Minimum scale the icon reaches while exiting or before finishing to enter. */
private const val IconMinScale = 0.5f

/**
 * Circular button that changes the theme with the circular animation.
 * The circle originates at the center of the button itself.
 *
 * With a single palette the animation no longer changes anything visible;
 * this button goes away with the mode plumbing.
 *
 * Icon animation (synchronized with the circle via
 * [ThemeSwitchState.progress]):
 * - During the change, TWO copies of the button coexist: the one from
 *   the previous theme layer (which the circle is covering) and the
 *   one from the new theme layer (which the circle is revealing). Each
 *   copy draws the icon of ITS own theme ([LocalThemeMode]).
 * - Both copies share the same 360° spin with the Material 3
 *   "emphasized" curve.
 * - The previous icon shrinks and fades when the spin starts.
 * - The new icon grows and appears while spinning, until it reaches
 *   its normal size just when the circle finishes.
 * - When finished, the spin reaches 360° (equivalent to 0°), so there
 *   is no visual jump when the animation is confirmed.
 * - Taps are ignored while the animation is in progress.
 *
 * The icon color is `icon.active.bg`, because the button is drawn
 * directly on the screen background.
 *
 * - [enabled]: controls if the button responds to clicks. Useful when
 *   the button is fading with scroll and should not be interactive
 *   until fully visible. Default true.
 */
@Composable
fun ThemeToggleButton(
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val switchTheme = LocalThemeSwitch.current
    val switchState = LocalThemeSwitchState.current
    // Theme of the layer where this copy of the button is being drawn.
    val layerTheme = LocalThemeMode.current
    var buttonCenter by remember { mutableStateOf(Offset.Zero) }

    // During the change, the copy whose theme is the target is the
    // incoming one (the one the circle reveals); the other is the outgoing.
    val isIncoming = switchState.isAnimating && layerTheme == switchState.displayedTheme
    val isOutgoing = switchState.isAnimating && !isIncoming

    val iconRes = when (layerTheme) {
        ThemeMode.LIGHT -> R.drawable.ic_light_mode_filled
        ThemeMode.DARK -> R.drawable.ic_dark_mode_filled
        ThemeMode.NIGHT -> R.drawable.ic_mode_night_filled
    }

    IconButton(
        onClick = { switchTheme(buttonCenter) },
        enabled = enabled && !switchState.isAnimating,
        modifier = modifier.onGloballyPositioned { coordinates ->
            buttonCenter = coordinates.localToWindow(
                Offset(
                    coordinates.size.width / 2f,
                    coordinates.size.height / 2f
                )
            )
        }
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = stringResource(R.string.cd_change_theme),
            tint = MosichTheme.colors.icon.active.bg,
            modifier = Modifier.graphicsLayer {
                // Progress read in the draw phase: does not recompose.
                val t = switchState.progress.value
                if (isIncoming || isOutgoing) {
                    rotationZ = 360f * IconSpinEasing.transform(t)
                }
                if (isIncoming) {
                    val enter = IconEnterEasing.transform(
                        ((t - IconEnterStart) / IconEnterSpan).coerceIn(0f, 1f)
                    )
                    alpha = enter
                    scaleX = IconMinScale + (1f - IconMinScale) * enter
                    scaleY = scaleX
                } else if (isOutgoing) {
                    val exit = IconExitEasing.transform((t / IconExitEnd).coerceIn(0f, 1f))
                    alpha = 1f - exit
                    scaleX = 1f - (1f - IconMinScale) * exit
                    scaleY = scaleX
                }
            }
        )
    }
}