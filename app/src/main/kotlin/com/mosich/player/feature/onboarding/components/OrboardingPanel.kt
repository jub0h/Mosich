package com.mosich.player.feature.onboarding.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.onboarding.state.OnboardingPhase
import kotlin.math.max
import kotlinx.coroutines.launch

/** Expanded panel height as a fraction of the window height. */
private const val ExpandedFraction = 0.60f

/** Height of the always-visible header, which is also the collapsed height. */
private val HeaderHeight = 64.dp

/** Minimum content height kept on very short screens (e.g. landscape). */
private val MinContentHeight = 120.dp

/** Duration of the settle animation towards an anchor. */
private const val SettleDurationMs = 260

/** Top corners of the panel; the bottom edge is flush with the window. */
private val PanelShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * Persistent two-anchor bottom panel of the onboarding flow.
 *
 * Anchors:
 * - Expanded: [ExpandedFraction] of the window height, showing the phase content.
 * - Collapsed: only the header, which acts as a compact card carrying a short
 *   message for the current [phase].
 *
 * Gesture contract: the HEADER is the drag affordance and is also clickable, so
 * expanding and collapsing never depends on the gesture alone. The phase content
 * below scrolls independently, so the panel never hijacks the content scroll.
 * Releasing the drag snaps to the nearest anchor.
 *
 * The caller owns [expanded] and persists it through [onExpandedChange]; this
 * composable keeps no preference of its own, so the anchor survives Activity
 * recreation and process restarts.
 *
 * Two details that keep the flow correct while collapsed:
 * - The content is measured with [Modifier.requiredHeight] at its full expanded
 *   height and merely clipped, so effects and ViewModels inside it (notably the
 *   library scan) keep running normally instead of measuring zero.
 * - Window insets are consumed here, so the hosted screens' own inset padding
 *   becomes a no-op and is not applied twice.
 */
@Composable
fun OnboardingPanel(
    phase: OnboardingPhase,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = MosichTheme.colors
    val density = LocalDensity.current
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(modifier.fillMaxSize()) {
        val headerPx = with(density) { HeaderHeight.toPx() }
        val minContentPx = with(density) { MinContentHeight.toPx() }
        val expandedPx = max(
            with(density) { (maxHeight * ExpandedFraction).toPx() },
            headerPx + minContentPx
        )
        val collapsedPx = headerPx
        val contentHeight = with(density) { (expandedPx - headerPx).toDp() }

        var heightPx by remember {
            mutableFloatStateOf(if (expanded) expandedPx else collapsedPx)
        }
        var dragging by remember { mutableStateOf(false) }
        var settleTick by remember { mutableIntStateOf(0) }

        // Settles towards the active anchor. settleTick forces a re-run when a
        // drag ends on the anchor that was already active.
        LaunchedEffect(expanded, settleTick, expandedPx, collapsedPx) {
            if (dragging) return@LaunchedEffect
            val target = if (expanded) expandedPx else collapsedPx
            if (heightPx == target) return@LaunchedEffect
            animate(
                initialValue = heightPx,
                targetValue = target,
                animationSpec = tween(durationMillis = SettleDurationMs)
            ) { value, _ -> heightPx = value }
        }

        val headerLabel = stringResource(
            if (expanded) R.string.onboarding_panel_collapse
            else R.string.onboarding_panel_expand
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(with(density) { heightPx.toDp() } + navBarInset)
                .background(colors.bg, PanelShape)
                .border(1.dp, colors.border.deco.bg, PanelShape)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = navBarInset)
            ) {
                // Header: drag affordance, tap target and collapsed message.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HeaderHeight)
                        .pointerInput(expanded, expandedPx, collapsedPx) {
                            detectVerticalDragGestures(
                                onDragStart = { dragging = true },
                                onDragEnd = {
                                    dragging = false
                                    val midpoint = (collapsedPx + expandedPx) / 2f
                                    val shouldExpand = heightPx >= midpoint
                                    if (shouldExpand != expanded) {
                                        onExpandedChange(shouldExpand)
                                    }
                                    settleTick++
                                },
                                onDragCancel = {
                                    dragging = false
                                    settleTick++
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    heightPx = (heightPx - dragAmount)
                                        .coerceIn(collapsedPx, expandedPx)
                                }
                            )
                        }
                        .clickable(onClickLabel = headerLabel) {
                            onExpandedChange(!expanded)
                            settleTick++
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.icon.deco.bg)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(collapsedMessageOf(phase)),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }

                // Phase content: always measured at full height, clipped to the
                // space left by the current anchor.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds()
                        .consumeWindowInsets(WindowInsets.safeDrawing)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .requiredHeight(contentHeight)
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

/** Short message shown by the header for the given phase. */
private fun collapsedMessageOf(phase: OnboardingPhase): Int = when (phase) {
    OnboardingPhase.WELCOME -> R.string.onboarding_collapsed_welcome
    OnboardingPhase.PERMISSIONS -> R.string.onboarding_collapsed_permissions
    OnboardingPhase.SCANNING -> R.string.onboarding_collapsed_scanning
}