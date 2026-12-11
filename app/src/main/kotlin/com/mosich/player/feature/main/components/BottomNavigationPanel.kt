package com.mosich.player.feature.main.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.main.NavTab

/** Subtle downward shift applied to the nav panel at full compact phase, in dp. */
private val NavCompactOffset = 12.dp

/**
 * Icon content of the bottom navigation panel.
 *
 * Shape, background color and top border are provided by the unified
 * container in [com.mosich.player.feature.main.MainScreen], so
 * that mini player and nav are the same panel.
 *
 * - Fixed height of 130 dp (includes navigationBars padding).
 * - Crossfade outline/filled + active icon elevation (300 ms).
 * - No ripple.
 *
 * @param selectedTab Currently selected tab.
 * @param onTabSelected Called when a tab is tapped.
 * @param compactPhase Animation phase from 0f (fully visible) to 1f (fully hidden). Drives the
 *   opacity and a subtle downward offset of the navigation panel during the expand transition.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun BottomNavigationPanel(
    selectedTab: NavTab,
    onTabSelected: (NavTab) -> Unit,
    compactPhase: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val verticalOffsetPx = with(density) { (compactPhase * NavCompactOffset.value).dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(130.dp)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .graphicsLayer {
                alpha = 1f - compactPhase
                translationY = verticalOffsetPx
            }
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavTab.entries.forEach { tab ->
                NavIcon(
                    tab = tab,
                    isSelected = selectedTab == tab,
                    onClick = { onTabSelected(tab) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun NavIcon(
    tab: NavTab,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = MosichTheme.colors.icon.active.surface
    val inactiveColor = MosichTheme.colors.icon.inactive.surface
    val interactionSource = remember { MutableInteractionSource() }

    val offsetAnimation by animateDpAsState(
        targetValue = if (isSelected) (-10).dp else 0.dp,
        animationSpec = tween(durationMillis = 300),
        label = "iconElevation"
    )

    val (outlineRes, filledRes) = when (tab) {
        NavTab.HOME -> R.drawable.ic_home_outline to R.drawable.ic_home_filled
        NavTab.TRACKS -> R.drawable.ic_music_note_outline to R.drawable.ic_music_note_filled
        NavTab.ALBUMS -> R.drawable.ic_album_outline to R.drawable.ic_album_filled
        NavTab.ARTISTS -> R.drawable.ic_artist_outline to R.drawable.ic_artist_filled
        NavTab.PLAYLISTS -> R.drawable.ic_playlist_play to R.drawable.ic_playlist_play
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .size(48.dp)
            .offset(y = offsetAnimation)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Crossfade(
            targetState = isSelected,
            animationSpec = tween(durationMillis = 300),
            label = "navIconCrossfade"
        ) { selected ->
            val painter = if (selected) painterResource(filledRes) else painterResource(outlineRes)
            val tint = if (selected) activeColor else inactiveColor

            Icon(
                painter = painter,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}