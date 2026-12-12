package com.mosich.player.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

// =========================================================================
// Semantic color token contract (MosichColors)
// =========================================================================
//
// This file defines WHAT each token means. The hex values for each theme
// (Light, Dark, Night) live in Color.kt.
//
// Design:
// - Pure grayscale scale: no primary color and no pink/violet tones.
//   The only exception is the error/warning/success states.
// - Layer hierarchy, from back to front:
//   bg -> surface -> e1 -> e2 -> e3 -> e4
//   Each new layer rests on the previous one (a card on the background
//   is `surface`; a chip inside that card is `e1`; and so on).
// - Borders and icons are defined PER LAYER: choose the token for the
//   layer where the element is drawn (e.g., an icon inside a `surface`
//   card uses `icon.inactive.surface`).
// - Text is ONE single set valid on any layer: its contrast was verified
//   against the most unfavorable layer of each theme.
//
// Access from any composable:
//
//     val colors = MosichTheme.colors
//     Text(color = colors.text.primary)
//     Icon(tint = colors.icon.active.surface)
//     Modifier.border(1.dp, colors.border.deco.e1)
//
// Values with transparency (overlays, scrim, shadow) already include the
// alpha channel; they can be used directly as `background(color)`.

// -------------------------------------------------------------------------
// Reusable groups
// -------------------------------------------------------------------------

/**
 * One value for each of the 6 layers in the surface hierarchy.
 * Used for tokens that exist on ALL layers, including the background.
 */
@Immutable
class LayerColors(
    /** Value for elements drawn directly on the background ([MosichColors.bg]). */
    val bg: Color,
    /** Value for elements drawn on [MosichColors.surface]. */
    val surface: Color,
    /** Value for elements drawn on [MosichColors.e1]. */
    val e1: Color,
    /** Value for elements drawn on [MosichColors.e2]. */
    val e2: Color,
    /** Value for elements drawn on [MosichColors.e3]. */
    val e3: Color,
    /** Value for elements drawn on [MosichColors.e4]. */
    val e4: Color
)

/**
 * One value for each raised layer (without the background). Used for tokens
 * that only make sense on surfaces: disabled borders and active borders.
 */
@Immutable
class RaisedColors(
    /** Value for elements drawn on [MosichColors.surface]. */
    val surface: Color,
    /** Value for elements drawn on [MosichColors.e1]. */
    val e1: Color,
    /** Value for elements drawn on [MosichColors.e2]. */
    val e2: Color,
    /** Value for elements drawn on [MosichColors.e3]. */
    val e3: Color,
    /** Value for elements drawn on [MosichColors.e4]. */
    val e4: Color
)

// -------------------------------------------------------------------------
// Borders
// -------------------------------------------------------------------------

/**
 * Borders per layer and per state.
 *
 * Choose based on the element's state: decorative (rest), disabled,
 * or active/selected. Choose the layer based on where the border is drawn.
 */
@Immutable
class BorderColors(
    /**
     * Decorative border at rest: separates one layer from the next without
     * drawing attention (subtle contrast, ~1.2:1 to 1.5:1).
     * `deco.bg` is the list/screen divider on the background.
     */
    val deco: LayerColors,
    /**
     * Border of a disabled element: closer to the layer color than [deco],
     * so it is perceived as turned off. Combine with a dashed stroke or
     * lower opacity if more emphasis is needed.
     */
    val disabled: RaisedColors,
    /**
     * Border of an active or selected element (checked option, current
     * track, focused field). High contrast with the layer (> 8:1).
     */
    val active: RaisedColors
)

// -------------------------------------------------------------------------
// Icons
// -------------------------------------------------------------------------

/**
 * Icons per layer and per state.
 */
@Immutable
class IconColors(
    /**
     * Decorative or non-interactive icon (floating icons, cover
     * placeholders, adornments). Moderate contrast: does not compete
     * with the content.
     */
    val deco: LayerColors,
    /**
     * Interactive icon in inactive state (unselected tab, secondary
     * button, chevron). Minimum 3:1 contrast with its layer.
     */
    val inactive: LayerColors,
    /**
     * Icon in active or highest priority state (selected tab, primary
     * actions). Maximum contrast with its layer.
     */
    val active: LayerColors
)

// -------------------------------------------------------------------------
// Text
// -------------------------------------------------------------------------

/**
 * Text. One single set works on any layer (bg, surface, e1..e4).
 */
@Immutable
class TextColors(
    /** Primary text: screen titles, item titles, important body. */
    val primary: Color,
    /** Secondary text: subtitles, counts, descriptions. */
    val secondary: Color,
    /** Tertiary text: metadata (duration, date), low-priority hints. */
    val tertiary: Color,
    /** Example text inside empty fields (search placeholder). */
    val placeholder: Color,
    /** Text of a disabled element. Exempt from minimum contrast. */
    val disabled: Color,
    /** Link text. Maximum contrast; always mark with underline. */
    val link: Color,
    /**
     * Text on a surface of the opposite color than the theme (e.g., on
     * an inverted snackbar). For text on the primary button, use
     * [ActionColors.on].
     */
    val inverse: Color
)

// -------------------------------------------------------------------------
// Primary action
// -------------------------------------------------------------------------

/**
 * Primary action. No primary color; hierarchy is achieved with inverted
 * contrast: light on dark in Dark/Night and dark on light in Light.
 */
@Immutable
class ActionColors(
    /** Fill of the primary action button or element. */
    val bg: Color,
    /** Text or icon on [bg]. */
    val on: Color,
    /** Fill of the primary action while pressed. */
    val pressed: Color,
    /** Fill of the disabled primary action. */
    val disabledBg: Color,
    /** Text or icon on [disabledBg]. */
    val disabledOn: Color,
    /** Fill of the secondary action (tonal button, action chip). */
    val secondaryBg: Color,
    /** Text or icon on [secondaryBg]. */
    val secondaryOn: Color
)

// -------------------------------------------------------------------------
// Interaction states and utilities
// -------------------------------------------------------------------------

/**
 * Interaction overlays and cross-cutting utilities. All include the alpha
 * channel: they are drawn OVER the content, never replace it.
 */
@Immutable
class StateColors(
    /** Overlay layer when hovering with the pointer. */
    val hover: Color,
    /** Overlay layer while the element is pressed. */
    val pressed: Color,
    /** Overlay layer while the element has focus. */
    val focus: Color,
    /** Soft fill of a selected item (complements `border.active`). */
    val selectedFill: Color,
    /** Focus ring for keyboard or D-pad navigation. Opaque. */
    val focusRing: Color,
    /** Dimming behind modals and bottom sheets. */
    val scrim: Color,
    /** Color of the shadow cast by elevated elements. */
    val shadow: Color,
    /** Base color of loading skeletons. */
    val skeletonBase: Color,
    /** Highlight color that sweeps across the skeleton (shimmer). */
    val skeletonHighlight: Color
)

// -------------------------------------------------------------------------
// Controls
// -------------------------------------------------------------------------

/**
 * Sliders, progress bars, and switches.
 */
@Immutable
class ControlColors(
    /** Inactive track: untraversed part of the slider or background of the progress bar. */
    val track: Color,
    /** Active part: playback progress, traversed slider segment, switch turned on. */
    val fill: Color,
    /** Thumb of an enabled control. */
    val thumbOn: Color,
    /** Thumb of a disabled control. */
    val thumbOff: Color
)

// -------------------------------------------------------------------------
// Colored states (error, warning, success)
// -------------------------------------------------------------------------

/**
 * Family of a semantic state. The only part of the system that uses
 * color; the rest is grayscale.
 */
@Immutable
class StatusColors(
    /**
     * Color for text, icon, or border of the state drawn on ANY
     * layer (bg..e4). Contrast >= 4.5:1 with all layers of the theme.
     */
    val fg: Color,
    /** Soft background for banners, chips, and snackbars of the state. */
    val container: Color,
    /** Text or icon on [container]. */
    val onContainer: Color,
    /** Border of a component with [container] background. */
    val border: Color,
    /** Strong fill for buttons and badges of the state (e.g., destructive button). */
    val solid: Color,
    /** Text or icon on [solid]. */
    val onSolid: Color
)

// -------------------------------------------------------------------------
// Full theme palette
// -------------------------------------------------------------------------

/**
 * All semantic tokens of a theme. Obtain with [MosichTheme.colors] and
 * define one instance per theme in Color.kt.
 */
@Immutable
class MosichColors(
    /** Layer 0: screen background. Everything rests on it. */
    val bg: Color,
    /** Layer 1: cards, highlighted rows, main panels. */
    val surface: Color,
    /** Layer 2: elements nested in [surface] (chips, icon circles, covers). */
    val e1: Color,
    /** Layer 3: elements nested in [e1] (sub-panels, menus). */
    val e2: Color,
    /** Layer 4: elements nested in [e2] (dialogs, floating sheets). */
    val e3: Color,
    /** Layer 5: maximum elevation, elements nested in [e3] (popovers). */
    val e4: Color,
    /** Borders per layer and state. */
    val border: BorderColors,
    /** Icons per layer and state. */
    val icon: IconColors,
    /** Text (one set for all layers). */
    val text: TextColors,
    /** Primary and secondary action. */
    val action: ActionColors,
    /** Interaction overlays and utilities. */
    val state: StateColors,
    /** Sliders, progress, and switches. */
    val control: ControlColors,
    /** Error state (red). */
    val error: StatusColors,
    /** Warning state (yellow, with brown in Light for contrast). */
    val warning: StatusColors,
    /** Success state (green). */
    val success: StatusColors
)

// -------------------------------------------------------------------------
// Access from Compose
// -------------------------------------------------------------------------

/**
 * Active palette. Provided in [MosichMusicTheme]; the default is Night only
 * for previews outside a themed host, so they keep the AMOLED look.
 */
val LocalMosichColors = compositionLocalOf { NightMosichColors }

/**
 * Access point to the active theme tokens:
 * `MosichTheme.colors.text.primary`, `MosichTheme.colors.surface`, etc.
 */
object MosichTheme {
    val colors: MosichColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMosichColors.current
}