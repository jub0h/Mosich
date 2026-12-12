package com.mosich.player.core.designsystem.theme

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.mosich.player.core.locale.LocaleManager

/**
 * Application host: everything every activity needs around its content.
 *
 * Wrap the root composable of an activity with this and nothing else; it
 * provides, in one place:
 *
 * - **Layout direction**: RTL for Arabic and other right-to-left languages,
 *   LTR for the rest, through [LocalLayoutDirection]. Forcing it in Compose
 *   works on API 27-37 without depending on `applyOverrideConfiguration()`.
 * - **Typography**: IBM Plex Sans Arabic when the language is Arabic, IBM
 *   Plex Sans otherwise, through [LocalAppFontFamily], so every text style
 *   picks the right family automatically.
 * - **Theme**: the palette of [currentTheme] and the Material scheme mapped
 *   from it, over a background-filled box so no frame can show through
 *   unpainted.
 * - **Theme reveal**: delegates to [ThemeSwitcherHost], which exposes
 *   [LocalThemeSwitch] and [LocalThemeSwitchState] and animates the change as a
 *   circle expanding from the trigger. Both reveal layers share the layout
 *   direction and typography provided here, so those are never duplicated.
 * - **System bars**: the status and navigation bar icons follow the active
 *   theme (dark icons in Light, light icons in Dark and Night) on transparent
 *   bars. They are updated when the change is confirmed, not while the circle
 *   is still expanding.
 *
 * The root box of the host sits at the window origin because the activities
 * call `configureEdgeToEdge()`. Apply window insets INSIDE [content], never
 * around this host: the reveal origin is measured in window coordinates.
 *
 * @param currentLanguage language code saved by the user.
 * @param currentTheme theme resolved by the activity: the stored selection, or
 *   the system light/dark setting when nothing is stored yet.
 * @param systemIsDark whether the system was in dark mode at startup; anchors
 *   the theme cycle.
 * @param onThemeCommitted called when a reveal finished covering the screen.
 *   Update the theme state synchronously and persist it afterwards.
 * @param content Compose tree of the activity.
 */
@Composable
fun MosichAppHost(
    currentLanguage: String,
    currentTheme: ThemeMode,
    systemIsDark: Boolean,
    onThemeCommitted: (ThemeMode) -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity

    val layoutDirection = if (LocaleManager.isRtl(currentLanguage)) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    val fontFamily = if (currentLanguage == LocaleManager.LANGUAGE_AR) {
        IBMPlexSansArabicFamily
    } else {
        IBMPlexSansFamily
    }

    // Dark icons only in Light: the other two palettes have dark backgrounds.
    LaunchedEffect(currentTheme) {
        activity?.let { act ->
            val insetsController =
                WindowCompat.getInsetsController(act.window, act.window.decorView)
            val isLightTheme = currentTheme == ThemeMode.LIGHT
            insetsController.isAppearanceLightStatusBars = isLightTheme
            insetsController.isAppearanceLightNavigationBars = isLightTheme
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalAppFontFamily provides fontFamily
    ) {
        ThemeSwitcherHost(
            currentTheme = currentTheme,
            systemIsDark = systemIsDark,
            onThemeCommitted = onThemeCommitted
        ) {
            content()
        }
    }
}