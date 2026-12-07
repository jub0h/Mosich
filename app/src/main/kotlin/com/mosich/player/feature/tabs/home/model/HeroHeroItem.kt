package com.mosich.player.feature.tabs.home.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable

/**
 * One card of the Home hero carousel.
 *
 * The model is intentionally independent of the library models: a future editorial card about an
 * album, an artist or a playlist can be represented here without changing the carousel engine.
 * Only track picks are produced today.
 *
 * Artwork is not resolved here. [coverPath] is a library path that the UI turns into a file through
 * `CoverRepository`, exactly like the other Home sections do, so no decoding happens while the
 * selection is built.
 *
 * @param key Stable identity, used as the Compose key and as the pager item identity.
 * @param songId MediaStore id of the picked track, or null for future non-track cards.
 * @param coverPath Library path whose embedded artwork should be shown, or null when unknown.
 * @param labelRes Short editorial line rendered above the title.
 * @param title Main line; the page renders it on up to two lines.
 * @param subtitle Secondary line merged into the title by the page, or null when absent.
 * @param actionRes Label of the pill action.
 */
@Immutable
data class HomeHeroItem(
    val key: String,
    val songId: Long?,
    val coverPath: String?,
    @StringRes val labelRes: Int,
    val title: String,
    val subtitle: String?,
    @StringRes val actionRes: Int
)