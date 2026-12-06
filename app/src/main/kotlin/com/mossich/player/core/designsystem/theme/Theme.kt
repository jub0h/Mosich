package com.mossich.player.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember

// =========================================================================
// Theme CompositionLocals
// =========================================================================
//
// The semantic colors of Mossich are read with `MossichTheme.colors`
// (see MossichColors.kt). Only the locals that are not colors live here.

/**
 * Theme mode (Light, Dark or Night) of the current composition.
 *
 * During the theme-change animation, two compositions with different
 * themes coexist (the current one and the one being revealed), and each
 * sees its own value. The theme button uses it to show the icon that
 * corresponds to the theme of the layer where it is drawn.
 */
val LocalThemeMode = compositionLocalOf { ThemeMode.LIGHT }

/**
 * Active font family according to the current language.
 * IBM Plex Sans for non-Arabic languages; IBM Plex Sans Arabic for Arabic.
 */
val LocalAppFontFamily = compositionLocalOf { IBMPlexSansFamily }

// =========================================================================
// Material3 color scheme
// =========================================================================
//
// Mapping of the semantic tokens to the Material3 slots so that the
// Material components (Slider, Switch, TextField, BottomSheet, etc.)
// use the same palette without additional configuration.
//
// Key decisions:
// - `primary`/`onPrimary` = action.bg / action.on (inverted primary
//   action, without its own accent color).
// - `background` and `surface` = bg; `surfaceVariant` = surface (the
//   cards); the `surfaceContainer*` run through e1..e3 so that dialogs,
//   menus and sheets do not fall into the Material default tinted grays.
// - `tertiary` = success.fg and `error` = error.fg: they work as a
//   text/icon color on any layer. Their `on*` is the theme background.
// - `outline`/`outlineVariant` = decorative borders of surface and e1.
// - `inverseSurface`/`inverseOnSurface` = primary text / inverse text
//   (inverted snackbars).

private fun MossichColors.toMaterialColorScheme(isLight: Boolean): ColorScheme {
    val base = if (isLight) lightColorScheme() else darkColorScheme()
    return base.copy(
        primary = action.bg,
        onPrimary = action.on,
        primaryContainer = e1,
        onPrimaryContainer = text.primary,
        inversePrimary = action.on,
        secondary = text.secondary,
        onSecondary = bg,
        secondaryContainer = e1,
        onSecondaryContainer = text.primary,
        tertiary = success.fg,
        onTertiary = bg,
        tertiaryContainer = success.container,
        onTertiaryContainer = success.onContainer,
        error = error.fg,
        onError = bg,
        errorContainer = error.container,
        onErrorContainer = error.onContainer,
        background = bg,
        onBackground = text.primary,
        surface = bg,
        onSurface = text.primary,
        surfaceVariant = surface,
        onSurfaceVariant = text.secondary,
        surfaceTint = action.bg,
        inverseSurface = text.primary,
        inverseOnSurface = text.inverse,
        outline = border.deco.surface,
        outlineVariant = border.deco.e1,
        scrim = state.scrim,
        surfaceDim = bg,
        surfaceBright = e2,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = e1,
        surfaceContainerHigh = e2,
        surfaceContainerHighest = e3
    )
}

// =========================================================================
// Main Mossich theme
// =========================================================================

/**
 * Main Mossich theme.
 *
 * Applies the palette of the given [themeMode] (Light, Dark or Night).
 * The system dynamic colors are deliberately disabled: Mossich always
 * uses its own colors defined for each theme.
 *
 * Provides:
 * - [LocalMossichColors] (access with `MossichTheme.colors`): the semantic
 *   tokens of the theme.
 * - [LocalThemeMode]: the theme mode of this composition.
 * - The `MaterialTheme` with the color scheme mapped from the tokens
 *   and the typography built with [LocalAppFontFamily], provided by
 *   ThemeSwitcherHost according to the active language (IBM Plex Sans or
 *   IBM Plex Sans Arabic).
 */
@Composable
fun MossichMusicTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val mossicColors = when (themeMode) {
        ThemeMode.LIGHT -> LightMossichColors
        ThemeMode.DARK -> DarkMossichColors
        ThemeMode.NIGHT -> NightMossichColors
    }
    val colorScheme = remember(themeMode) {
        mossicColors.toMaterialColorScheme(isLight = themeMode == ThemeMode.LIGHT)
    }

    // Build typography using the family provided by LocalAppFontFamily
    val typography = buildTypography(LocalAppFontFamily.current)

    CompositionLocalProvider(
        LocalThemeMode provides themeMode,
        LocalMossichColors provides mossicColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}