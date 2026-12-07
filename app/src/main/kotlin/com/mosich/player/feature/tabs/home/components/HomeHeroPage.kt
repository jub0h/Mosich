package com.mosich.player.feature.tabs.home.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.LocalAppFontFamily
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.tabs.home.model.HomeHeroItem
import java.io.File

/** Share of the available screen height the hero takes on a phone. */
private const val HeroHeightFraction = 0.6f

/** On its side the hero is nearly the whole screen, leaving only the first rows below it. */
private const val LandscapeHeroHeightFraction = 0.86f

/** Width from which a window counts as wide enough for the landscape treatment. */
private const val WideWindowWidthDp = 600

/** Base darkening of the artwork, folded into the scrim gradient instead of drawn as its own layer. */
private const val HeroDim = 0.36f

private val HeroContentInset = 36.dp
private val HeroTextBottom = 64.dp
private val LandscapeHeroTextBottom = 46.dp
private val HeroTitlePillGap = 11.dp
private val HeroPillHeight = 33.dp
private val HeroPillTouchHeight = 48.dp

/**
 * Half of the extra touch height. The pill is drawn at [HeroPillHeight] but pressed on a
 * [HeroPillTouchHeight] box, so the spacing around it is reduced by this amount to keep the pill
 * exactly where the reference design places it.
 */
private val HeroPillTouchBleed = (HeroPillTouchHeight - HeroPillHeight) / 2f

private val HeroPillFill = Color.White.copy(alpha = 0.64f)
private val HeroPillContent = Color(0xFF2F2F2F)
private val HeroLabelColor = Color.White.copy(alpha = 0.69f)
private val HeroPlaceholderIconSize = 72.dp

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
        configuration.screenWidthDp >= WideWindowWidthDp
    val fraction = if (wideLandscape) LandscapeHeroHeightFraction else HeroHeightFraction
    return configuration.screenHeightDp.dp * fraction
}

/**
 * One card of the Home hero: artwork filling the whole area, scrims over it, and the label, title
 * and action sitting on the lower start corner.
 *
 * The artwork is decoded at the hero's own pixel size, never at the file's full resolution. When
 * there is no cover the project's neutral placeholder shows through the scrims, so the page keeps
 * its composition and its text stays readable.
 *
 * Text is white in both themes because it is always laid over black scrims, not over the theme
 * surface. Horizontal placement uses start/end so the block mirrors correctly in Arabic.
 *
 * @param item Card content to render.
 * @param coverFile Artwork already resolved by the caller, or null when the track has none.
 * @param onActionClick Invoked when the pill is pressed.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun HomeHeroPage(
    item: HomeHeroItem,
    coverFile: File?,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val heroHeight = homeHeroHeight()
    val widthPx = with(LocalDensity.current) { configuration.screenWidthDp.dp.roundToPx() }
    val heightPx = with(LocalDensity.current) { heroHeight.roundToPx() }

    val imageRequest = remember(context, coverFile, widthPx, heightPx) {
        coverFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .size(Size(widthPx, heightPx))
                .build()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MosichTheme.colors.e1),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_music_note_filled),
                contentDescription = null,
                tint = MosichTheme.colors.icon.deco.e1,
                modifier = Modifier.size(HeroPlaceholderIconSize)
            )
            if (imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    // The title is already on screen, so the artwork is decorative here.
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(modifier = Modifier.matchParentSize().heroScrims())

        HeroTextBlock(
            item = item,
            onActionClick = onActionClick,
            modifier = Modifier.align(Alignment.BottomStart)
        )
    }
}

/**
 * The reference scrim curve, as one gradient.
 *
 * Black at `a` over black at `b` is black at `1 - (1 - a)(1 - b)`, which is linear in each, so the
 * base dim can be folded into the gradient stops: one pass over the artwork instead of three.
 * The middle of the hero stays clear while both ends go dark enough to hold the top controls and
 * the text block.
 */
private fun Modifier.heroScrims(): Modifier = drawWithCache {
    val topEnd = 0.463f
    val bottomStart = 0.533f
    val bottomEnd = 0.989f
    val scrim = Brush.verticalGradient(
        0f to scrimBlack(0.86f),
        0.475f * topEnd to scrimBlack(0.59f),
        topEnd to scrimBlack(0f),
        bottomStart to scrimBlack(0f),
        bottomStart + 0.457f * (bottomEnd - bottomStart) to scrimBlack(0.59f),
        bottomEnd to scrimBlack(1f),
        1f to scrimBlack(1f),
        startY = 0f,
        endY = size.height
    )
    onDrawBehind { drawRect(scrim) }
}

/** Black at [gradient] composited over the base [HeroDim]. */
private fun scrimBlack(gradient: Float): Color =
    Color.Black.copy(alpha = 1f - (1f - HeroDim) * (1f - gradient))

@Composable
private fun HeroTextBlock(
    item: HomeHeroItem,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fontFamily = LocalAppFontFamily.current
    val configuration = LocalConfiguration.current
    val wideLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
        configuration.screenWidthDp >= WideWindowWidthDp
    val bottom = if (wideLandscape) LandscapeHeroTextBottom else HeroTextBottom

    val labelStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.06).em
    )
    val titleStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.06).em
    )

    val subtitle = item.subtitle
    val title = if (subtitle.isNullOrBlank()) {
        item.title
    } else {
        stringResource(R.string.home_hero_title_format, item.title, subtitle)
    }

    Column(
        modifier = modifier.padding(
            start = HeroContentInset,
            end = HeroContentInset,
            bottom = bottom - HeroPillTouchBleed
        )
    ) {
        Text(
            text = stringResource(item.labelRes),
            style = labelStyle,
            color = HeroLabelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = title,
            style = titleStyle,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(HeroTitlePillGap - HeroPillTouchBleed))
        HeroPill(
            labelRes = item.actionRes,
            textStyle = labelStyle,
            onClick = onActionClick
        )
    }
}

/**
 * Light pill with a dark glyph and label.
 *
 * The visible pill is 33dp tall; the press target around it is 48dp so it stays comfortable to hit
 * without changing where the pill sits.
 */
@Composable
private fun HeroPill(
    labelRes: Int,
    textStyle: TextStyle,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .height(HeroPillTouchHeight)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .height(HeroPillHeight)
                .clip(RoundedCornerShape(percent = 50))
                .background(HeroPillFill)
                .padding(start = 21.dp, end = 17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_play_arrow_filled),
                contentDescription = null,
                tint = HeroPillContent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = stringResource(labelRes),
                style = textStyle,
                color = HeroPillContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}