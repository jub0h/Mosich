package com.mossich.player.feature.playback.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mossich.player.core.datastore.AppPreferences
import com.mossich.player.core.playback.AudioProcessingEngine
import com.mossich.player.core.playback.AudioProcessingStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * State holder for the temporary audio-processing test sheet.
 *
 * Reads and writes the persisted audio-processing preferences (the same ones
 * the playback service forwards to the engine) and exposes the runtime Rubber
 * Band availability. The UI never talks to the player or to mpv directly.
 *
 * Provisional test harness; the final settings UI will replace it.
 */
@HiltViewModel
class AudioProcessingViewModel @Inject constructor(
    private val appPreferences: AppPreferences,
    audioProcessingStatus: AudioProcessingStatus
) : ViewModel() {

    data class UiState(
        val tempo: Double = 1.0,
        val pitchSemitones: Double = 0.0,
        val vinylMode: Boolean = false,
        val engine: AudioProcessingEngine = AudioProcessingEngine.SCALETEMPO2,
        val rubberBandAvailable: Boolean? = null
    )

    val uiState: StateFlow<UiState> = combine(
        appPreferences.playbackTempo,
        appPreferences.playbackPitchSemitones,
        appPreferences.vinylMode,
        appPreferences.playbackEngine,
        audioProcessingStatus.rubberBandAvailable
    ) { tempo, pitchSemitones, vinylMode, engine, rubberBandAvailable ->
        UiState(tempo, pitchSemitones, vinylMode, engine, rubberBandAvailable)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UiState()
    )

    fun setTempo(tempo: Double) {
        viewModelScope.launch {
            appPreferences.setPlaybackTempo(tempo.coerceIn(TEMPO_MIN, TEMPO_MAX))
        }
    }

    fun setPitchSemitones(semitones: Double) {
        viewModelScope.launch {
            appPreferences.setPlaybackPitchSemitones(semitones.coerceIn(PITCH_MIN, PITCH_MAX))
        }
    }

    fun setVinylMode(enabled: Boolean) {
        viewModelScope.launch { appPreferences.setVinylMode(enabled) }
    }

    fun setEngine(engine: AudioProcessingEngine) {
        viewModelScope.launch { appPreferences.setPlaybackEngine(engine) }
    }

    fun resetTempoAndPitch() {
        viewModelScope.launch {
            appPreferences.setPlaybackTempo(1.0)
            appPreferences.setPlaybackPitchSemitones(0.0)
        }
    }

    private companion object {
        const val TEMPO_MIN = 0.5
        const val TEMPO_MAX = 2.0
        const val PITCH_MIN = -12.0
        const val PITCH_MAX = 12.0
    }
}