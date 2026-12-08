package com.mosich.player.feature.tabs.home.components

import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mosich.player.R
import com.mosich.player.core.designsystem.theme.LocalAppFontFamily
import com.mosich.player.core.designsystem.theme.MosichTheme
import com.mosich.player.feature.tabs.home.model.HomeHeroItem
import java.io.File

/** Base darkening of the artwork, folded into the scrim gradient instead of drawn as its own layer. */
private const val HeroDim = 0.36f

/**
 * Horizontal inset of the hero text.
 *
 * Kept equal to the Home sections' start padding so the title, the pill and every section header
 * below line up. It moves with them when the sections are redesigned.
 */
private val HeroContentInset = 24.dp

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

/** How far the pill gives under the finger. */
private const val HeroPillPressScale = 0.96f

private val HeroPillFill = Color.White.copy(alpha = 0.64f)
private val HeroPillContent = Color(0xFF2F2F2F)
private val HeroLabelColor = Color.White.copy(alpha = 0.69f)
private val HeroPlaceholderIconSize = 72.dp

/**
 * One card of the Home hero: artwork filling the whole page, scrims over it, and the label, title
 * and action sitting on the lower start corner.
 *
 * The page fills the pager's viewport; its height belongs to [HomeHeroCarousel]. While the carousel
 * turns, the artwork and the text drift by different amounts inside the pinned page and the wipe
 * takes care of the seam between two cards.
 *
 * The artwork is decoded at the hero's own pixel size, never at the file's full resolution, and on
 * Android 12 and up it is recorded once so the soft bands above and below can replay it without
 * loading or decoding it again. When there is no cover the project's neutral placeholder shows
 * through the scrims, so the page keeps its composition and its text stays readable.
 *
 * Text is white in both themes because it is always laid over black scrims, not over the theme
 * surface. Horizontal placement uses start/end so the block mirrors correctly in Arabic.
 *
 * @param item Card content to render.
 * @param coverFile Artwork already resolved by the caller, or null when the track has none.
 * @param onActionClick Invoked when the pill is pressed.
 * @param pageOffset Signed distance of this page from settled, read at draw time.
 * @param wipeCurve How bowed the wipe's edge is, read at draw time.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun HomeHeroPage(
    item: HomeHeroItem,
    coverFile: File?,
    onActionClick: () -> Unit,
    pageOffset: () -> Float,
    wipeCurve: () -> Float,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val artworkSize = homeHeroArtworkSize()
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val bandsEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val mediaLayer = rememberGraphicsLayer()

    val imageRequest = remember(context, coverFile, artworkSize) {
        coverFile?.let { file -> heroArtworkRequest(context, file, artworkSize) }
    }

    HomeHeroWipe(
        pageOffset = pageOffset,
        curve = wipeCurve,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .heroMediaDrift(pageOffset, sign)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MosichTheme.colors.e1)
                    .then(
                        if (bandsEnabled) {
                            Modifier.drawWithContent {
                                mediaLayer.record { this@drawWithContent.drawContent() }
                                drawLayer(mediaLayer)
                            }
                        } else {
                            Modifier
                        }
                    ),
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

            // Siblings of the recording, never inside it, so a band cannot draw itself.
            if (bandsEnabled) {
                HeroBlurBands(mediaLayer)
            }
        }

        // Per page and under the text: drawn once over the whole pager it would dim the titles too.
        Box(modifier = Modifier.matchParentSize().heroScrims())

        Box(
            modifier = Modifier
                .matchParentSize()
                .heroTextDrift(pageOffset, sign)
        ) {
            HeroTextBlock(
                item = item,
                onActionClick = onActionClick,
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }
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
        configuration.screenWidthDp >= HeroWideWindowWidthDp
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
 * The visible pill is 33dp tall and gives a little under the finger; the press target around it is
 * 48dp and does not move, so the pill stays comfortable to hit without changing where it sits.
 */
@Composable
private fun HeroPill(
    labelRes: Int,
    textStyle: TextStyle,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val pressScale = animateFloatAsState(
        targetValue = if (isPressed) HeroPillPressScale else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "heroPillPress"
    )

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
                .graphicsLayer {
                    val scale = pressScale.value
                    scaleX = scale
                    scaleY = scale
                }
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