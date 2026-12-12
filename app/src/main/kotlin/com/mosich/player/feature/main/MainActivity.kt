package com.mosich.player.feature.main

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.mosich.player.core.data.repository.AudioRepository
import com.mosich.player.core.datastore.AppPreferences
import com.mosich.player.core.designsystem.configureEdgeToEdge
import com.mosich.player.core.designsystem.theme.MosichAppHost
import com.mosich.player.core.designsystem.theme.ThemeMode
import com.mosich.player.core.locale.LocaleManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Main activity of Mosich.
 *
 * Entry point and bridge between Android and the Compose UI. The logic of
 * each feature lives in its own files.
 *
 * Appearance:
 * - The theme is resolved before setContent so the first Compose frame already
 *   uses the right palette: the stored selection, or Dark/Light following the
 *   system setting when the user has not confirmed a theme yet.
 *
 * Scan lifecycle:
 * - onStart(): registers the ContentObserver to detect changes in real time
 *   and launches an incremental scan **with throttling** (30s) to avoid
 *   frequent re-scans when the user switches quickly between apps.
 * - onStop(): unregisters the ContentObserver.
 *
 * RTL: the current language is passed to MosichAppHost, which flips the
 * Compose layout direction through LocalLayoutDirection when needed
 * (for example Arabic). Compatible with API 27-37 without crashes.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Injected by Hilt during super.onCreate(): do not use them before that.
    @Inject
    lateinit var audioRepository: AudioRepository

    @Inject
    lateinit var preferences: AppPreferences

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureEdgeToEdge()

        val systemIsDark = isSystemDark()
        val initialTheme = preferences.getThemeModeBlocking()
            ?: if (systemIsDark) ThemeMode.DARK else ThemeMode.LIGHT
        val currentLanguage = preferences.getLanguageBlocking()

        setContent {
            MosichAppHost(
                currentLanguage = currentLanguage,
                currentTheme = initialTheme
            ) {
                MainScreen()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Register the observer to detect changes in real time (no throttling:
        // the observer applies its own 1.5s debounce).
        audioRepository.registerContentObserver()

        // Incremental scan with 30s throttling when returning to the foreground.
        // Avoids frequent re-scans when the user switches quickly between apps.
        // If the user added music while the app was open, the ContentObserver
        // detects it immediately (incrementalScan without throttling).
        lifecycleScope.launch {
            audioRepository.incrementalScanIfDue()
        }
    }

    override fun onStop() {
        super.onStop()
        // Unregister the observer when the app goes to the background.
        audioRepository.unregisterContentObserver()
    }

    private fun isSystemDark(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
}