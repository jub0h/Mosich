package com.mosich.player.core.model

/**
 * Sort criteria for the tracks list.
 *
 * Declared in the order the Tracks popover shows them: from the shortest label to the longest one.
 * These live in the domain layer so the preferences store can persist them without the core layer
 * depending on a feature, following the same pattern as the audio-processing engine selection.
 */
enum class SortCriterion {
    /** Release year, taken from the DATE tag or the MediaStore YEAR column. */
    YEAR,

    /** Track title, compared with locale-aware collation. */
    NAME,

    /** Track duration in milliseconds. */
    DURATION,

    /** Epoch seconds of when the file was added to the library. */
    ADDED,

    /** Epoch seconds of the file's last modification. */
    MODIFIED;

    companion object {
        /** Newest additions first, the order the tracks list originally shipped with. */
        val DEFAULT = ADDED

        /** Resolves a persisted name, falling back to [DEFAULT] when it is missing or unknown. */
        fun fromStorageKey(key: String?): SortCriterion =
            SortCriterion.entries.firstOrNull { it.name == key } ?: DEFAULT
    }
}

/**
 * Sort direction. Ascending is the upward arrow (A to Z, old to new, short to long); descending is
 * the downward one and reverses it.
 */
enum class SortDirection {
    ASCENDING,
    DESCENDING;

    companion object {
        /** Descending, so the default order shows the most recent additions first. */
        val DEFAULT = DESCENDING

        /** Resolves a persisted name, falling back to [DEFAULT] when it is missing or unknown. */
        fun fromStorageKey(key: String?): SortDirection =
            SortDirection.entries.firstOrNull { it.name == key } ?: DEFAULT
    }
}