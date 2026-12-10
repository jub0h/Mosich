package com.mosich.player.feature.tabs.tracks.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.tabs.home.components.heroBlurEffect

/**
 * Sort criteria available in the Tracks tab popover.
 *
 * The values only describe the UI options for now; the ViewModel that will eventually consume the
 * selection is wired in a later phase.
 */
enum class SortCriterion { ADDED, NAME, DURATION, MODIFIED, YEAR }

/** Sort direction: ascending or descending. */
enum class SortDirection { ASCENDING, DESCENDING }

/** Diameter of the circular sort button, in dp. */
private val SortButtonSize = 36.dp

/** Size of the icon inside the button, in dp. */
private val SortIconSize = 20.dp

/** Height of each segmented direction button, in dp. */
private val DirectionButtonHeight = 32.dp

/** Corner radius of each segmented direction button, in dp. */
private val DirectionButtonCorner = 8.dp

/** Corner radius of the popover surface, in dp. */
private val PopoverCorner = 12.dp

/** Alpha of the sort button surface: lets the rows and the scrim show through. */
private const val SortButtonSurfaceAlpha = 0.95f

/** Alpha of the popover surface: more opaque than the button so the items read clearly. */
private const val PopoverSurfaceAlpha = 0.85f

/**
 * Sort button with popover for the Tracks tab.
 *
 * The button is a 36dp circle with the sort icon, drawn on a semi transparent surface that lets
 * the row underneath show through. Tapping it opens a Material 3 [DropdownMenu] anchored to the
 * button, with a direction toggle at the top and the five criteria below. A check mark shows the
 * currently selected criterion and the selected direction is visually filled.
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

    Box(
        modifier = modifier
            .offset(x = 3.dp, y = 3.dp)
    ) {
        // Circular button: semi transparent surface, no border, no Material ripple.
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
                .background(surfaceColor.copy(alpha = SortButtonSurfaceAlpha))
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

        // Popover: DropdownMenu anchored to the button. containerColor paints the surface behind
        // the items; the alpha keeps the row behind the button visible at its edges.
        DropdownMenu(
            expanded = isExpanded,
            onDismissRequest = { isExpanded = false },
            containerColor = surfaceColor.copy(alpha = PopoverSurfaceAlpha),
            shape = RoundedCornerShape(PopoverCorner),
            modifier = Modifier.width(220.dp)
        ) {
            // Direction toggle: two segmented buttons sharing the row width.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)
            ) {
                SortDirectionButton(
                    text = stringResource(R.string.tracks_sort_direction_ascending),
                    selected = direction == SortDirection.ASCENDING,
                    onClick = { direction = SortDirection.ASCENDING },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                SortDirectionButton(
                    text = stringResource(R.string.tracks_sort_direction_descending),
                    selected = direction == SortDirection.DESCENDING,
                    onClick = { direction = SortDirection.DESCENDING },
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                color = borderColor
            )

            // Five criteria: the selected one carries the check mark.
            SortCriterionRow(
                text = stringResource(R.string.tracks_sort_criterion_added),
                selected = selectedCriterion == SortCriterion.ADDED,
                contentColor = popoverContentColor,
                onClick = { selectedCriterion = SortCriterion.ADDED }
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
                text = stringResource(R.string.tracks_sort_criterion_modified),
                selected = selectedCriterion == SortCriterion.MODIFIED,
                contentColor = popoverContentColor,
                onClick = { selectedCriterion = SortCriterion.MODIFIED }
            )
            SortCriterionRow(
                text = stringResource(R.string.tracks_sort_criterion_year),
                selected = selectedCriterion == SortCriterion.YEAR,
                contentColor = popoverContentColor,
                onClick = { selectedCriterion = SortCriterion.YEAR }
            )

            // Bottom breathing room: DropdownMenuItem already adds its own padding, so a tiny
            // spacer is enough to keep the popover visually balanced.
            Spacer(modifier = Modifier.size(4.dp))
        }
    }
}

/**
 * One of the two direction buttons at the top of the popover.
 *
 * Selected: filled with the active surface token and bold label.
 * Unselected: transparent background, secondary label, still a solid tap target.
 */
@Composable
private fun SortDirectionButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fill = if (selected) {
        MosichTheme.colors.action.bg
    } else {
        MosichTheme.colors.surface.copy(alpha = 0f)
    }
    val contentColor = if (selected) {
        MosichTheme.colors.action.on
    } else {
        MosichTheme.colors.text.secondary
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(DirectionButtonCorner))
            .background(fill)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}

/**
 * One criterion row inside the popover: text plus a trailing check when selected.
 *
 * Uses [DropdownMenuItem] so it inherits the standard touch target and content padding.
 */
@Composable
private fun SortCriterionRow(
    text: String,
    selected: Boolean,
    contentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = contentColor
            )
        },
        trailingIcon = if (selected) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            null
        },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        onClick = onClick
    )
}