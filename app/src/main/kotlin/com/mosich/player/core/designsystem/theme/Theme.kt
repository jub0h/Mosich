package com.mosich.player.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember

// =========================================================================
// Theme CompositionLocals
// =========================================================================
//
// The semantic colors of Mosich are read with `MosichTheme.colors`
// (see MosichColors.kt). Only the locals that are not colors live here.

/**
 * Theme mode of the current composition.
 *
 * Mosich has a single theme, so this always resolves to [ThemeMode.NIGHT].
 * The local and the enum are still in place while the mode plumbing is
 * dismantled; both go away with it.
 */
val LocalThemeMode = compositionLocalOf { ThemeMode.NIGHT }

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

private fun MosichColors.toMaterialColorScheme(): ColorScheme =
    darkColorScheme().copy(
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

// =========================================================================
// Main Mosich theme
// =========================================================================

/**
 * Main Mosich theme.
 *
 * Mosich has a single palette, so this always applies it on a dark
 * Material scheme. Dynamic colors are deliberately disabled: Mosich always
 * uses its own colors.
 *
 * Provides:
 * - [LocalMosichColors] (access with `MosichTheme.colors`): the semantic
 *   tokens of the palette.
 * - [LocalThemeMode]: kept while the mode plumbing is dismantled.
 * - The `MaterialTheme` with the color scheme mapped from the tokens
 *   and the typography built with [LocalAppFontFamily], provided by
 *   ThemeSwitcherHost according to the active language (IBM Plex Sans or
 *   IBM Plex Sans Arabic).
 *
 * @param themeMode Ignored. The parameter keeps existing call sites
 *   compiling until the mode plumbing is removed.
 * @param content Compose tree to theme.
 */
@Composable
fun MosichMusicTheme(
    @Suppress("UNUSED_PARAMETER") themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val colors = NightMosichColors
    val colorScheme = remember { colors.toMaterialColorScheme() }

    // Build typography using the family provided by LocalAppFontFamily
    val typography = buildTypography(LocalAppFontFamily.current)

    CompositionLocalProvider(
        LocalThemeMode provides ThemeMode.NIGHT,
        LocalMosichColors provides colors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}