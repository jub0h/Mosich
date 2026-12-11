package com.mosich.player.core.model

import android.icu.text.Collator
import com.mosich.player.core.locale.LocaleManager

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

/**
 * Orders [songs] by [criterion] in [direction], with locale-aware title comparison.
 *
 * Rows that carry no usable value for the criterion are appended at the end in BOTH directions, so
 * flipping the arrow never buries the real data under a block of unknowns. Within equal criterion
 * values the order is stable and always ascending: collated title, then the MediaStore id.
 *
 * Lives here (and not in a ViewModel) because both the Tracks screen and the playback service need
 * the same order: the screen for the visible list and the service to keep the active queue aligned
 * with it.
 */
fun sortSongs(
    songs: List<Song>,
    criterion: SortCriterion,
    direction: SortDirection,
    language: String
): List<Song> {
    if (songs.isEmpty()) return emptyList()

    // A fresh collator per sort: an unfrozen ICU Collator is mutable and not thread-safe, and this
    // instance is only ever used inside this single background sort. Secondary strength ignores
    // case and treats accents as a secondary difference, so "Anima" and "Ánima" stay together.
    val collator = Collator.getInstance(LocaleManager.localeFor(language))
    collator.strength = Collator.SECONDARY

    val ascending = direction == SortDirection.ASCENDING

    val present = ArrayList<Song>(songs.size)
    val missing = ArrayList<Song>()
    for (song in songs) {
        if (hasSortValue(song, criterion)) present.add(song) else missing.add(song)
    }

    // Stable tie break, independent of the direction. Uses the bucketed comparison too, so a tie on
    // duration/year/date never resurfaces the raw collator's symbols-before-everything ordering.
    val byTitleThenId = Comparator<Song> { a, b ->
        val byTitle = compareTitlesAscending(a.title, b.title, collator)
        if (byTitle != 0) byTitle else a.id.compareTo(b.id)
    }

    val byCriterion = Comparator<Song> { a, b ->
        val directed = if (criterion == SortCriterion.NAME) {
            // NAME applies the direction only within a bucket (digits, then letters, then symbols);
            // the bucket order itself never flips, so the arrow never dumps symbols above everything
            // when reversed. See compareTitlesDirected for the reasoning.
            compareTitlesDirected(a.title, b.title, collator, ascending)
        } else {
            val primary = compareByCriterion(a, b, criterion, collator)
            if (ascending) primary else -primary
        }
        if (directed != 0) directed else byTitleThenId.compare(a, b)
    }

    return present.sortedWith(byCriterion) + missing.sortedWith(byTitleThenId)
}

/** Whether the song carries a usable value for [criterion]; unknown values sort last. */
private fun hasSortValue(song: Song, criterion: SortCriterion): Boolean = when (criterion) {
    SortCriterion.YEAR -> song.year != null && song.year != 0
    SortCriterion.NAME -> song.title.isNotBlank()
    SortCriterion.DURATION -> song.duration > 0L
    SortCriterion.ADDED -> song.dateAdded > 0L
    SortCriterion.MODIFIED -> song.dateModified > 0L
}

/** Compares the raw criterion value, before the direction is applied. NAME is handled separately. */
private fun compareByCriterion(
    a: Song,
    b: Song,
    criterion: SortCriterion,
    collator: Collator
): Int = when (criterion) {
    SortCriterion.YEAR -> (a.year ?: 0).compareTo(b.year ?: 0)
    SortCriterion.NAME -> compareTitlesAscending(a.title, b.title, collator) // not reached from sortSongs; kept for exhaustiveness
    SortCriterion.DURATION -> a.duration.compareTo(b.duration)
    SortCriterion.ADDED -> a.dateAdded.compareTo(b.dateAdded)
    SortCriterion.MODIFIED -> a.dateModified.compareTo(b.dateModified)
}

/**
 * Which group a title falls into for ordering purposes, independent of the collator: digits sort
 * before letters (the usual convention, matching most file browsers and players), and anything
 * else — punctuation, emoji, other symbols — sorts after both, instead of before everything as the
 * raw ICU collator would otherwise place it by default.
 *
 * Reads a full Unicode code point rather than a Char, so a leading emoji or other character outside
 * the Basic Multilingual Plane is classified from its real code point instead of a lone surrogate.
 */
private fun titleBucket(title: String): Int {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return 2
    val codePoint = trimmed.codePointAt(0)
    return when {
        Character.isDigit(codePoint) -> 0
        Character.isLetter(codePoint) -> 1
        else -> 2
    }
}

/** Bucket first, then collated title, always ascending — used for tie breaks, which never flip. */
private fun compareTitlesAscending(a: String, b: String, collator: Collator): Int {
    val bucketDiff = titleBucket(a).compareTo(titleBucket(b))
    return if (bucketDiff != 0) bucketDiff else collator.compare(a, b)
}

/**
 * Bucket first, then collated title — but only the collated part reverses with [ascending]. The
 * bucket order (digits, letters, symbols) stays fixed in both directions: flipping the arrow should
 * reverse Z-to-A within each group, not surface symbols above digits above letters.
 */
private fun compareTitlesDirected(a: String, b: String, collator: Collator, ascending: Boolean): Int {
    val bucketDiff = titleBucket(a).compareTo(titleBucket(b))
    if (bucketDiff != 0) return bucketDiff
    val collated = collator.compare(a, b)
    return if (ascending) collated else -collated
}
