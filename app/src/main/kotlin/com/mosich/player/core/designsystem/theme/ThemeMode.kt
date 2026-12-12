package com.mosich.player.core.designsystem.theme

/**
 * Theme modes available in Mosich.
 *
 * Mosich supports 3 themes, all in grayscale (the exact values live in
 * Color.kt):
 * - LIGHT (Light): white background (#FFFFFF), dark text.
 * - DARK (Dark): very dark gray background (#151515), light text.
 * - NIGHT (Night): pure black background (#000000), ideal for AMOLED
 *   screens and nighttime use.
 *
 * The cycle goes through the 3 themes in order and returns to the start:
 * - Light system:  LIGHT -> DARK -> NIGHT -> LIGHT...
 * - Dark system:   DARK -> NIGHT -> LIGHT -> DARK...
 *
 * The cycle is anchored to the system theme at startup so that the first
 * change goes in the natural direction (if the system is light, the first
 * tap goes to Dark; if it is dark, the first tap goes to Night).
 *
 * IMPORTANT: the value name ([name]) is stored in DataStore. Do not
 * rename existing values without migrating the stored preference.
 */
enum class ThemeMode {
    LIGHT,
    DARK,
    NIGHT;

    companion object {
        /** Cycle order anchored to the system theme. */
        fun cycleOrder(systemIsDark: Boolean): List<ThemeMode> =
            if (systemIsDark) listOf(DARK, NIGHT, LIGHT)
            else listOf(LIGHT, DARK, NIGHT)

        /** Next theme in the cycle for the current theme. */
        fun next(current: ThemeMode, systemIsDark: Boolean): ThemeMode {
            val order = cycleOrder(systemIsDark)
            val index = order.indexOf(current)
            return order[(index + 1) % order.size]
        }
    }
}