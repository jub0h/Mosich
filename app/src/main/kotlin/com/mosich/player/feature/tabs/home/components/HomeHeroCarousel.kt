package com.mosich.player.feature.tabs.home.components

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.size.Size
import com.mosich.player.feature.tabs.home.model.HomeHeroItem
import java.io.File
import kotlinx.coroutines.delay

/** Share of the available screen height the hero takes on a phone. */
private const val HeroHeightFraction = 0.6f

/** On its side the hero is nearly the whole screen, leaving only the first rows below it. */
private const val LandscapeHeroHeightFraction = 0.86f

/** Width from which a window counts as wide enough for the landscape treatment. */
internal const val HeroWideWindowWidthDp = 600

/** How long a card stays on screen before the carousel turns by itself. */
private const val HeroAdvanceMillis = 5_500L

/** Duration of the page change, shared by the automatic advance and the settling of a swipe. */
private const val HeroSlideMillis = 1_150

private val HeroSlideEasing = CubicBezierEasing(0.32f, 0f, 0.15f, 1f)

/** Past this much scroll the hero is on its way out, so there is nobody to show the next card to. */
internal const val HeroStillFrom = 0.08f

/** How fast the wipe's edge bends when a finger lands, and straightens when the pager settles. */
private const val HeroCurveMillis = 260

/**
 * Height of the Home hero for the current window.
 *
 * Based on `Configuration.screenHeightDp`, which is the height available to the application and
 * already excludes the system bars, so the status bar height is never counted twice. Home uses the
 * same value as the collapse distance of the hero scroll effect.
 */
@Composable
fun homeHeroHeight(): Dp {
    val configuration = LocalConfiguration.current
    val wideLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
        configuration.screenWidthDp >= HeroWideWindowWidthDp
    val fraction = if (wideLandscape) LandscapeHeroHeightFraction else HeroHeightFraction
    return configuration.screenHeightDp.dp * fraction
}

/**
 * Pixel size the hero decodes its artwork at: the hero's own box, never the file's full resolution.
 * The preload uses the same size so it lands on the same memory cache entry the page will read.
 */
@Composable
internal fun homeHeroArtworkSize(): IntSize {
    val configuration = LocalConfiguration.current
    val heroHeight = homeHeroHeight()
    return with(LocalDensity.current) {
        IntSize(configuration.screenWidthDp.dp.roundToPx(), heroHeight.roundToPx())
    }
}

/** Artwork request shared by the page and the preload, so both resolve to the same cached bitmap. */
internal fun heroArtworkRequest(context: Context, cover: File, size: IntSize): ImageRequest =
    ImageRequest.Builder(context)
        .data(cover)
        .size(Size(size.width, size.height))
        .build()

/**
 * The Home hero as a carousel of editorial cards.
 *
 * The pager is endless in both directions, so a swipe back from the first card and an automatic
 * advance past the last one both work without a jump. A single card is a static hero: an endless
 * pager over one item would wrap onto itself and advance against nothing.
 *
 * The automatic advance is a composition-scoped loop, never a global timer. It is cancelled and
 * restarted whenever the finger lands, the app goes to the background or the card count changes,
 * which is also what reschedules the dwell after a manual swipe instead of stacking loops. It also
 * holds while the hero has scrolled away or another surface covers Home.
 *
 * The whole pager carries the scroll-away effect, so the cards leave as one cover rather than each
 * page fading on its own.
 *
 * @param items Cards to offer, in order. An empty list renders nothing.
 * @param coverFileOf Resolves a library path to its cached artwork, as the other Home sections do.
 * @param onActionClick Invoked when a card's pill is pressed.
 * @param heroScrollProgress How far the hero has scrolled away, from 0 to 1, read at call time.
 * @param isObscured Whether another surface covers Home right now, read at call time.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun HomeHeroCarousel(
    items: List<HomeHeroItem>,
    coverFileOf: (String) -> File?,
    onActionClick: () -> Unit,
    heroScrollProgress: () -> Float,
    isObscured: () -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val heroHeight = homeHeroHeight()
    val artworkSize = homeHeroArtworkSize()
    val isSingleItem = items.size == 1

    val pagerState = rememberPagerState(
        initialPage = if (isSingleItem) {
            0
        } else {
            (Int.MAX_VALUE / 2) - ((Int.MAX_VALUE / 2) % items.size)
        },
        pageCount = { if (isSingleItem) 1 else Int.MAX_VALUE }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isResumed = true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { isResumed = false }

    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(pagerState, items.size, isDragged, isResumed) {
        if (isSingleItem || isDragged || !isResumed) return@LaunchedEffect
        while (true) {
            delay(HeroAdvanceMillis)
            if (isObscured() || heroScrollProgress() > HeroStillFrom) continue
            pagerState.animateScrollToPage(
                page = pagerState.currentPage + 1,
                animationSpec = tween(HeroSlideMillis, easing = HeroSlideEasing)
            )
        }
    }

    // Warm only the next cover, so a turn never fades in from an empty page.
    LaunchedEffect(pagerState.currentPage, items, artworkSize) {
        if (isSingleItem) return@LaunchedEffect
        val next = items[(pagerState.currentPage + 1).mod(items.size)]
        val cover = next.coverPath?.let(coverFileOf) ?: return@LaunchedEffect
        context.imageLoader.enqueue(heroArtworkRequest(context, cover, artworkSize))
    }

    // A swipe bows the wipe's edge; an automatic advance keeps it straight. Held from the moment a
    // finger lands until the pager settles, and eased so grabbing a card mid-advance bends the edge
    // instead of snapping it.
    var userSwipe by remember { mutableStateOf(false) }
    LaunchedEffect(isDragged) { if (isDragged) userSwipe = true }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) userSwipe = false
        }
    }
    val wipeCurve by animateFloatAsState(
        targetValue = if (userSwipe) 1f else 0f,
        animationSpec = tween(HeroCurveMillis),
        label = "heroWipeCurve"
    )

    HorizontalPager(
        state = pagerState,
        userScrollEnabled = !isSingleItem,
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .heroScrollAway(heroScrollProgress)
    ) { page ->
        val item = items[page.mod(items.size)]
        HomeHeroPage(
            item = item,
            coverFile = item.coverPath?.let(coverFileOf),
            onActionClick = onActionClick,
            // Signed distance from settled: 0 on screen, +1 one page towards the next card.
            pageOffset = { (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction },
            wipeCurve = { wipeCurve }
        )
    }
}