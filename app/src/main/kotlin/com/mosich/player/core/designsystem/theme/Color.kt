package com.mosich.player.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// Mosich palette (hex values of the semantic tokens)
// =========================================================================
//
// This file contains ONLY the values. The meaning of each token (and when
// to use it) is documented in MosichColors.kt.
//
// Mosich has a single theme, in grayscale:
//
// - Pure black background (#000000), intended for AMOLED screens: it turns
//   pixels off and saves battery.
// - Each raised layer is a bit lighter than the previous one
//   (surface #121212 -> e4 #353535), with small jumps so the background
//   stays black.
// - No primary color and no pink/violet tones. The only color in the
//   system is the error/warning/success states.
//
// Contrast (WCAG, verified against the worst case of the palette):
// - Primary, secondary and tertiary text: minimum 4.5:1 on any layer.
// - Inactive icons: minimum 3:1.
// - State text (error, warning, success) on any layer: minimum 4.5:1.
// - Active icons and borders: more than 8:1.
//
// Values with transparency: written as opaque color + `copy(alpha)`
// (for example, white at 12%). They are drawn over the content.

/** The Mosich palette. */
val NightMosichColors = MosichColors(
    bg = Color(0xFF000000),
    surface = Color(0xFF121212),
    e1 = Color(0xFF1A1A1A),
    e2 = Color(0xFF222222),
    e3 = Color(0xFF2B2B2B),
    e4 = Color(0xFF353535),
    border = BorderColors(
        deco = LayerColors(
            bg = Color(0xFF1C1C1C),
            surface = Color(0xFF262626),
            e1 = Color(0xFF2E2E2E),
            e2 = Color(0xFF363636),
            e3 = Color(0xFF3F3F3F),
            e4 = Color(0xFF494949)
        ),
        disabled = RaisedColors(
            surface = Color(0xFF1D1D1D),
            e1 = Color(0xFF252525),
            e2 = Color(0xFF2D2D2D),
            e3 = Color(0xFF363636),
            e4 = Color(0xFF404040)
        ),
        active = RaisedColors(
            surface = Color(0xFFF2F2F2),
            e1 = Color(0xFFF2F2F2),
            e2 = Color(0xFFF2F2F2),
            e3 = Color(0xFFF2F2F2),
            e4 = Color(0xFFF2F2F2)
        )
    ),
    icon = IconColors(
        deco = LayerColors(
            bg = Color(0xFF5C5C5C),
            surface = Color(0xFF636363),
            e1 = Color(0xFF6A6A6A),
            e2 = Color(0xFF717171),
            e3 = Color(0xFF787878),
            e4 = Color(0xFF808080)
        ),
        inactive = LayerColors(
            bg = Color(0xFF858585),
            surface = Color(0xFF8C8C8C),
            e1 = Color(0xFF929292),
            e2 = Color(0xFF989898),
            e3 = Color(0xFF9E9E9E),
            e4 = Color(0xFFA5A5A5)
        ),
        active = LayerColors(
            bg = Color(0xFFFAFAFA),
            surface = Color(0xFFFAFAFA),
            e1 = Color(0xFFFAFAFA),
            e2 = Color(0xFFFAFAFA),
            e3 = Color(0xFFFAFAFA),
            e4 = Color(0xFFFAFAFA)
        )
    ),
    text = TextColors(
        primary = Color(0xFFF5F5F5),
        secondary = Color(0xFFD0D0D0),
        tertiary = Color(0xFFB0B0B0),
        placeholder = Color(0xFF9A9A9A),
        disabled = Color(0xFF6B6B6B),
        link = Color(0xFFFFFFFF),
        inverse = Color(0xFF141414)
    ),
    action = ActionColors(
        bg = Color(0xFFF2F2F2),
        on = Color(0xFF141414),
        pressed = Color(0xFFD6D6D6),
        disabledBg = Color(0xFFFFFFFF).copy(alpha = 0.12f),
        disabledOn = Color(0xFF6B6B6B),
        secondaryBg = Color(0xFFFFFFFF).copy(alpha = 0.12f),
        secondaryOn = Color(0xFFF5F5F5)
    ),
    state = StateColors(
        hover = Color(0xFFFFFFFF).copy(alpha = 0.08f),
        pressed = Color(0xFFFFFFFF).copy(alpha = 0.12f),
        focus = Color(0xFFFFFFFF).copy(alpha = 0.12f),
        selectedFill = Color(0xFFFFFFFF).copy(alpha = 0.14f),
        focusRing = Color(0xFFFFFFFF),
        scrim = Color(0xFF000000).copy(alpha = 0.72f),
        shadow = Color(0xFF000000).copy(alpha = 0.6f),
        skeletonBase = Color(0xFFFFFFFF).copy(alpha = 0.08f),
        skeletonHighlight = Color(0xFFFFFFFF).copy(alpha = 0.14f)
    ),
    control = ControlColors(
        track = Color(0xFFFFFFFF).copy(alpha = 0.3f),
        fill = Color(0xFFF2F2F2),
        thumbOn = Color(0xFFF2F2F2),
        thumbOff = Color(0xFFB0B0B0)
    ),
    error = StatusColors(
        fg = Color(0xFFFF9088),
        container = Color(0xFF331717),
        onContainer = Color(0xFFFFABA3),
        border = Color(0xFFC24A4A),
        solid = Color(0xFFD93A3A),
        onSolid = Color(0xFFFFFFFF)
    ),
    warning = StatusColors(
        fg = Color(0xFFF2C14E),
        container = Color(0xFF2E2409),
        onContainer = Color(0xFFF7D27A),
        border = Color(0xFFB8891F),
        solid = Color(0xFFF2C14E),
        onSolid = Color(0xFF2A1F00)
    ),
    success = StatusColors(
        fg = Color(0xFF6FD08C),
        container = Color(0xFF0F2616),
        onContainer = Color(0xFF8EE3A6),
        border = Color(0xFF3F9E5A),
        solid = Color(0xFF4CBE74),
        onSolid = Color(0xFF0B2A14)
    )
)