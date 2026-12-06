package com.mossich.player.core.playback

/**
 * Selectable audio-processing engine for tempo / pitch manipulation.
 *
 * Engine-agnostic contract shared by the preferences layer, the playback
 * service and (later) the settings UI. None of those layers knows how an
 * engine is implemented; the mapping onto the concrete playback backend lives
 * exclusively inside the player adapter.
 *
 * Lives in `core` so `core.datastore` can persist it without depending on a
 * feature package (same pattern as the theme mode enum).
 *
 * [storageKey] is the stable value written to DataStore. Renaming an enum
 * constant must never change its storage key, or existing users would silently
 * lose their selection.
 */
enum class AudioProcessingEngine(val storageKey: String) {

    /**
     * mpv's built-in `scaletempo2` (WSOLA). Default engine: lowest CPU/battery
     * cost and always present in libmpv.
     */
    SCALETEMPO2("scaletempo2"),

    /**
     * Rubber Band Library R3 engine (`engine=finer`) through mpv's `rubberband`
     * audio filter. Higher quality at a significantly higher CPU/battery cost.
     * Availability depends on the native libmpv build and is probed at runtime;
     * when unavailable the adapter falls back to scaletempo2.
     */
    RUBBERBAND_R3("rubberband_r3");

    companion object {
        /** Resolves a persisted key; unknown or missing values fall back to the default. */
        fun fromStorageKey(key: String?): AudioProcessingEngine =
            entries.firstOrNull { it.storageKey == key } ?: SCALETEMPO2
    }
}