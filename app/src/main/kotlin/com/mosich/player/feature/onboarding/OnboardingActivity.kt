package com.mosich.player.feature.onboarding

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mosich.player.feature.main.MainActivity
import com.mosich.player.core.datastore.AppPreferences
import com.mosich.player.core.locale.LocaleManager
import com.mosich.player.core.permissions.PermissionHandler
import com.mosich.player.core.designsystem.configureEdgeToEdge
import com.mosich.player.core.designsystem.theme.ThemeMode
import com.mosich.player.core.designsystem.theme.ThemeSwitcherHost
import com.mosich.player.feature.onboarding.components.OnboardingBackdrop
import com.mosich.player.feature.onboarding.state.OnboardingPhase
import kotlinx.coroutines.launch
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Launcher Activity of Mosich.
 *
 * Phases (see [OnboardingPhase]):
 * - WELCOME: introduction, only while setup is not completed.
 * - PERMISSIONS: permissions plus language and theme. Shown when setup is not
 *   completed (after tapping Start), or when setup is completed but a required
 *   permission has been revoked.
 * - SCANNING: MediaStore synchronization with no fixed duration; when it
 *   finishes, MainActivity is started.
 *
 * Layer order (back to front):
 * 1. The animated typography backdrop.
 * 2. The phase content (Welcome / Permissions / Scanning).
 *
 * The backdrop is a SIBLING of the phase content, so swapping phases never
 * rebuilds it and its animation keeps running uninterrupted.
 *
 * Splash handoff:
 * - The system splash is configured via Theme.Splash in resources (bg color
 *   matching the theme's bg token and the matching isotype drawable).
 * - installSplashScreen() keeps the splash visible until the first Compose
 *   frame has been drawn.
 * - setOnExitAnimationListener fades out the splash's iconView and removes
 *   the overlay. Since the backdrop and the Welcome isotype are already
 *   composed underneath, the transition is perceived as a continuous reveal
 *   with no double logo.
 *
 * The phase survives recreate() (for example a language change) through the
 * saved instance state, using stable storage keys.
 *
 * Transitions between phases:
 * - Welcome -> Permissions: slide in from End, outgoing content leaves through
 *   Start, with a simultaneous fade.
 * - Permissions -> Welcome: slide in from Start, outgoing content leaves
 *   through End, with a simultaneous fade.
 * - Any other change (for example Permissions -> Scanning): plain fade.
 *
 * RTL: the current language is passed to ThemeSwitcherHost, which flips the
 * Compose layout direction through LocalLayoutDirection when needed (Arabic).
 * Compatible with API 27-37 without crashes.
 */
@AndroidEntryPoint
class OnboardingActivity : ComponentActivity() {

    // Injected by Hilt during super.onCreate(): do not use it before that.
    @Inject
    lateinit var preferences: AppPreferences

    private var phase by mutableStateOf(OnboardingPhase.WELCOME)
    private var resumeTick by mutableIntStateOf(0)
    private var systemIsDark = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // installSplashScreen() must be called before super.onCreate() so the
        // system can keep the splash visible while the first Compose frame is
        // drawn. The exit listener fades the iconView out and removes the
        // overlay once Compose is ready.
        val splashScreen = installSplashScreen()

        super.onCreate(savedInstanceState)
        configureEdgeToEdge()

        splashScreen.setOnExitAnimationListener { provider ->
            val iconView = provider.iconView
            if (iconView != null) {
                iconView
                    .animate()
                    .alpha(0f)
                    .setDuration(SPLASH_EXIT_DURATION_MS)
                    .withEndAction { provider.remove() }
                    .start()
            } else {
                provider.remove()
            }
        }

        systemIsDark = isSystemDark()
        val initialTheme = preferences.getThemeModeBlocking()
            ?: if (systemIsDark) ThemeMode.DARK else ThemeMode.LIGHT
        val currentLanguage = preferences.getLanguageBlocking()

        phase = savedInstanceState?.getString(KEY_PHASE)
            ?.let { key -> OnboardingPhase.fromStorageKey(key) }
            ?: defaultPhase()

        setContent {
            var theme by remember { mutableStateOf(initialTheme) }
            val scope = rememberCoroutineScope()

            ThemeSwitcherHost(
                currentTheme = theme,
                currentLanguage = currentLanguage,
                systemIsDark = systemIsDark,
                onThemeCommitted = { newTheme ->
                    theme = newTheme
                    scope.launch { preferences.setThemeMode(newTheme) }
                }
            ) {
                Box(Modifier.fillMaxSize()) {
                    // Persistent layer: lives outside AnimatedContent so phase
                    // changes never restart the backdrop animation.
                    OnboardingBackdrop()
                    OnboardingContent()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh the permission state when returning from system dialogs or
        // from external settings screens.
        resumeTick++
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_PHASE, phase.storageKey)
        super.onSaveInstanceState(outState)
    }

    private fun defaultPhase(): OnboardingPhase = when {
        !preferences.isSetupCompletedBlocking() -> OnboardingPhase.WELCOME
        !PermissionHandler.hasRequiredPermissions(this) -> OnboardingPhase.PERMISSIONS
        else -> OnboardingPhase.SCANNING
    }

    private fun isSystemDark(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    @Composable
    private fun OnboardingContent() {
        val scope = rememberCoroutineScope()

        AnimatedContent(
            targetState = phase,
            transitionSpec = {
                val durationMillis = 320
                when {
                    // Welcome -> Permissions: slide in from End.
                    initialState == OnboardingPhase.WELCOME &&
                        targetState == OnboardingPhase.PERMISSIONS ->
                        (slideInHorizontally(
                            initialOffsetX = { fullWidth -> fullWidth },
                            animationSpec = tween(durationMillis)
                        ) + fadeIn(animationSpec = tween(durationMillis)))
                            .togetherWith(
                                slideOutHorizontally(
                                    targetOffsetX = { fullWidth -> -fullWidth },
                                    animationSpec = tween(durationMillis)
                                ) + fadeOut(animationSpec = tween(durationMillis))
                            )
                    // Permissions -> Welcome: slide in from Start.
                    initialState == OnboardingPhase.PERMISSIONS &&
                        targetState == OnboardingPhase.WELCOME ->
                        (slideInHorizontally(
                            initialOffsetX = { fullWidth -> -fullWidth },
                            animationSpec = tween(durationMillis)
                        ) + fadeIn(animationSpec = tween(durationMillis)))
                            .togetherWith(
                                slideOutHorizontally(
                                    targetOffsetX = { fullWidth -> fullWidth },
                                    animationSpec = tween(durationMillis)
                                ) + fadeOut(animationSpec = tween(durationMillis))
                            )
                    // Any other change: plain fade.
                    else ->
                        fadeIn(animationSpec = tween(durationMillis))
                            .togetherWith(fadeOut(animationSpec = tween(durationMillis)))
                }
            },
            label = "onboardingPhaseTransition"
        ) { currentPhase ->
            when (currentPhase) {
                OnboardingPhase.WELCOME -> WelcomeScreen(
                    onStart = { phase = OnboardingPhase.PERMISSIONS }
                )

                OnboardingPhase.PERMISSIONS -> SetupScreen(
                    resumeTick = resumeTick,
                    onBack = {
                        if (preferences.isSetupCompletedBlocking()) {
                            finish()
                        } else {
                            phase = OnboardingPhase.WELCOME
                        }
                    },
                    onFinish = {
                        scope.launch { preferences.setSetupCompleted(true) }
                        phase = OnboardingPhase.SCANNING
                    }
                )

                OnboardingPhase.SCANNING -> LoadingScreen(
                    onReady = {
                        // Active handoff: once the library has finished loading
                        // and the text has finished typing, MainActivity is
                        // started and OnboardingActivity is closed.
                        if (ENABLE_MAIN_ACTIVITY_TRANSITION) {
                            startActivity(
                                Intent(this@OnboardingActivity, MainActivity::class.java)
                            )
                            finish()
                        }
                    }
                )
            }
        }
    }

    companion object {
        private const val KEY_PHASE = "splash_phase"

        /**
         * Duration of the splash iconView fade-out when the system dismisses
         * the splash. Long enough to feel smooth, short enough to not delay
         * the first real interaction with the Welcome screen.
         */
        private const val SPLASH_EXIT_DURATION_MS = 260L

        /**
         * Controls whether OnboardingActivity hands off to MainActivity when the
         * SCANNING phase finishes (library loaded plus text finished).
         * Set to `true` for the normal application flow.
         * Set to `false` while designing the loading screen so it can be
         * inspected without the app jumping to MainActivity.
         */
        private const val ENABLE_MAIN_ACTIVITY_TRANSITION = true
    }
}