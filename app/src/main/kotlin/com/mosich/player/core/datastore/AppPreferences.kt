package com.mosich.player.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mosich.player.core.designsystem.theme.ThemeMode
import com.mosich.player.core.playback.AudioProcessingEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import com.mosich.player.core.locale.LocaleManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-wide preferences DataStore instance.
 */
private val Context.twedMusicDataStore by preferencesDataStore(name = "twedmusic_prefs")

/**
 * Preferences persistence backed by Preferences DataStore.
 *
 * Stores:
 * - Whether the initial setup (Splash) was completed.
 * - The theme confirmed by the user.
 * - The language chosen by the user.
 * - The timestamp (epoch seconds) of the last MediaStore scan, used by the
 *   incremental scan mechanism.
 * - The playback audio-processing settings (tempo, pitch, vinyl mode, engine).
 * - The onboarding panel anchor (expanded or collapsed).
 *
 * Exposes reactive Flows for Compose and suspend setters. Blocking reads exist
 * only for Activity startup (attachBaseContext / onCreate), where the value is
 * needed before the first frame is drawn.
 */
@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {

    /** True when the user completed the initial Splash setup. */
    val setupCompleted: Flow<Boolean> =
        context.twedMusicDataStore.data.map { prefs ->
            prefs[KEY_SETUP_COMPLETED] ?: false
        }

    /** Theme confirmed by the user; null when not chosen yet. */
    val themeMode: Flow<ThemeMode?> =
        context.twedMusicDataStore.data.map { prefs ->
            prefs[KEY_THEME_MODE]?.let { name ->
                runCatching { ThemeMode.valueOf(name) }.getOrNull()
            }
        }

    /** Resolved language code (Spanish by default). */
    val language: Flow<String> =
        context.twedMusicDataStore.data.map { prefs ->
            LocaleManager.resolveLanguage(prefs[KEY_LANGUAGE])
        }

    /**
     * Timestamp (epoch seconds) of the last MediaStore scan; null when no full
     * scan has run yet. Consumed by the incremental scan (DATE_ADDED > timestamp).
     */
    val lastScanSeconds: Flow<Long?> =
        context.twedMusicDataStore.data.map { prefs ->
            prefs[KEY_LAST_SCAN_SECONDS]
        }

    /**
     * Playback tempo as a speed factor (1.0 = original speed).
     *
     * The engine clamps the value to its supported range; the stored value is
     * kept as written so the UI can round-trip its own selection.
     */
    val playbackTempo: Flow<Double> =
        context.twedMusicDataStore.data.map { prefs ->
            prefs[KEY_PLAYBACK_TEMPO] ?: 1.0
        }

    /**
     * Independent pitch shift in semitones (0.0 = original pitch).
     *
     * One octave equals 12 semitones. Ignored while [vinylMode] is enabled, but
     * preserved so it can be restored when vinyl mode is turned off.
     */
    val playbackPitchSemitones: Flow<Double> =
        context.twedMusicDataStore.data.map { prefs ->
            prefs[KEY_PLAYBACK_PITCH_SEMITONES] ?: 0.0
        }

    /**
     * Vinyl-style mode: pitch follows playback speed instead of being preserved.
     *
     * When enabled, pitch correction is disabled and the independent pitch
     * control has no effect.
     */
    val vinylMode: Flow<Boolean> =
        context.twedMusicDataStore.data.map { prefs ->
            prefs[KEY_VINYL_MODE] ?: false
        }

    /**
     * Selected audio-processing engine (scaletempo2 by default).
     *
     * The player adapter resolves availability at runtime and falls back to
     * scaletempo2 when the native build lacks Rubber Band; the stored selection
     * is preserved so it takes effect again once available.
     */
    val playbackEngine: Flow<AudioProcessingEngine> =
        context.twedMusicDataStore.data.map { prefs ->
            AudioProcessingEngine.fromStorageKey(prefs[KEY_PLAYBACK_ENGINE])
        }

    /**
     * Whether the onboarding panel is expanded (true) or collapsed (false).
     *
     * This is the panel ANCHOR, deliberately separate from the onboarding
     * content phase: the user can collapse or expand the panel in any phase,
     * and the choice survives phase changes, Activity recreation and process
     * restarts. Absent value means expanded, so a first install always opens
     * the panel at its full height.
     */
    val onboardingSheetExpanded: Flow<Boolean> =
        context.twedMusicDataStore.data.map { prefs ->
            prefs[KEY_ONBOARDING_SHEET_EXPANDED] ?: true
        }

    suspend fun setSetupCompleted(completed: Boolean) {
        context.twedMusicDataStore.edit { prefs ->
            prefs[KEY_SETUP_COMPLETED] = completed
        }
    }

    suspend fun setThemeMode(mode: ThemeMode?) {
        context.twedMusicDataStore.edit { prefs ->
            if (mode == null) {
                prefs.remove(KEY_THEME_MODE)
            } else {
                prefs[KEY_THEME_MODE] = mode.name
            }
        }
    }

    suspend fun setLanguage(code: String) {
        context.twedMusicDataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = code
        }
    }

    /**
     * Stores the moment of the last scan. Called when a full scan finishes and
     * after every incremental scan.
     */
    suspend fun setLastScanSeconds(seconds: Long) {
        context.twedMusicDataStore.edit { prefs ->
            prefs[KEY_LAST_SCAN_SECONDS] = seconds
        }
    }

    /** Stores the playback tempo factor. */
    suspend fun setPlaybackTempo(tempo: Double) {
        context.twedMusicDataStore.edit { prefs ->
            prefs[KEY_PLAYBACK_TEMPO] = tempo
        }
    }

    /** Stores the independent pitch shift in semitones. */
    suspend fun setPlaybackPitchSemitones(semitones: Double) {
        context.twedMusicDataStore.edit { prefs ->
            prefs[KEY_PLAYBACK_PITCH_SEMITONES] = semitones
        }
    }

    /** Stores whether vinyl-style mode is enabled. */
    suspend fun setVinylMode(enabled: Boolean) {
        context.twedMusicDataStore.edit { prefs ->
            prefs[KEY_VINYL_MODE] = enabled
        }
    }

    /** Stores the selected audio-processing engine. */
    suspend fun setPlaybackEngine(engine: AudioProcessingEngine) {
        context.twedMusicDataStore.edit { prefs ->
            prefs[KEY_PLAYBACK_ENGINE] = engine.storageKey
        }
    }

    /** Stores the onboarding panel anchor (true = expanded, false = collapsed). */
    suspend fun setOnboardingSheetExpanded(expanded: Boolean) {
        context.twedMusicDataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_SHEET_EXPANDED] = expanded
        }
    }

    // ===== Blocking reads, ONLY for Activity startup =====

    fun isSetupCompletedBlocking(): Boolean =
        runBlocking { setupCompleted.first() }

    fun getThemeModeBlocking(): ThemeMode? =
        runBlocking { themeMode.first() }

    fun getLanguageBlocking(): String =
        runBlocking { language.first() }

    /**
     * Onboarding panel anchor for the first frame, so the panel is laid out at
     * its persisted height instead of animating from a wrong initial anchor.
     */
    fun isOnboardingSheetExpandedBlocking(): Boolean =
        runBlocking { onboardingSheetExpanded.first() }

    companion object {
        private val KEY_SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_LAST_SCAN_SECONDS = longPreferencesKey("last_scan_seconds")
        private val KEY_PLAYBACK_TEMPO = doublePreferencesKey("playback_tempo")
        private val KEY_PLAYBACK_PITCH_SEMITONES = doublePreferencesKey("playback_pitch_semitones")
        private val KEY_VINYL_MODE = booleanPreferencesKey("vinyl_mode")
        private val KEY_PLAYBACK_ENGINE = stringPreferencesKey("playback_engine")
        private val KEY_ONBOARDING_SHEET_EXPANDED =
            booleanPreferencesKey("onboarding_sheet_expanded")
    }
}