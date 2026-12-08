package com.mosich.player.feature.tabs.tracks.components

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.core.designsystem.theme.screenTitle

/**
 * Height of the expanded header (title + count + spacing).
 * Matches the original layout: 51dp top padding + title + 8dp + count + 24dp bottom.
 */
private val HeaderExpandedHeight = 130.dp

/** Height of the compact header when scrolled. */
private val HeaderCompactHeight = 56.dp

/** Scroll progress threshold to start the compact transformation. */
private const val CompactThreshold = 0.5f

/** Blur radius for the compact header background (API 31+). */
private val CompactBlurRadius = 5.dp

/**
 * Tracks screen header that transforms from expanded (title + count) to compact (just title)
 * as the user scrolls.
 *
 * The transformation is driven by [scrollProgress] (0 to 1):
 * - 0 to 0.5: expanded layout, no blur
 * - 0.5 to 1: compact layout with blur background, title fades in from the count
 *
 * The blur is only applied on API 31+ where it is supported. On older versions the compact
 * header has no blur effect.
 *
 * @param trackCount Number of tracks in the library.
 * @param scrollProgress How far the header has scrolled, from 0 to 1, read at call time.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun TracksHeader(
    trackCount: Int,
    scrollProgress: () -> Float,
    modifier: Modifier = Modifier
) {
    val titleColor = MosichTheme.colors.text.primary
    val countColor = MosichTheme.colors.text.secondary
    val backgroundColor = MosichTheme.colors.bg
    val blurRadiusPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        with(LocalDensity.current) { CompactBlurRadius.toPx() }
    } else {
        0f
    }

    // Animate the transformation based on scroll progress
    val compactProgress by animateFloatAsState(
        targetValue = if (scrollProgress() > CompactThreshold) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "headerCompact"
    )

    val headerHeight = HeaderExpandedHeight * (1f - compactProgress) + HeaderCompactHeight * compactProgress

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeight)
            .graphicsLayer {
                if (blurRadiusPx > 0f && compactProgress > 0.01f) {
                    renderEffect = BlurEffect(
                        radiusX = blurRadiusPx * compactProgress,
                        radiusY = blurRadiusPx * compactProgress,
                        edgeTreatment = TileMode.Clamp
                    )
                }
            }
            .drawBehind {
                if (compactProgress > 0.01f) {
                    drawRect(
                        color = backgroundColor.copy(alpha = compactProgress * 0.85f),
                        size = size
                    )
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 24.dp,
                    end = 15.dp,
                    top = 51.dp * (1f - compactProgress) + 14.dp * compactProgress,
                    bottom = 24.dp * (1f - compactProgress) + 14.dp * compactProgress
                )
        ) {
            // Title: always visible, but changes size
            Text(
                text = stringResource(R.string.tracks_screen_placeholder),
                style = screenTitle(),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    val scale = 1f - 0.25f * compactProgress
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                }
            )

            // Count: fades out as the header compacts
            if (compactProgress < 0.99f) {
                Text(
                    text = stringResource(R.string.main_songs_count, trackCount),
                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                    color = countColor,
                    modifier = Modifier
                        .padding(top = 8.dp * (1f - compactProgress))
                        .graphicsLayer {
                            alpha = 1f - compactProgress
                        }
                )
            }
        }
    }
}