package com.mosich.player.core.designsystem.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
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
 * - **System bars**: the status and navigation bar icons follow the active
 *   theme (dark icons in Light, light icons in Dark and Night) on transparent
 *   bars, so they stay readable in every palette. They never follow the
 *   device's own light/dark setting.
 *
 * @param currentLanguage language code saved by the user.
 * @param currentTheme theme resolved by the activity: the stored selection, or
 *   the system light/dark setting when nothing is stored yet.
 * @param content Compose tree of the activity.
 */
@Composable
fun MosichAppHost(
    currentLanguage: String,
    currentTheme: ThemeMode,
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
        MosichMusicTheme(themeMode = currentTheme) {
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