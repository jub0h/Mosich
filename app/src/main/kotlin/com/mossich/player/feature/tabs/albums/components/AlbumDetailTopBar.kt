package com.mossich.player.feature.tabs.albums.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mossich.player.R
/**
 * Top bar of the album detail screen.
 *
 * ## Composition
 * - "Back" button on the left with the `ic_arrow_back_ios` icon
 *   (42×42dp, 22dp icon). Uses `MossichTheme.colors.icon.active` for
 *   maximum functional contrast.
 * - "ALBUM" breadcrumb horizontally centered (12sp, uppercase,
 *   weight 800, letter-spacing 0.16sp). Uses
 *   `MossichTheme.colors.text.secondary`.
 * - Symmetric right space matching the button (42dp) to center the text.
 *
 * ## No background or ripple
 * The button is flat (icon only over a transparent background). Opacity
 * feedback when pressed via the standard `IconButton`.
 *
 * @param onBack Callback invoked when the back button is tapped.
 * @param modifier External modifier.
 */
@Composable
fun AlbumDetailTopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconColor = MossichTheme.colors.icon.active.bg
    val breadcrumbColor = MossichTheme.colors.text.secondary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Back button (left)
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(42.dp)
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_arrow_back_ios),
                contentDescription = stringResource(R.string.album_detail_cd_back),
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )
        }

        // Centered breadcrumb
        Text(
            text = stringResource(R.string.album_detail_breadcrumb),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                letterSpacing = 0.16.sp
            ),
            fontWeight = FontWeight.ExtraBold,
            color = breadcrumbColor
        )

        // Symmetric right space (to center the breadcrumb)
        androidx.compose.foundation.layout.Spacer(
            modifier = Modifier.size(42.dp)
        )
    }
}