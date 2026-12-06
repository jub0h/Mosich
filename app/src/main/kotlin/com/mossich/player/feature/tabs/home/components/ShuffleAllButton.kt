package com.mossich.player.feature.tabs.home.components

import com.mossich.player.core.designsystem.theme.MossichTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mossich.player.R
/**
 * Large "Shuffle all" button with a circular shuffle icon and a library
 * song counter.
 *
 * @param countText Formatted count text (e.g. "1,248 songs").
 * @param titleText Button title.
 * @param onClick Callback when the button is tapped.
 */
@Composable
fun ShuffleAllButton(
    countText: String,
    titleText: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val surfaceL1 = MossichTheme.colors.surface
    val surfaceL2 = MossichTheme.colors.e1
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary
    val functionalIconColor = MossichTheme.colors.icon.active.surface

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(surfaceL1)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Circular shuffle icon
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(surfaceL2),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_shuffle),
                contentDescription = null,
                tint = functionalIconColor,
                modifier = Modifier.size(17.dp)
            )
        }

        // Text
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.bodyMedium,
                color = titleColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = countText,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}