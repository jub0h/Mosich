package com.mosich.player.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mosich.player.core.data.repository.AudioRepository
import com.mosich.player.core.database.entity.SongEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * UI state for the onboarding Loading phase.
 *
 * [isFirstScan] distinguishes the first-install full scan from the
 * incremental scan of subsequent sessions, so the UI can show a
 * different message and not claim to rebuild the library when it is
 * actually just checking for new or modified tracks.
 *
 * [processedBatches] is a coarse progress proxy: each batch holds
 * up to [AudioRepository]'s batch size (300 songs). Used as an
 * indeterministic "activity" indicator while the scan runs, not as a
 * percentage of total (total is unknown without a count query).
 */
data class LoadingUiState(
    val isFinished: Boolean = false,
    val isFirstScan: Boolean = true,
    val processedBatches: Int = 0
)

/**
 * ViewModel for [LoadingScreen]: runs the appropriate scan for the
 * current app state and exposes when it finishes.
 *
 * The scan lives in `viewModelScope`, so it survives a screen
 * rotation instead of restarting.
 *
 * [AudioRepository.initialLoadFlow] decides internally whether to run
 * a full scan (empty Room) or an incremental scan (subsequent session),
 * and updates the last-scan timestamp on completion. Because the
 * timestamp is refreshed here, MainActivity's throttled
 * `incrementalScanIfDue()` will not fire a duplicate scan immediately
 * after the user enters the main app.
 */
@HiltViewModel
class LoadingViewModel @Inject constructor(
    private val audioRepository: AudioRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoadingUiState())

    /** Observable state of the onboarding scan phase. */
    val uiState: StateFlow<LoadingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            var batches = 0
            audioRepository.initialLoadFlow().collect { batch: List<SongEntity> ->
                batches++
                _uiState.value = _uiState.value.copy(
                    processedBatches = batches
                )
            }
            _uiState.value = _uiState.value.copy(
                isFinished = true,
                processedBatches = batches
            )
        }
    }
}