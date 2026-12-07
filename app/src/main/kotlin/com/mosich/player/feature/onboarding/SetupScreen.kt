package com.mosich.player.feature.onboarding

import com.mosich.player.core.designsystem.theme.MosichTheme
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mosich.player.R
import com.mosich.player.core.locale.LocaleManager
import com.mosich.player.core.permissions.PermissionHandler
import com.mosich.player.feature.onboarding.components.CapsuleButton
import com.mosich.player.feature.onboarding.components.PermissionState
import com.mosich.player.feature.onboarding.components.SetupCard
import com.mosich.player.core.designsystem.theme.ThemeToggleButton
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel

/** Available languages with their localized name resource. */
private val languageEntries: List<Pair<String, Int>> = listOf(
    LocaleManager.LANGUAGE_ES to R.string.language_es,
    LocaleManager.LANGUAGE_EN to R.string.language_en,
    LocaleManager.LANGUAGE_AR to R.string.language_ar
)

/** Specification of a permission card within the panel. */
private class PermissionCardSpec(
    @param:DrawableRes val icon: Int,
    val title: String,
    val body: String,
    val permissionState: PermissionState,
    val onClick: () -> Unit
)

/** Spacing between cards of the same panel. */
private val panelCardSpacing = 3.dp

/**
 * Scroll distance (in dp) over which the top icons (arrow and moon)
 * fade out completely when scrolling content up.
 */
private val iconFadeDistance = 80.dp

/**
 * Height (in dp) of the top fade gradient that prevents content from
 * being cut off abruptly against the status bar.
 */
private val topFadeHeight = 50.dp

/**
 * Spacing (in dp) between the last language card and the "Finish"
 * button, now integrated at the end of the scroll instead of floating.
 */
private val finishButtonSpacing = 7.dp

/**
 * Duration (in ms) of the "Finish" button entrance animation.
 */
private const val finishButtonAnimDuration = 300

/**
 * Initial setup screen of the onboarding.
 *
 * - Permission cards according to API level (see [PermissionHandler]),
 *   grouped in a joined panel: the first rounds top, the last rounds
 *   bottom and the intermediate ones go straight, separated 3dp.
 *   Each card shows a status icon: red X (DENIED) or green check
 *   (GRANTED) with smooth transition (Crossfade).
 * - Android 13+ notice only on API 33+, as an independent card.
 * - Top-left: back arrow to welcome.
 * - Top-right: theme change button. Both icons share the same top
 *   padding to be aligned on the same horizontal line and fade
 *   smoothly when scrolling content up. They only respond to clicks
 *   when fully visible (alpha = 1); while fading they are disabled.
 * - Top fade gradient that prevents content from being cut off
 *   abruptly when reaching the status bar.
 * - Language section below permissions, also in joined panel; each
 *   card shows the globe icon with the colors of the active theme.
 *   When choosing one it is saved and the Activity is recreated to
 *   apply it.
 * - "Finish" appears at the end of the scroll, 7dp below the last
 *   language card, only when mandatory permissions are granted, with
 *   fade + vertical slide animation.
 * - Scroll position is preserved when changing language (recreate)
 *   via rememberSaveable with ScrollState.Saver, preventing content
 *   from jumping to the first title after the change.
 *
 * Background: this screen is TRANSPARENT. The animated typography backdrop is
 * drawn once by OnboardingActivity behind every phase. Only the top fade
 * gradient paints the background color, so scrolled content dissolves instead
 * of being cut abruptly.
 *
 * Section titles and the shield icon use text.primary of the active theme.
 * Subtitles and card bodies use the secondary text token. The "Finish" capsule
 * adapts to the theme via the colorScheme semantic slots, so this screen does
 * not need to receive the active theme as a parameter.
 */
@Composable
fun SetupScreen(
    resumeTick: Int,
    onBack: () -> Unit,
    onFinish: () -> Unit,
    viewModel: SetupViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var refresh by remember { mutableIntStateOf(0) }

    val audioGranted = remember(refresh, resumeTick) {
        PermissionHandler.hasAudioPermission(context)
    }
    val notificationPermission = PermissionHandler.notificationPermission()
    val notificationGranted = remember(refresh, resumeTick) {
        notificationPermission == null ||
            PermissionHandler.hasPermission(context, notificationPermission)
    }
    val bluetoothPermission = PermissionHandler.bluetoothPermission()
    val bluetoothGranted = remember(refresh, resumeTick) {
        bluetoothPermission == null ||
            PermissionHandler.hasPermission(context, bluetoothPermission)
    }
    val batteryIgnored = remember(refresh, resumeTick) {
        PermissionHandler.isBatteryOptimizationIgnored(context)
    }
    val requiredGranted = audioGranted && notificationGranted

    val currentLanguage = remember { viewModel.currentLanguage() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refresh++ }

    val batteryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { refresh++ }

    // Permission panel: only includes the cards that exist according to the SDK.
    // Each card has a permissionState: GRANTED or DENIED.
    val permissionCards = buildList {
        add(
            PermissionCardSpec(
                icon = R.drawable.ic_music_note_filled,
                title = stringResource(R.string.permission_library_title),
                body = stringResource(R.string.permission_library_body),
                permissionState = if (audioGranted) PermissionState.GRANTED else PermissionState.DENIED,
                onClick = {
                    permissionLauncher.launch(
                        arrayOf(PermissionHandler.audioPermission())
                    )
                }
            )
        )
        if (bluetoothPermission != null) {
            add(
                PermissionCardSpec(
                    icon = R.drawable.ic_bluetooth,
                    title = stringResource(R.string.permission_bluetooth_title),
                    body = stringResource(R.string.permission_bluetooth_body),
                    permissionState = if (bluetoothGranted) PermissionState.GRANTED else PermissionState.DENIED,
                    onClick = {
                        permissionLauncher.launch(arrayOf(bluetoothPermission))
                    }
                )
            )
        }
        if (notificationPermission != null) {
            add(
                PermissionCardSpec(
                    icon = R.drawable.ic_notifications_filled,
                    title = stringResource(R.string.permission_notifications_title),
                    body = stringResource(R.string.permission_notifications_body),
                    permissionState = if (notificationGranted) PermissionState.GRANTED else PermissionState.DENIED,
                    onClick = {
                        permissionLauncher.launch(arrayOf(notificationPermission))
                    }
                )
            )
        }
        add(
            PermissionCardSpec(
                icon = R.drawable.ic_battery_full,
                title = stringResource(R.string.permission_battery_title),
                body = stringResource(R.string.permission_battery_body),
                permissionState = if (batteryIgnored) PermissionState.GRANTED else PermissionState.DENIED,
                onClick = {
                    batteryLauncher.launch(
                        PermissionHandler.batteryOptimizationIntent(context)
                    )
                }
            )
        )
    }

    BackHandler(onBack = onBack)

    // rememberSaveable with ScrollState.Saver preserves the scroll position
    // across the Activity recreate() when changing language.
    val scrollState = rememberSaveable(saver = ScrollState.Saver) {
        ScrollState(0)
    }
    val fadeDistancePx = with(density) { iconFadeDistance.toPx() }
    val iconAlpha = if (fadeDistancePx <= 0f) {
        1f
    } else {
        (1f - (scrollState.value / fadeDistancePx)).coerceIn(0f, 1f)
    }
    val iconsEnabled = iconAlpha >= 1f

    val backgroundColor = MosichTheme.colors.bg
    val topFadeBrush = remember(backgroundColor) {
        Brush.verticalGradient(
            colors = listOf(backgroundColor, Color.Transparent),
            startY = 0f
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Layer 1: scrollable content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp)
                .padding(top = 72.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_security),
                contentDescription = null,
                tint = MosichTheme.colors.icon.active.bg,
                modifier = Modifier.size(48.dp)
            )

            Spacer(Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.permissions_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MosichTheme.colors.text.primary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.permissions_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MosichTheme.colors.text.secondary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            if (PermissionHandler.showsAndroid13Notice()) {
                SetupCard(
                    icon = R.drawable.ic_info_filled,
                    title = stringResource(R.string.android13_notice_title),
                    body = stringResource(R.string.android13_notice_body)
                )
                Spacer(Modifier.height(16.dp))
            }

            permissionCards.forEachIndexed { index, spec ->
                SetupCard(
                    icon = spec.icon,
                    title = spec.title,
                    body = spec.body,
                    permissionState = spec.permissionState,
                    roundTop = index == 0,
                    roundBottom = index == permissionCards.lastIndex,
                    onClick = spec.onClick
                )
                if (index < permissionCards.lastIndex) {
                    Spacer(Modifier.height(panelCardSpacing))
                }
            }

            Spacer(Modifier.height(32.dp))

            Text(
                text = stringResource(R.string.choose_language_title),
                style = MaterialTheme.typography.titleLarge,
                color = MosichTheme.colors.text.primary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )

            Spacer(Modifier.height(16.dp))

            // Language cards with globe icon
            languageEntries.forEachIndexed { index, (code, nameRes) ->
                SetupCard(
                    icon = R.drawable.ic_language,
                    title = stringResource(nameRes),
                    selected = code == currentLanguage,
                    roundTop = index == 0,
                    roundBottom = index == languageEntries.lastIndex,
                    onClick = {
                        if (code != currentLanguage) {
                            scope.launch {
                                viewModel.setLanguage(code)
                                (context as? ComponentActivity)?.recreate()
                            }
                        }
                    }
                )
                if (index < languageEntries.lastIndex) {
                    Spacer(Modifier.height(panelCardSpacing))
                }
            }

            // "Finish" button integrated at the end of the scroll, 7dp below
            // the last language card. Appears with fade + vertical slide
            // animation when mandatory permissions are granted, avoiding an
            // abrupt appearance.
            AnimatedVisibility(
                visible = requiredGranted,
                enter = fadeIn(
                    animationSpec = tween(durationMillis = finishButtonAnimDuration)
                ) + slideInVertically(
                    animationSpec = tween(durationMillis = finishButtonAnimDuration),
                    initialOffsetY = { it / 2 }
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Spacer(Modifier.height(finishButtonSpacing))
                    CapsuleButton(
                        text = stringResource(R.string.finish_button),
                        onClick = onFinish
                    )
                }
            }
        }

        // Layer 2: top fade (above content, below icons)
        Box(
            Modifier
                .fillMaxWidth()
                .height(topFadeHeight)
                .background(topFadeBrush)
        )

        // Layer 3: fixed icons with dynamic fade, only enabled when alpha = 1
        IconButton(
            onClick = onBack,
            enabled = iconsEnabled,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 8.dp, start = 8.dp)
                .alpha(iconAlpha)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back_ios),
                contentDescription = stringResource(R.string.back_button),
                tint = MosichTheme.colors.icon.inactive.bg
            )
        }

        ThemeToggleButton(
            enabled = iconsEnabled,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 8.dp)
                .alpha(iconAlpha)
        )
    }
}