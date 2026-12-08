package com.mosich.player.feature.tabs.tracks.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.LocalAppFontFamily
import com.mosich.player.core.designsystem.theme.MosichTheme

/**
 * Title slot metrics mirrored from HomeBrandHeader so the Tracks title lands in exactly the same
 * spot as the Home title that takes over from the isotype. Kept local instead of imported: they
 * belong to the Home feature and this screen must not depend on it.
 */
private val HeaderTopPadding = 14.dp
private val HeaderContentHeight = 40.dp
private val HeaderHorizontalPadding = 24.dp

/** Gap between the bottom of the title slot and the track count. */
private val CountTopPadding = 3.dp

/** Space kept between the header and the first track row. */
private val HeaderBottomPadding = 24.dp

/**
 * Static header of the Tracks tab: screen title plus track count.
 *
 * It does not react to scroll. The title keeps its size, weight and position whether the list is at
 * the top or at the end, and the count stays right below it.
 *
 * **Insets**: the tab draws edge to edge, so this header takes the status bar inset itself. Its
 * title slot reproduces the Home brand header (24dp side padding, 14dp below the status bar, 40dp
 * slot, centered start), which puts both titles at the same height on screen.
 *
 * **Title slot height**: declared as a minimum instead of a fixed height. At the default font scale
 * the slot measures exactly 40dp, same as Home; when the user enlarges the system font it grows
 * with the text instead of clipping it.
 *
 * @param trackCount Number of tracks in the library.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun TracksHeader(
    trackCount: Int,
    modifier: Modifier = Modifier
) {
    val titleColor = MosichTheme.colors.text.primary
    val countColor = MosichTheme.colors.text.secondary

    // Same style the Home brand header gives to its screen title.
    val titleStyle = TextStyle(
        fontFamily = LocalAppFontFamily.current,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.06).em
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = HeaderHorizontalPadding,
                    end = HeaderHorizontalPadding,
                    top = HeaderTopPadding
                )
                .heightIn(min = HeaderContentHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = stringResource(R.string.tracks_screen_placeholder),
                style = titleStyle,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = stringResource(R.string.main_songs_count, trackCount),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = countColor,
            modifier = Modifier
                .padding(
                    start = HeaderHorizontalPadding,
                    end = HeaderHorizontalPadding,
                    top = CountTopPadding
                )
        )

        Spacer(modifier = Modifier.height(HeaderBottomPadding))
    }
}