package com.mosich.player.feature.tabs.tracks.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.tabs.home.components.heroBlurEffect
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Sort criteria available in the Tracks tab popover, declared in the order they are shown: from the
 * shortest label to the longest one.
 *
 * The values only describe the UI options for now; the ViewModel that will eventually consume the
 * selection is wired in a later phase.
 */
enum class SortCriterion { YEAR, NAME, DURATION, ADDED, MODIFIED }

/** Sort direction: ascending is the upward arrow, descending the downward one. */
enum class SortDirection { ASCENDING, DESCENDING }

/** Diameter of the circular sort button, in dp. */
private val SortButtonSize = 36.dp

/** Size of the icon inside the button, in dp. */
private val SortIconSize = 20.dp

/** Horizontal nudge of the button from its slot in the header, in dp. */
private val SortButtonOffsetX = 3.dp

/** Vertical nudge of the button from its slot in the header, in dp. */
private val SortButtonOffsetY = 13.dp

/** Corner radius of the popover surface, in dp. */
private val PopoverCorner = 16.dp

/** Width of the popover: fits the longest label plus its radio without wrapping at normal scale. */
private val PopoverWidth = 220.dp

/** Extra drop of the popover below its default placement, so it clears the button. */
private val PopoverGap = 2.dp

/** Side of each square icon slot inside the direction pill, in dp. */
private val DirectionSlotSize = 32.dp

/** Size of the arrow inside each slot, in dp. */
private val DirectionIconSize = 18.dp

/** Breathing room between the pill edge and its slots, in dp. */
private val PillPadding = 4.dp

/** Amplitude of the pill bounce, in dp, so it reads the same on either hop. */
private val PillBounce = 3.dp

/** Total travel time of the pill marker, no matter which side it comes from. */
private const val PillTravelMillis = 500

/** Moment the departure bounce ends and the travel begins. */
private const val PillLaunchMillis = 60

/** Moment the travel ends and the arrival bounce begins. */
private const val PillSettleMillis = 380

/** Size of the radio glyph on each criterion row, in dp. */
private val RadioSize = 20.dp

/**
 * Diameter of the inner dot as a share of the radio glyph. Taken from ic_radio_button_checked: its
 * dot has radius 5 on a 24 unit viewport, so the diameter is 10 of 24. Drawing the dot at this share
 * makes the animated result match that drawable exactly.
 */
private const val RadioDotRatio = 10f / 24f

/**
 * Sort button with popover for the Tracks tab.
 *
 * The button is a 36dp circle with the sort icon on the solid surface token. Tapping it opens a
 * Material 3 [DropdownMenu] anchored to it, dropped [PopoverGap] below its default placement so the
 * two shapes never touch, laid out in three parts:
 *
 * - A header row with the section title and, on the same line, a pill holding the two direction
 *   arrows. A circular marker travels between the arrows in a fixed [PillTravelMillis] with a small
 *   bounce at both ends, instead of blinking into place, and the arrow tints cross over as it passes.
 * - A one pixel rule spanning the full width of the popover.
 * - One row per criterion, ordered from the shortest label to the longest, each with a radio on the
 *   trailing edge. The ring is always drawn; selecting a row grows the inner dot inside it with a
 *   small bounce, so the change reads as the dot being added rather than the whole glyph swapping.
 *
 * Both the button and the popover paint the surface token at full opacity, so nothing behind them
 * shows through and the decorative border of that layer reads at its intended contrast.
 *
 * The nudge that places the button lives on the same box the menu anchors to, so moving the button
 * carries the popover with it and the gap between them holds without a second adjustment.
 *
 * **Phase status**: this is a visual shell. The criterion, direction and popover state live inside
 * the component itself and no callback leaves it, so the list does not reorder yet. A later phase
 * replaces these internal states with real callbacks to the ViewModel.
 *
 * @param modifier Optional Compose modifier. The caller decides where the button sits; the
 *   popover follows it.
 * @param fadeProgress How far the button has faded out, from 0 to 1, read at call time.
 * @param isHidden Whether the button is currently hidden and should not receive taps.
 */
@Composable
fun TracksSortMenu(
    modifier: Modifier = Modifier,
    fadeProgress: () -> Float = { 0f },
    isHidden: Boolean = false
) {
    var isExpanded by remember { mutableStateOf(false) }
    var selectedCriterion by remember { mutableStateOf(SortCriterion.ADDED) }
    var direction by remember { mutableStateOf(SortDirection.DESCENDING) }

    val surfaceColor = MosichTheme.colors.surface
    val borderColor = MosichTheme.colors.border.deco.surface
    val iconColor = MosichTheme.colors.icon.active.bg
    val popoverContentColor = MosichTheme.colors.text.primary

    val density = LocalDensity.current
    val blurPx = with(density) { 5.dp.toPx() }
    // One physical pixel, which is below 1dp on any screen denser than mdpi.
    val hairline = with(density) { 1.toDp() }

    Box(
        modifier = modifier
            .offset(x = SortButtonOffsetX, y = SortButtonOffsetY)
    ) {
        // Circular button: solid surface, no border, no Material ripple.
        Box(
            modifier = Modifier
                .size(SortButtonSize)
                .graphicsLayer {
                    val t = fadeProgress()
                    alpha = 1f - t
                    val scale = 1f - 0.12f * t
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                    renderEffect = heroBlurEffect(blurPx * t)
                }
                .clip(CircleShape)
                .background(surfaceColor)
                .clickable(
                    enabled = !isHidden,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { isExpanded = !isExpanded }
                )
                .then(if (isHidden) Modifier.clearAndSetSemantics {} else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sort),
                contentDescription = stringResource(R.string.tracks_sort),
                tint = iconColor,
                modifier = Modifier.size(SortIconSize)
            )
        }

        // Popover: DropdownMenu anchored to the button, on the same solid surface. The vertical
        // offset is added on top of wherever the menu would place itself, so it always clears the
        // button by that much instead of sitting against it. The anchor is the box that carries the
        // button nudge, so nudging the button further moves this menu by the same amount.
        DropdownMenu(
            expanded = isExpanded,
            onDismissRequest = { isExpanded = false },
            offset = DpOffset(x = 0.dp, y = PopoverGap),
            containerColor = surfaceColor,
            shape = RoundedCornerShape(PopoverCorner),
            modifier = Modifier.width(PopoverWidth)
        ) {
            SortPopoverHeader(
                direction = direction,
                onDirectionChange = { direction = it }
            )

            // Edge to edge: no horizontal padding, so the rule meets both sides of the popover.
            HorizontalDivider(thickness = hairline, color = borderColor)

            SortCriterionRow(
                text = stringResource(R.string.tracks_sort_criterion_year),
                selected = selectedCriterion == SortCriterion.YEAR,
                contentColor = popoverContentColor,
                onClick = { selectedCriterion = SortCriterion.YEAR }
            )
            SortCriterionRow(
                text = stringResource(R.string.tracks_sort_criterion_name),
                selected = selectedCriterion == SortCriterion.NAME,
                contentColor = popoverContentColor,
                onClick = { selectedCriterion = SortCriterion.NAME }
            )
            SortCriterionRow(
                text = stringResource(R.string.tracks_sort_criterion_duration),
                selected = selectedCriterion == SortCriterion.DURATION,
                contentColor = popoverContentColor,
                onClick = { selectedCriterion = SortCriterion.DURATION }
            )
            SortCriterionRow(
                text = stringResource(R.string.tracks_sort_criterion_added),
                selected = selectedCriterion == SortCriterion.ADDED,
                contentColor = popoverContentColor,
                onClick = { selectedCriterion = SortCriterion.ADDED }
            )
            SortCriterionRow(
                text = stringResource(R.string.tracks_sort_criterion_modified),
                selected = selectedCriterion == SortCriterion.MODIFIED,
                contentColor = popoverContentColor,
                onClick = { selectedCriterion = SortCriterion.MODIFIED }
            )

            // Bottom breathing room: DropdownMenuItem already adds its own padding, so a tiny
            // spacer is enough to keep the popover visually balanced.
            Spacer(modifier = Modifier.size(4.dp))
        }
    }
}

/**
 * Title of the popover and, on the same line, the direction pill.
 *
 * The pill holds the downward arrow first and the upward one second. A circular marker sits behind
 * them and travels between the two slots: the animation runs in slot space with a fixed duration, so
 * the hop always takes [PillTravelMillis] and the bounce keeps the same size in dp. Its position is
 * resolved at placement time, so the travel never recomposes the popover.
 */
@Composable
private fun SortPopoverHeader(
    direction: SortDirection,
    onDirectionChange: (SortDirection) -> Unit
) {
    val titleColor = MosichTheme.colors.text.primary
    val pillColor = MosichTheme.colors.e2
    val markerColor = MosichTheme.colors.action.bg

    val density = LocalDensity.current
    val slotPx = with(density) { DirectionSlotSize.toPx() }

    // Descending is slot 0, ascending is slot 1. The bounce is a share of one slot, which keeps it
    // at a constant dp size because both slots measure the same.
    val target = if (direction == SortDirection.DESCENDING) 0f else 1f
    val bounceSlots = PillBounce / DirectionSlotSize
    val markerPosition = remember { Animatable(target) }

    LaunchedEffect(target) {
        val start = markerPosition.value
        if (start == target) return@LaunchedEffect
        val way = if (target > start) 1f else -1f
        markerPosition.animateTo(
            targetValue = target,
            animationSpec = keyframes {
                durationMillis = PillTravelMillis
                start at 0 using FastOutSlowInEasing
                (start - way * bounceSlots) at PillLaunchMillis using FastOutSlowInEasing
                (target + way * bounceSlots) at PillSettleMillis using FastOutSlowInEasing
                target at PillTravelMillis
            }
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.tracks_sort_title),
            // titleLarge is 22sp in the app scale, a clear step above the 16sp of the options.
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillColor)
                .padding(PillPadding)
        ) {
            // Travelling marker, behind the arrows. The padding above already insets it, so the
            // offset only needs to cover whole slots.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(DirectionSlotSize)
                    .offset {
                        IntOffset((markerPosition.value * slotPx).roundToInt(), 0)
                    }
                    .clip(CircleShape)
                    .background(markerColor)
            )

            Row {
                DirectionSlot(
                    iconRes = R.drawable.ic_arrow_downward,
                    contentDescription = stringResource(R.string.tracks_sort_direction_descending),
                    slotIndex = 0,
                    position = { markerPosition.value },
                    onClick = { onDirectionChange(SortDirection.DESCENDING) }
                )
                DirectionSlot(
                    iconRes = R.drawable.ic_arrow_upward,
                    contentDescription = stringResource(R.string.tracks_sort_direction_ascending),
                    slotIndex = 1,
                    position = { markerPosition.value },
                    onClick = { onDirectionChange(SortDirection.ASCENDING) }
                )
            }
        }
    }
}

/**
 * One arrow inside the direction pill.
 *
 * Two copies of the same glyph are stacked: the resting tint below and the on-marker tint above.
 * The top one fades in as the marker arrives, read inside the layer block, so the colour follows the
 * travelling circle instead of flipping ahead of it.
 */
@Composable
private fun DirectionSlot(
    iconRes: Int,
    contentDescription: String,
    slotIndex: Int,
    position: () -> Float,
    onClick: () -> Unit
) {
    val restingTint = MosichTheme.colors.icon.inactive.e2
    val markerTint = MosichTheme.colors.action.on

    Box(
        modifier = Modifier
            .size(DirectionSlotSize)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = restingTint,
            modifier = Modifier.size(DirectionIconSize)
        )
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = markerTint,
            modifier = Modifier
                .size(DirectionIconSize)
                .graphicsLayer {
                    alpha = (1f - abs(position() - slotIndex)).coerceIn(0f, 1f)
                }
        )
    }
}

/**
 * One criterion row inside the popover: Medium label plus a trailing radio.
 *
 * Uses [DropdownMenuItem] so it inherits the standard touch target and content padding. The radio is
 * always present, selected or not, so the row never changes width when the selection moves.
 */
@Composable
private fun SortCriterionRow(
    text: String,
    selected: Boolean,
    contentColor: Color,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = contentColor
            )
        },
        trailingIcon = {
            SortRadio(selected = selected, tint = contentColor)
        },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        onClick = onClick
    )
}

/**
 * Radio glyph: the unchecked ring always, plus an inner dot that grows inside it when selected.
 *
 * The ring never fades, so the change reads as the dot being added rather than the whole icon being
 * swapped. The dot is a plain circle at [RadioDotRatio] of the glyph, which is the exact proportion
 * of the dot in ic_radio_button_checked, so the settled result matches that drawable. It is scaled
 * in its own layer instead of resized, so the bounce costs no relayout.
 */
@Composable
private fun SortRadio(
    selected: Boolean,
    tint: Color
) {
    val dot = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "sortRadioDot"
    )

    Box(
        modifier = Modifier.size(RadioSize),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_radio_button_unchecked),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(RadioSize)
        )
        Box(
            modifier = Modifier
                .size(RadioSize * RadioDotRatio)
                .graphicsLayer {
                    val f = dot.value.coerceAtLeast(0f)
                    scaleX = f
                    scaleY = f
                    alpha = f.coerceAtMost(1f)
                }
                .clip(CircleShape)
                .background(tint)
        )
    }
}