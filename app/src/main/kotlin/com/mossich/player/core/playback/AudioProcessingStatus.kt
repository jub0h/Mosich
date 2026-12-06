package com.mossich.player.core.playback

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide holder for runtime audio-processing capability results.
 *
 * The playback service publishes the Rubber Band availability probe result
 * here after creating the player adapter; the UI observes it to show whether
 * the Rubber Band engine can actually be used on this device. This is runtime
 * state, not a user preference, so it is deliberately NOT persisted: it is
 * re-probed on every service creation and reflects the native binaries
 * currently loaded.
 *
 * `null` means the probe has not run yet (service not created).
 */
@Singleton
class AudioProcessingStatus @Inject constructor() {

    private val _rubberBandAvailable = MutableStateFlow<Boolean?>(null)

    /** null = not probed yet; true/false = probe result. */
    val rubberBandAvailable: StateFlow<Boolean?> = _rubberBandAvailable.asStateFlow()

    /** Called by the playback service once the adapter probe has completed. */
    fun setRubberBandAvailable(available: Boolean) {
        _rubberBandAvailable.value = available
    }
}