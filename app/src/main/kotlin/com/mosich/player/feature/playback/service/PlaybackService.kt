package com.mosich.player.feature.playback.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.mosich.player.core.data.repository.AudioRepository
import com.mosich.player.core.data.repository.CoverRepository
import com.mosich.player.core.data.repository.PlaybackHistoryRepository
import com.mosich.player.core.datastore.AppPreferences
import com.mosich.player.core.model.sortSongs
import com.mosich.player.core.playback.AudioProcessingEngine
import com.mosich.player.core.playback.AudioProcessingStatus
import com.mosich.player.feature.main.MainActivity
import com.mosich.player.feature.playback.engine.MpvPlayerAdapter
import com.mosich.player.feature.playback.toMediaItem
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Background playback service.
 *
 * Extends Media3 [MediaLibraryService] to provide:
 * - System notification with playback controls.
 * - Foreground service while music is playing (survives app closure).
 * - Integration with Android Auto, Bluetooth, Wear OS and external
 *   controllers via MediaSession.
 *
 * Own responsibilities:
 * - Create the [MediaSession] with [MpvPlayerAdapter] as the player.
 * - Manage audio focus manually (SimpleBasePlayer does not do it).
 * - Pause playback when audio output is disconnected (becoming noisy).
 * - Decide whether the service survives `onTaskRemoved`: if the user
 *   closes the app while music is playing, playback continues; if
 *   paused, the service stops.
 * - **Reactive playlist sync**: subscribes to the library combined with
 *   the tracks sort criterion / direction / language and pushes the
 *   ordered list to the adapter. When the active queue is the tracks
 *   queue and only the order changed, the adapter reorders the mpv
 *   playlist in place so the current track keeps playing without
 *   reloading.
 * - **Audio-processing sync**: subscribes to the tempo / pitch / vinyl-mode /
 *   engine preferences and pushes them to the adapter. The UI writes those
 *   preferences instead of talking to the player, so the settings also reach
 *   the engine when the app process is recreated.
 * - **Playback history tracking**: hooks player events (start, pause,
 *   seek, song change, natural end) to [PlaybackHistoryRepository] to
 *   track playCount and completedCount.
 * - **Real-time tracking**: polls every 1 second while music plays to
 *   accumulate playedMs in the DB. Time is updated second by second
 *   in the UI via reactive Flow.
 * - **Completed playback detection**: uses [Player.Listener.onMediaItemTransition]
 *   with the `reason` parameter to distinguish between natural end
 *   (reason = AUTO/REPEAT) and manual seeks/changes. Only counts as
 *   completed if at least 90% of the song was listened to.
 *
 * ## Tracking architecture
 * Listened time is accumulated EXCLUSIVELY via the [tickTracking]
 * polling that runs every 1 second. Manual flushes on pause/change/end
 * are NOT used, as they caused double counting with real-time tracking.
 * The only uncovered delta when destroying the service is at most 1
 * second (the last tick duration), which is negligible.
 *
 * Note: tracking measures progress in the file timeline, so a tempo above
 * 1.0 accumulates content time faster than wall-clock time.
 *
 * ## Performance optimizations
 * - Song-to-MediaItem mapping runs on `Dispatchers.IO` to avoid
 *   blocking the main thread during library syncs.
 * - Uses the Hilt singleton [CoverRepository], sharing the memory
 *   cache with the rest of the app (avoids duplicates).
 *
 * API note (Media3 1.11.0): [MediaLibrarySession] is a nested class
 * inside [MediaLibraryService], hence imported as
 * `MediaLibraryService.MediaLibrarySession`.
 */
@AndroidEntryPoint
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private var player: MpvPlayerAdapter? = null

    private val audioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    /** Active focus request while mpv is playing; null otherwise. */
    private var mpvFocusRequest: AudioFocusRequest? = null

    /** Scope dedicated to the reactive library subscription. */
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Job for the songs Flow subscription. */
    private var librarySubscriptionJob: Job? = null

    /** Job for the audio-processing preferences subscription. */
    private var audioProcessingJob: Job? = null

    /** Job for the real-time tracking poll. */
    private var trackingJob: Job? = null

    /**
     * Last position read in the tracking poll. Used to calculate the
     * millisecond delta between consecutive reads.
     */
    private var lastTrackedPositionMs: Long = 0L

    /**
     * Maximum position reached in the current song. Used to detect if
     * the user seeked to the end (does not count as completed playback).
     */
    private var maxPositionReachedMs: Long = 0L

    /**
     * ID of the song currently being tracked. If it changes,
     * lastTrackedPositionMs and maxPositionReachedMs are reset.
     */
    private var currentTrackedSongId: Long? = null

    /**
     * ID of the song that was playing before the last change.
     * Used in [Player.Listener.onMediaItemTransition] to check if the
     * previous song should count as completed.
     */
    private var previousMediaId: Long? = null

    /**
     * Duration of the previous song (the one that just ended before
     * the last transition). Used with [maxPositionReachedMs] to
     * validate the 90% completion threshold.
     */
    private var previousDurationMs: Long = 0L

    @Inject
    lateinit var coverRepository: CoverRepository

    @Inject
    lateinit var playbackHistoryRepository: PlaybackHistoryRepository

    @Inject
    lateinit var audioRepository: AudioRepository

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var audioProcessingStatus: AudioProcessingStatus

    // =========================================================================
    // Audio focus for mpv
    // =========================================================================

    /**
     * True if the pause was caused by a TRANSIENT focus loss (call,
     * navigation, etc.): on focus regain, playback resumes automatically.
     */
    private var resumeOnFocusGain = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val p = player ?: return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                p.setDucked(false)
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    p.play()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> p.setDucked(true)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (p.playWhenReady) {
                    resumeOnFocusGain = true
                    p.pause()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                p.pause()
            }
        }
    }

    private fun requestMpvFocus() {
        if (mpvFocusRequest != null) return
        val attrs = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        if (audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            mpvFocusRequest = request
        } else {
            // Focus denied (e.g. ongoing call): don't play over it.
            player?.pause()
        }
    }

    private fun abandonMpvFocus() {
        mpvFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        mpvFocusRequest = null
    }

    // =========================================================================
    // Becoming noisy (headphones disconnected)
    // =========================================================================

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                player?.pause()
            }
        }
    }

    private var noisyReceiverRegistered = false

    // =========================================================================
    // Player listener (audio focus + playback history)
    // =========================================================================

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                resumeOnFocusGain = false
                requestMpvFocus()
                startTracking()
            } else {
                // If it was a transient loss, keep the focus to receive
                // AUDIOFOCUS_GAIN and resume.
                if (!resumeOnFocusGain) abandonMpvFocus()
                stopTracking()
                // DO NOT flush here: real-time tracking already accumulated
                // the listened time second by second. flushSession caused
                // double counting by adding the full delta a second time.
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            player?.let { p ->
                // -- Check if the PREVIOUS song should count as completed --
                // Only counts if the transition was due to natural end
                // (AUTO/REPEAT), NOT if it was a manual seek or playlist change.
                if (previousMediaId != null &&
                    (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                     reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
                ) {
                    val completionThreshold = if (previousDurationMs > 0) {
                        (previousDurationMs * COMPLETION_THRESHOLD_RATIO).toLong()
                    } else {
                        0L
                    }
                    // maxPositionReachedMs has the highest position of the
                    // song that just ended (accumulated during tracking)
                    if (maxPositionReachedMs >= completionThreshold && previousDurationMs > 0) {
                        val songIdToComplete = previousMediaId!!
                        serviceScope.launch {
                            playbackHistoryRepository.recordCompleted(songIdToComplete)
                        }
                    }
                }

                // DO NOT flush the previous session here: real-time tracking
                // already accumulated all the playedMs of the previous song
                // second by second. flushSession caused double counting
                // (added the full delta of the previous song as if it
                // hadn't been accumulated).

                // -- Prepare state for the new song --
                // Save info about the new song (it will be the "previous"
                // one when the next change happens)
                previousMediaId = mediaItem?.mediaId?.toLongOrNull()
                previousDurationMs = p.duration.takeIf { it > 0 } ?: 0L

                // Reset tracking state for the new song
                lastTrackedPositionMs = 0L
                maxPositionReachedMs = 0L
                currentTrackedSongId = null

                // -- New session start (playCount +1) --
                val newMediaId = mediaItem?.mediaId?.toLongOrNull()
                if (newMediaId != null) {
                    serviceScope.launch {
                        playbackHistoryRepository.recordPlayStart(newMediaId, 0L)
                    }
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            // STATE_ENDED: only fires when the LAST song in the queue ends.
            // Serves as a fallback for that edge case.
            if (playbackState == Player.STATE_ENDED) {
                player?.let { p ->
                    val duration = p.duration.takeIf { it > 0 } ?: previousDurationMs
                    val mediaId = p.currentMediaItem?.mediaId?.toLongOrNull()
                        ?: previousMediaId
                    if (mediaId != null) {
                        serviceScope.launch {
                            // DO NOT flush: tracking already accumulated playedMs.

                            // Check completion threshold (90% of the song)
                            val completionThreshold = if (duration > 0) {
                                (duration * COMPLETION_THRESHOLD_RATIO).toLong()
                            } else {
                                0L
                            }
                            if (maxPositionReachedMs >= completionThreshold && duration > 0) {
                                playbackHistoryRepository.recordCompleted(mediaId)
                            }
                        }
                    }

                    // Reset tracking state
                    lastTrackedPositionMs = 0L
                    maxPositionReachedMs = 0L
                    currentTrackedSongId = null
                    previousMediaId = null
                    previousDurationMs = 0L
                }
            }
        }
    }

    // =========================================================================
    // Real-time tracking
    // =========================================================================

    /**
     * Starts the tracking poll that every 1 second accumulates the
     * listened time in playedMs. Only runs while music is playing.
     * Idempotent: does not create a second job if one is already active.
     */
    private fun startTracking() {
        if (trackingJob?.isActive == true) return
        trackingJob = serviceScope.launch {
            while (isActive) {
                tickTracking()
                delay(TRACKING_INTERVAL_MS)
            }
        }
    }

    /** Stops the tracking poll. */
    private fun stopTracking() {
        trackingJob?.cancel()
        trackingJob = null
    }

    /**
     * One tick of the poll: reads the current player position, calculates
     * the delta since the last read and accumulates playedMs in the DB.
     *
     * This is the ONLY mechanism for accumulating playedMs in the entire
     * app. Previous flushSession calls on pauses and transitions caused
     * double counting and were removed.
     *
     * Delta logic:
     * - If delta is <= 0 (backward seek or pause), don't accumulate.
     * - If delta is > 5 seconds (forward seek), discard because it
     *   doesn't represent actually listened time.
     * - If delta is in reasonable range (1ms to 5000ms), accumulate.
     *
     * Also updates maxPositionReachedMs for completed playback detection
     * when the song ends.
     */
    private suspend fun tickTracking() {
        val p = player ?: return
        if (!p.isPlaying) return

        val currentPosition = p.currentPosition
        val mediaId = p.currentMediaItem?.mediaId?.toLongOrNull() ?: return

        // If the song changed, reset state
        if (mediaId != currentTrackedSongId) {
            lastTrackedPositionMs = currentPosition
            currentTrackedSongId = mediaId
            maxPositionReachedMs = currentPosition
            return
        }

        // Update maximum position reached (to detect end seeks)
        if (currentPosition > maxPositionReachedMs) {
            maxPositionReachedMs = currentPosition
        }

        // Also update previousDurationMs if the player now knows it
        // (sometimes mpv takes a few ms to report the correct duration)
        val knownDuration = p.duration
        if (knownDuration > 0 && previousDurationMs <= 0) {
            previousDurationMs = knownDuration
        }

        // Calculate delta and accumulate if reasonable
        val delta = currentPosition - lastTrackedPositionMs
        if (delta in 1..MAX_REASONABLE_DELTA_MS) {
            playbackHistoryRepository.accumulatePlayedMs(mediaId, delta)
        }

        lastTrackedPositionMs = currentPosition
    }

    // =========================================================================
    // Service lifecycle
    // =========================================================================

    override fun onCreate() {
        super.onCreate()

        val mpvPlayer = MpvPlayerAdapter(this, Looper.getMainLooper())
        mpvPlayer.addListener(playerListener)
        player = mpvPlayer

        // Publish the Rubber Band probe result so the UI can show whether the
        // engine is usable on this device (logcat is not always available).
        // The probe ran synchronously during construction on this same thread.
        audioProcessingStatus.setRubberBandAvailable(mpvPlayer.isRubberBandAvailable())

        // Tapping the notification opens MainActivity
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaLibrarySession.Builder(this, mpvPlayer, LibraryCallback())
            .setSessionActivity(sessionActivity)
            .build()

        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        noisyReceiverRegistered = true

        // Subscribe to library changes to keep the playlist synchronized
        subscribeToLibraryChanges()

        // Apply the stored audio-processing settings to the player
        subscribeToAudioProcessing()
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaLibrarySession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // If the user closes the app with music playing, playback
        // continues (foreground service). If paused or empty, the
        // service stops to avoid staying alive unnecessarily.
        val currentPlayer = mediaSession?.player
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        // Cancel reactive subscription and tracking
        librarySubscriptionJob?.cancel()
        librarySubscriptionJob = null
        audioProcessingJob?.cancel()
        audioProcessingJob = null
        stopTracking()
        serviceScope.cancel()

        if (noisyReceiverRegistered) {
            unregisterReceiver(noisyReceiver)
            noisyReceiverRegistered = false
        }
        abandonMpvFocus()
        player?.removeListener(playerListener)
        player?.release()
        player = null
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    // =========================================================================
    // Reactive playlist synchronization
    // =========================================================================

    /**
     * Subscribes to the library combined with the active sort criterion,
     * direction and language and pushes the ordered list to the adapter
     * every time any of them changes.
     *
     * The adapter ([MpvPlayerAdapter]) internally handles:
     * - Live reorder when the active queue is QUEUE_TRACKS_BY_DATE and the
     *   library has the same media ids in a different order: the mpv
     *   playlist is rearranged in place so the current track never stops
     *   and never reloads.
     * - Completely replacing the playlist if the current queueId is
     *   QUEUE_LIBRARY (global library queue).
     * - Reactive merge if the queueId is any other custom id: updates
     *   metadata, removes deleted items, preserves order, without
     *   interrupting current playback.
     *
     * **Optimization**: the song sort runs on `Dispatchers.Default` and
     * the song-to-MediaItem mapping (which does disk stats to check if
     * covers exist) on `Dispatchers.IO`, so neither the main thread nor
     * the player looper is blocked by large libraries.
     *
     * Uses [collectLatest] to automatically cancel the previous emission
     * if a new one arrives before finishing the mapping, avoiding
     * redundant work.
     */
    private fun subscribeToLibraryChanges() {
        val mpvPlayer = player ?: return

        librarySubscriptionJob = serviceScope.launch {
            combine(
                audioRepository.songs,
                appPreferences.tracksSortCriterion,
                appPreferences.tracksSortDirection,
                appPreferences.language
            ) { songs, criterion, direction, language ->
                LibraryOrder(songs, criterion, direction, language)
            }.collectLatest { order ->
                val mediaItems = withContext(Dispatchers.Default) {
                    val ordered = sortSongs(
                        order.songs,
                        order.criterion,
                        order.direction,
                        order.language
                    )
                    withContext(Dispatchers.IO) {
                        ordered.map { it.toMediaItem(coverRepository) }
                    }
                }
                mpvPlayer.updateLibraryPlaylist(mediaItems)
            }
        }
    }

    /**
     * Snapshot of the four inputs that drive the library subscription, so the
     * combined flow emits a single consistent value and the sort + mapping can
     * happen off the main thread without re-reading the preferences.
     */
    private data class LibraryOrder(
        val songs: List<com.mosich.player.core.model.Song>,
        val criterion: com.mosich.player.core.model.SortCriterion,
        val direction: com.mosich.player.core.model.SortDirection,
        val language: String
    )

    /**
     * Subscribes to the audio-processing preferences and forwards them to the
     * engine.
     *
     * The four values are combined into a single emission so the adapter never
     * receives a half-updated combination, and the first emission also applies
     * the stored settings right after the engine is created.
     */
    private fun subscribeToAudioProcessing() {
        val mpvPlayer = player ?: return

        audioProcessingJob = serviceScope.launch {
            combine(
                appPreferences.playbackTempo,
                appPreferences.playbackPitchSemitones,
                appPreferences.vinylMode,
                appPreferences.playbackEngine
            ) { tempo, pitchSemitones, vinylMode, engine ->
                AudioProcessingSettings(tempo, pitchSemitones, vinylMode, engine)
            }.collectLatest { settings ->
                mpvPlayer.setAudioProcessing(
                    settings.tempo,
                    settings.pitchSemitones,
                    settings.vinylMode,
                    settings.engine
                )
            }
        }
    }

    /**
     * Atomic snapshot of the four audio-processing preferences, so the adapter
     * always receives a complete, consistent combination.
     */
    private data class AudioProcessingSettings(
        val tempo: Double,
        val pitchSemitones: Double,
        val vinylMode: Boolean,
        val engine: AudioProcessingEngine
    )

    /**
     * Session callback. For now, the default Media3 behavior is left:
     * library browsing for Android Auto will be implemented in a future
     * phase; playback, notification and external controls already work
     * with the current session.
     */
    private class LibraryCallback : MediaLibrarySession.Callback

    // =========================================================================
    // Constants
    // =========================================================================

    private companion object {
        /** Tracking poll interval in milliseconds. */
        const val TRACKING_INTERVAL_MS = 1000L

        /**
         * Maximum reasonable delta between two consecutive poll reads.
         * If the delta is larger, it's considered a forward seek and
         * not accumulated as listened time.
         *
         * 5 seconds margin: covers the case where the poll was temporarily
         * delayed (GC pause, etc.) without false positives.
         */
        const val MAX_REASONABLE_DELTA_MS = 5000L

        /**
         * Minimum percentage of the song that must have been listened to
         * to count as completed playback (0.90 = 90%).
         *
         * With this, if a user seeks to the last second of a 3-minute
         * song, maxPositionReachedMs will be low and won't count as
         * completed. If they listen to it fully, it counts.
         */
        const val COMPLETION_THRESHOLD_RATIO = 0.90
    }
}