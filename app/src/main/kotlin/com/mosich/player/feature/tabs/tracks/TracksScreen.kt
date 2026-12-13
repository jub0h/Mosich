package com.mosich.player.feature.tabs.tracks

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mosich.player.core.designsystem.components.TrackRow
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.tabs.tracks.components.TracksHeader
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Width of the current track bar, mirroring the one TrackRow draws for the other lists. */
private val IndicatorWidth = 3.dp

/** Total travel time of the bar, no matter how many rows it crosses. */
private const val IndicatorTravelMillis = 1000

/** Moment the departure bounce ends and the travel begins. */
private const val IndicatorLaunchMillis = 110

/** Moment the travel ends and the arrival bounce begins. */
private const val IndicatorSettleMillis = 830

/** Amplitude of both bounces, in dp, so they read the same on a short and on a long jump. */
private val IndicatorBounce = 6.dp

/**
 * Duration shared by the row placement animation and the bar when the list is reordered.
 *
 * Both use the same tween and easing so they arrive together. A spring, which is the default for
 * item placement, has no fixed duration and could not be matched by the bar.
 */
private const val ReorderAnimMillis = 350

/**
 * Tracks screen of Mosich.
 *
 * Shows the full list of scanned songs in the order the user picked in the sort popover: year, name,
 * duration, date added or date modified, ascending or descending. The selection is persisted, so the
 * list comes back in the same order after a restart. Tapping a song starts playback via
 * [PlaybackController] connected to the PlaybackService, building the queue from the list as it is
 * ordered at that moment so that the playback order respects the visual order.
 *
 * **Full bleed list**: the list fills the whole tab, from the top of the window down. Rows scroll
 * under the status bar and under the header text instead of stopping below it. The header is an
 * overlay drawn on top, and [TracksHeader] paints the fading scrim that keeps its title and count
 * readable over whatever is passing underneath.
 *
 * **Static header**: the title and the sort button never react to scroll. They keep the same size
 * and position at all times and the title matches the Home brand header title. The measured height
 * of the header becomes the top content padding of the list, so the first row still starts below it
 * at rest and the arrangement follows the status bar inset and the system font scale without
 * hardcoded offsets.
 *
 * The count is the one piece of the header that reacts: this screen hands the header the travel of
 * the first row, read at call time, and the header fades the count out once a row reaches it. The
 * count keeps its slot while hidden, so the header height and the content padding never change.
 *
 * **Insets**: this tab draws edge to edge. The shell does not inset it, so both the background and
 * the rows reach the top of the window, and the header takes the status bar inset itself. The
 * window level setup that keeps OEM scrims, force dark and cutout out of the way is applied once in
 * configureEdgeToEdge().
 *
 * **Reordering**: rows animate to their new slots with a [ReorderAnimMillis] placement tween. The
 * fade specs of that modifier are disabled because [TrackRow] already owns its entrance fade, and
 * fading twice would read as a flicker. Since the list keys are the song ids, rows that stay visible
 * keep their composition and slide; rows that enter or leave simply fade through TrackRow.
 *
 * A change of order also normalizes the list to the top. That is a correction of a few pixels rather
 * than a jump: the sort button only accepts taps while the list sits within the count fade threshold
 * of the top, so the popover can never be opened from deep in the list.
 *
 * **Travelling current track indicator**: the rows do not draw their own bar here. A single bar
 * lives over the list and slides from the track that was playing to the one that starts, with a
 * small anticipation on departure and a small overshoot on arrival. The whole trip lasts
 * [IndicatorTravelMillis] regardless of the distance, so a longer jump simply moves faster, while
 * both bounces keep the same size in dp.
 *
 * That trip is reserved for a real track change. When the playing track stays the same and only its
 * row moved, because the list was reordered or the library changed, the bar travels with the row
 * placement animation instead and never drags the list along.
 *
 * The bar animates in fractional row index rather than in pixels and resolves its position from
 * the lazy list layout info at draw time. That keeps it glued to its rows when the list moves, and
 * makes the bounce amplitude independent of the jump length.
 *
 * **Offset space**: item offsets from the layout info are measured from the start of the content,
 * not from the top edge of the layout, so an item at offset zero sits one top content padding below
 * that edge. Every calculation here stays in that offset space and only the drawing converts it,
 * by adding the top content padding. Mixing the two spaces is what used to leave the bar one
 * header height above the track that was actually playing.
 *
 * When the destination of a real track change is not fully visible below the header, the list scrolls
 * it into view over that same second and with the same timing, so the bar and the list arrive
 * together.
 *
 * **Row appearance animation**: each row fades in with a subtle vertical offset and scale
 * when it first enters composition during a session. The animation runs only once per row
 * per session, not on every recomposition.
 *
 * **Covers via Coil**: each row ([TrackRow]) shows the cover that TagLib extracted during
 * the scan and that [com.mosich.player.core.data.repository.CoverRepository] saved to disk.
 * If a song has no cover, a placeholder with a music note icon is shown. The first resolution is
 * synchronous (cached in the repository) so the row never flashes a placeholder, but the result is
 * not frozen: it is re-resolved whenever the library list re-emits (scan batches, updates, reorders)
 * or the row becomes the playing track, so a cover that was not available on the first lookup still
 * reaches the row later. Covers never get mixed between songs thanks to the stable key of the
 * LazyColumn and Coil's caching by file path.
 *
 * **State in the ViewModel**. The sorted list, the sort selection, the current track and playback
 * come from [TracksViewModel]. The CoverRepository is the Hilt singleton, shared with the playback
 * service.
 *
 * **This screen does not perform cover extraction.** Extraction already happened during
 * the scan in [AudioRepository].
 */
@Composable
fun TracksScreen(
    modifier: Modifier = Modifier,
    viewModel: TracksViewModel = viewModel()
) {
    // Songs already ordered by the persisted criterion and direction.
    val sortedSongs by viewModel.songs.collectAsState()
    val sortCriterion by viewModel.sortCriterion.collectAsState()
    val sortDirection by viewModel.sortDirection.collectAsState()
    val backgroundColor = MosichTheme.colors.bg
    val listState = rememberLazyListState()

    // Reactive Flow from the controller: mediaId of the track currently playing
    val currentPlayingMediaId by viewModel.currentMediaId.collectAsState()

    // Measured height of the header overlay, including the status bar inset it takes itself.
    // The list reserves it as top content padding so the first row starts below the header,
    // while scrolling still carries the rows underneath it.
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(density) { headerHeightPx.toDp() }

    val indicatorColor = MosichTheme.colors.border.active.surface
    val indicatorWidthPx = with(density) { IndicatorWidth.toPx() }

    // How far the first row has risen from its rest position. Every row shares one height, so the
    // index times that height plus the partial offset gives the travel. Read at call time by the
    // header, so scrolling never recomposes this screen.
    val listScrollOffsetPx: () -> Int = remember(listState) {
        {
            val rowHeight = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
            listState.firstVisibleItemScrollOffset + listState.firstVisibleItemIndex * rowHeight
        }
    }

    // -1 when nothing from this list is playing: the bar is simply not drawn.
    val currentTrackIndex = remember(sortedSongs, currentPlayingMediaId) {
        sortedSongs.indexOfFirst { it.id.toString() == currentPlayingMediaId }
    }

    // Fractional row index of the bar. Animating in row space keeps it attached to its rows and
    // makes the bounce a fixed number of dp on any jump.
    val indicatorPosition = remember { Animatable(0f) }
    var indicatorVisible by remember { mutableStateOf(false) }

    // Previous causes of an index change, so the effect can tell a real track change from a row that
    // merely moved because the list was reordered or the library changed.
    var lastPlayingMediaId by remember { mutableStateOf<String?>(null) }
    var lastSortCriterion by remember { mutableStateOf(sortCriterion) }
    var lastSortDirection by remember { mutableStateOf(sortDirection) }

    LaunchedEffect(currentTrackIndex, sortCriterion, sortDirection) {
        val sortChanged = sortCriterion != lastSortCriterion || sortDirection != lastSortDirection
        val trackChanged = currentPlayingMediaId != lastPlayingMediaId
        lastSortCriterion = sortCriterion
        lastSortDirection = sortDirection
        lastPlayingMediaId = currentPlayingMediaId

        // A new order always starts at the top. The sort button is only reachable near the top, so
        // this corrects a few pixels instead of jumping across the library.
        if (sortChanged) {
            listState.scrollToItem(0)
        }

        if (currentTrackIndex < 0) {
            indicatorVisible = false
            return@LaunchedEffect
        }

        val target = currentTrackIndex.toFloat()

        // First track of the session: place the bar, do not slide it in from nowhere.
        if (!indicatorVisible) {
            indicatorPosition.snapTo(target)
            indicatorVisible = true
            return@LaunchedEffect
        }

        // Retargeting mid flight starts from where the bar actually is, not from the last target.
        val start = indicatorPosition.value
        if (start == target) return@LaunchedEffect

        // The playing track did not change, or the order changed at the same time: the row moved
        // because of a reorder or a library update. Travel with the rows instead of taking the one
        // second trip, and never scroll the list along.
        if (sortChanged || !trackChanged) {
            indicatorPosition.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = ReorderAnimMillis,
                    easing = FastOutSlowInEasing
                )
            )
            return@LaunchedEffect
        }

        val layoutInfo = listState.layoutInfo
        val firstItem = layoutInfo.visibleItemsInfo.firstOrNull()
        if (firstItem == null || firstItem.size <= 0) {
            indicatorPosition.snapTo(target)
            return@LaunchedEffect
        }

        // Every row has the same height, so one measured row gives the scale for the whole list.
        val rowHeightPx = firstItem.size
        val bounceRows = with(density) { IndicatorBounce.toPx() } / rowHeightPx
        val direction = if (target > start) 1f else -1f

        // Bring an off screen destination into the clear band below the header. Measured once and
        // travelled over the same second, so the list moves with the bar instead of jumping ahead.
        // Both the target and the band live in offset space: the band starts at 0, which is already
        // below the header, and ends at the viewport height minus both content paddings.
        val targetTop = firstItem.offset + (currentTrackIndex - firstItem.index) * rowHeightPx
        val bandBottom = layoutInfo.viewportSize.height -
            layoutInfo.beforeContentPadding - layoutInfo.afterContentPadding
        val scrollDelta = when {
            targetTop < 0 -> targetTop.toFloat()
            targetTop + rowHeightPx > bandBottom -> (targetTop + rowHeightPx - bandBottom).toFloat()
            else -> 0f
        }

        launch {
            indicatorPosition.animateTo(
                targetValue = target,
                animationSpec = keyframes {
                    durationMillis = IndicatorTravelMillis
                    start at 0 using FastOutSlowInEasing
                    (start - direction * bounceRows) at IndicatorLaunchMillis using
                        FastOutSlowInEasing
                    (target + direction * bounceRows) at IndicatorSettleMillis using
                        FastOutSlowInEasing
                    target at IndicatorTravelMillis
                }
            )
        }

        if (scrollDelta != 0f) {
            launch {
                // Same timing as the bar: still during the departure bounce, travelling on the
                // middle stretch, still again while the arrival bounce settles. animateScrollBy
                // applies the per frame deltas itself and honours an interrupting user drag.
                listState.animateScrollBy(
                    value = scrollDelta,
                    animationSpec = keyframes {
                        durationMillis = IndicatorTravelMillis
                        0f at 0 using FastOutSlowInEasing
                        0f at IndicatorLaunchMillis using FastOutSlowInEasing
                        scrollDelta at IndicatorSettleMillis using FastOutSlowInEasing
                        scrollDelta at IndicatorTravelMillis
                    }
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        // Track list: fills the tab and scrolls under the header and the status bar
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = headerHeight)
        ) {
            itemsIndexed(
                items = sortedSongs,
                key = { _, song -> song.id }
            ) { _, song ->
                // Is this song the one currently playing?
                val isCurrentTrack = song.id.toString() == currentPlayingMediaId

                // Cover file on disk, resolved synchronously for the first frame (the repository
                // caches resolved paths, so this is cheap and the row never flashes a placeholder).
                // The result is NOT frozen: a first null can become a real file later, so it is
                // re-resolved whenever the library list re-emits (scan batches, updates, reorders)
                // or this row becomes the playing track. Re-checks run on IO and hit the repository
                // cache, so they never block the main thread.
                var coverFile by remember(song.path) {
                    mutableStateOf(viewModel.coverFile(song.path))
                }
                LaunchedEffect(song.path, sortedSongs, isCurrentTrack) {
                    coverFile = withContext(Dispatchers.IO) {
                        viewModel.coverFile(song.path)
                    }
                }

                // Placement animation for reorders, on the item root. TrackRow does not take a
                // modifier, so it is wrapped instead of changed: the box wraps its 72dp row exactly,
                // which keeps the measured row height the indicator relies on. The fade specs are
                // null because TrackRow already fades itself in.
                Box(
                    modifier = Modifier.animateItem(
                        fadeInSpec = null,
                        placementSpec = tween<IntOffset>(
                            durationMillis = ReorderAnimMillis,
                            easing = FastOutSlowInEasing
                        ),
                        fadeOutSpec = null
                    )
                ) {
                    TrackRow(
                        song = song,
                        coverFile = coverFile,
                        isCurrentTrack = isCurrentTrack,
                        onClick = { viewModel.onSongClick(song) },
                        onMoreClick = { /* TODO: future track options menu */ },
                        showCurrentTrackIndicator = false
                    )
                }
            }
        }

        // Single current track bar for the whole list, so it can travel between rows.
        // Position is resolved at draw time from the layout info, which keeps it attached to its
        // row while the list scrolls without recomposing or relaying out anything.
        // It sits under the header, so the scrim fades it like any other row content.
        Spacer(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxSize()
                .drawBehind {
                    if (!indicatorVisible) return@drawBehind
                    val layoutInfo = listState.layoutInfo
                    val firstItem = layoutInfo.visibleItemsInfo.firstOrNull()
                        ?: return@drawBehind
                    val rowHeight = firstItem.size.toFloat()
                    if (rowHeight <= 0f) return@drawBehind

                    // Item offsets start at the content, not at the top edge of the layout, so the
                    // top content padding is added here to land on the row that is really there.
                    val top = layoutInfo.beforeContentPadding + firstItem.offset +
                        (indicatorPosition.value - firstItem.index) * rowHeight

                    drawRect(
                        color = indicatorColor,
                        topLeft = Offset(0f, top),
                        size = Size(indicatorWidthPx, rowHeight)
                    )
                }
        )

        // Header overlay: pinned title and sort button, count that fades once rows reach it, and
        // its own fading scrim. Apart from the button and the popover, it has no pointer input, so
        // drags and taps go through to the list underneath.
        TracksHeader(
            trackCount = sortedSongs.size,
            selectedCriterion = sortCriterion,
            direction = sortDirection,
            onCriterionChange = viewModel::onSortCriterionChange,
            onDirectionChange = viewModel::onSortDirectionChange,
            listScrollOffsetPx = listScrollOffsetPx,
            modifier = Modifier
                .align(Alignment.TopStart)
                .onSizeChanged { headerHeightPx = it.height }
        )
    }
}