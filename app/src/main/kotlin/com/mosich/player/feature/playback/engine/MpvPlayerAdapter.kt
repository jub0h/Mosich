package com.mosich.player.feature.playback.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.mosich.player.core.playback.AudioProcessingEngine
import `is`.xyz.mpv.MPVLib
import kotlin.math.max
import kotlin.math.pow
import org.json.JSONArray

/**
 * Media3 Player adapter backed by libmpv.
 *
 * ## Design
 * - Uses libmpv for decoding, audio output, gapless playback and playlist management.
 * - The Kotlin side mirrors the playlist in [currentPlaylist] so Media3 can expose
 *   it to controllers, but the actual playback order is owned by mpv.
 * - State changes are driven by mpv property observers and events, which arrive
 *   on mpv's internal thread and are re-posted to the player [Looper] here.
 * - Gapless transitions between consecutive tracks are handled natively by mpv
 *   (`gapless-audio=yes`).
 * - **Position has a single writer: a periodic polling loop on the player
 *   Looper that reads `time-pos` directly from mpv** via
 *   [MPVLib.getPropertyDouble]. The `time-pos` property is deliberately NOT
 *   observed: observer payloads carry the value captured when the event was
 *   queued and can arrive late, which previously allowed stale positions
 *   (including zero) to be published after resume.
 * - The loop runs every [POSITION_POLL_INTERVAL_MS] ms while playing. On pause
 *   it stops after a final fresh read that freezes the position. Failed reads
 *   (`null`, negative, non-finite) keep the last valid position. A zero read is
 *   accepted as-is: it is legitimate after a track change, a seek to the start
 *   or a stop. No max()/zero-filtering heuristics are applied to poll results.
 * - Discontinuities (track change, seek, pause, end-of-file) publish the stored
 *   state immediately via [publishPositionImmediately].
 * - Items with missing or empty file paths are mapped to `file:///dev/null`
 *   placeholders so that the mpv playlist size always matches [currentPlaylist].
 *   This keeps `playlist-play-index` aligned with the Media3 timeline.
 * - Playlist rebuilds use [clearMpvPlaylistCompletely] which issues a single
 *   `stop` command: mpv empties the playlist and sets `stop_play = PT_STOP`
 *   (not `PT_NEXT_ENTRY`), so no ghost track is auto-started during the
 *   rebuild. The `idle-active` observer's live-read guard filters the
 *   transient idle state that `stop` produces while the rebuild is in flight.
 * - Library updates that leave the loadable paths unchanged never touch mpv, and
 *   a rebuild never starts playback while the engine is idle: preparing the queue
 *   must not open a track the user did not select.
 *
 * ## Live queue reorder
 * When the Tracks tab changes sort criterion or direction, the service emits the
 * same items in a different order. [applyLibraryUpdate] detects that case (same
 * media ids, different order, active queue is [QUEUE_TRACKS_BY_DATE]) and runs
 * [applyQueueReorder] instead of a full rebuild: it issues one `playlist-move`
 * per displaced entry, so the file that is currently playing never stops and
 * never reloads. A short [isReorderingQueue] window filters the spurious
 * `playlist-pos` events that those moves produce, so the player listener does
 * not interpret them as track transitions.
 *
 * ## Audio processing (tempo / pitch / vinyl mode / engine)
 * [setAudioProcessing] is the single entry point and [applyAudioProcessing] the
 * single place that maps settings onto mpv. The rest of the adapter never talks
 * to a specific processing engine.
 *
 * Two engines are supported, selected via [AudioProcessingEngine]:
 * - SCALETEMPO2 (default): mpv's built-in filter, inserted automatically when
 *   `audio-pitch-correction` is enabled and speed/pitch differ from normal.
 *   Tempo maps to the `speed` property; independent pitch maps to the `pitch`
 *   property, a frequency factor that does not affect playback speed.
 *   Semitones convert as `2^(semitones/12)`.
 * - RUBBERBAND_R3: mpv's `rubberband` filter (Rubber Band Library, R3/finer
 *   engine) inserted manually with a fixed label. Tempo still maps to `speed`:
 *   the filter receives the playback-speed command and time-stretches while
 *   preserving pitch. Independent pitch is applied INSIDE the filter via
 *   `af-command <label> set-pitch <factor>`, so the mpv `pitch` property is
 *   pinned to 1.0 to keep the resampler out of the pitch path.
 *
 * Verified against the vendored mpv 0.42.0 source:
 * - `filters/f_output_chain.c` (`set_speed_any`): only ONE filter consumes the
 *   speed command; user filters take priority over the automatic scaletempo2,
 *   so a manually inserted rubberband filter never double-processes speed even
 *   with `audio-pitch-correction=yes`.
 * - `player/audio.c` (`update_speed_filters`): with `audio-pitch-correction=no`
 *   the whole speed change goes to the resampler (pitch follows speed). That is
 *   exactly vinyl mode, and it is why the Rubber Band engine must keep pitch
 *   correction ENABLED in normal mode.
 *
 * Vinyl mode is orthogonal to the engine: it disables `audio-pitch-correction`,
 * forces `pitch` to 1.0 and removes the rubberband filter, so resampling makes
 * pitch follow speed with no time-stretching filter in the chain. The requested
 * semitone value is kept in the field and restored when vinyl mode is turned off.
 *
 * Rubber Band availability is probed once at init ([probeRubberBandAvailability])
 * because the committed libmpv binaries may predate the rubberband integration.
 * If unavailable, the adapter falls back to scaletempo2 without overwriting the
 * stored engine preference.
 *
 * Settings are written as global properties (not file-local options) and are
 * re-applied on every file load, so no per-file or next-file option reset can
 * silently drop them. While a file is active, pitch updates go through
 * `af-command` (no filter-chain rebuild); while idle there is no runtime chain,
 * so the filter's option entry is rebuilt instead and the next file load picks
 * it up.
 *
 * Note: `time-pos` and `duration` remain in the file timeline, so tempo changes
 * how fast the reported position advances, not the reported duration. The tempo
 * is also published to Media3 as [PlaybackParameters] in [getState] so remote
 * controllers extrapolate the position at that same rate between session
 * updates; otherwise they assume 1.0x and the displayed position jumps on every
 * reconciliation whenever tempo differs from 1.0.
 *
 * ## Threading
 * All mutable state is touched only from the player Looper.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class MpvPlayerAdapter(
    @Suppress("UNUSED_PARAMETER") context: Context,
    looper: Looper
) : SimpleBasePlayer(looper) {

    // ====== Internal state (touched only from the player looper) ======

    private var currentPlaylist: List<MediaItem> = emptyList()
    private var currentIndex: Int = 0
    private var currentQueueId: String = QUEUE_LIBRARY

    private var currentPlaybackState: Int = Player.STATE_IDLE
    private var currentPlayWhenReady: Boolean = false
    private var playWhenReadyReason: Int = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
    private var currentRepeatMode: Int = Player.REPEAT_MODE_OFF

    /**
     * Authoritative current position in ms. Updated by the direct polling loop
     * ([pollPositionTick]) and by explicit operations (seek, track change).
     * Published to Media3 via [getState].
     */
    private var currentPositionMs: Long = 0L
    private var currentDurationMs: Long = C.TIME_UNSET

    /**
     * Single polling runnable instance. [positionPollActive] guarantees that at
     * most one execution is pending on the handler at any time; start/stop are
     * centralized in [startPositionPolling] / [stopPositionPolling].
     */
    private val positionPollRunnable = Runnable { pollPositionTick() }
    private var positionPollActive: Boolean = false

    private var ducked: Boolean = false
    private var released: Boolean = false
    private var mpvReady: Boolean = false

    /**
     * True while a live queue reorder is in flight and for a short window
     * afterwards. `playlist-pos` events that arrive during this window are
     * artifacts of the `playlist-move` commands, not real track changes, and
     * the observer skips them.
     */
    private var isReorderingQueue: Boolean = false

    /** Requested tempo factor, already clamped to the supported range. */
    private var tempo: Double = 1.0

    /**
     * Requested independent pitch shift in semitones, already clamped. Kept even
     * while [vinylMode] is enabled so it can be restored afterwards.
     */
    private var pitchSemitones: Double = 0.0

    /** When true, pitch follows playback speed instead of being preserved. */
    private var vinylMode: Boolean = false

    /** Requested processing engine; resolved against availability on every apply. */
    private var engine: AudioProcessingEngine = AudioProcessingEngine.SCALETEMPO2

    /**
     * Result of the one-time init probe: true when this libmpv build exposes the
     * `rubberband` filter with the R3 (`engine=finer`) option. When false, the
     * adapter applies scaletempo2 regardless of [engine]; the stored preference
     * is never rewritten, so a later binary update restores the user's choice.
     */
    private var rubberBandAvailable: Boolean = false

    private val handler = Handler(looper)

    // ====== mpv observers (mpv event thread -> post to player looper) ======

    private val eventObserver = object : MPVLib.EventObserver {
        override fun eventProperty(property: String) {
            // MPV_FORMAT_NONE notification - not observed.
        }

        override fun eventProperty(property: String, value: Long) {
            handler.post { onMpvPropertyLong(property, value) }
        }

        override fun eventProperty(property: String, value: Boolean) {
            handler.post { onMpvPropertyBoolean(property, value) }
        }

        override fun eventProperty(property: String, value: String) {
            // STRING properties are not observed.
        }

        override fun eventProperty(property: String, value: Double) {
            handler.post { onMpvPropertyDouble(property, value) }
        }

        override fun event(eventId: Int) {
            handler.post { onMpvEvent(eventId) }
        }
    }

    private val logObserver = object : MPVLib.LogObserver {
        override fun logMessage(prefix: String, level: Int, text: String) {
            when {
                level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR ->
                    Log.e(TAG, "[$prefix] $text")
                level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_WARN ->
                    Log.w(TAG, "[$prefix] $text")
                level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_INFO ->
                    Log.i(TAG, "[$prefix] $text")
            }
        }
    }

    init {
        initMpv(context)
    }

    // =========================================================================
    // mpv initialisation
    // =========================================================================

    private fun initMpv(context: Context) {
        try {
            MPVLib.create(context)
        } catch (t: Throwable) {
            Log.e(TAG, "MPVLib.create failed", t)
            return
        }

        // Audio-only, no video output
        MPVLib.setOptionString("vo", "null")
        MPVLib.setOptionString("video", "no")
        // Native gapless between consecutive tracks
        MPVLib.setOptionString("gapless-audio", "yes")
        // Don't try to display embedded cover art as video
        MPVLib.setOptionString("audio-display", "no")
        // Stay alive when the playlist is empty
        MPVLib.setOptionString("idle", "yes")
        // Don't load user/system mpv config files
        MPVLib.setOptionString("config", "no")
        // Disable Lua/JS scripts
        MPVLib.setOptionString("load-scripts", "no")

        // Never scan the media directory for companion files. By default mpv
        // enumerates the whole folder of every file it opens looking for
        // external subtitles / audio / cover art. On Android that directory
        // goes through the FUSE layer, and the first (cold) enumeration of
        // the music folder dominated the time between opening a file and hearing
        // it. mpv gates the whole scan behind this option: loadfile.c returns
        // before calling find_external_files() when it is disabled.
        // Mosich is audio-only (video=no, audio-display=no) and never adds
        // external tracks, so the scan could not produce a usable result
        // anyway: loadfile.c drops external audio when there is no video track.
        MPVLib.setOptionString("autoload-files", "no")

        // Audio output chain, in priority order: mpv tries each driver in turn
        // and keeps the first one that initializes.
        //
        // - audiotrack: the mature Android output, with float PCM support. It
        //   attaches its threads through libavcodec's JavaVM registry, so it
        //   only works while FFmpeg is built with --enable-jni (see
        //   third-party/mpv-android/buildscripts/scripts/ffmpeg.sh). Without
        //   that flag av_jni_get_java_vm() always returns NULL and this driver
        //   fails with "No Java virtual machine has been registered".
        // - opensles: fallback for devices where AudioTrack cannot start.
        //   Verified working, but limited to 16-bit PCM.
        //
        // AAudio is deliberately left out of the chain: on SM-A155M / Android 16
        // its playback clock (time-pos and audio-pts) stops advancing after a
        // seek or a manual track change while the audio keeps playing, which
        // desynchronizes the whole position pipeline.
        MPVLib.setOptionString("ao", "audiotrack,opensles")

        // Register the log observer before init() so messages emitted while mpv
        // parses the options and initializes are not lost. The native event
        // thread starts inside init() and can deliver buffered messages before
        // this registration would otherwise run.
        MPVLib.addLogObserver(logObserver)

        MPVLib.init()
        mpvReady = true

        MPVLib.addObserver(eventObserver)

        // Observe the properties we need for state reporting.
        // NOTE: `time-pos` is intentionally NOT observed. Position is read
        // directly by the polling loop so stale observer payloads can never
        // overwrite it (resume-to-zero bug).
        MPVLib.observeProperty("playlist-pos", MPVLib.MpvFormat.MPV_FORMAT_INT64)
        MPVLib.observeProperty("playlist-count", MPVLib.MpvFormat.MPV_FORMAT_INT64)
        MPVLib.observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        MPVLib.observeProperty("eof-reached", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
        MPVLib.observeProperty("idle-active", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
        MPVLib.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)

        // Probe the native build once, before any processing settings are
        // applied, so the first preference emission already knows whether the
        // Rubber Band engine can be used on this device.
        probeRubberBandAvailability()

        applyVolume()
        applyAudioProcessing()
        Log.i(TAG, "libmpv initialised")
    }

    private fun applyVolume() {
        if (!mpvReady) return
        MPVLib.setPropertyDouble("volume", if (ducked) DUCK_VOLUME else 100.0)
    }

    /**
     * Writes the current audio-processing settings to mpv. Idempotent, so it can
     * also run after every file load without side effects.
     *
     * Engine resolution: RUBBERBAND_R3 is only applied when the init probe found
     * the filter in this libmpv build; otherwise scaletempo2 is used. Vinyl mode
     * behaves identically on both engines (pure resampling, no stretch filter).
     */
    private fun applyAudioProcessing() {
        if (!mpvReady) return

        val useRubberBand = engine == AudioProcessingEngine.RUBBERBAND_R3 &&
            rubberBandAvailable && !vinylMode

        // Vinyl mode disables pitch correction so the resampler couples pitch to
        // speed. In normal mode correction stays enabled for BOTH engines: mpv
        // routes the speed command to a single filter (user filters first), so
        // the automatic scaletempo2 stays inactive while rubberband is present.
        MPVLib.setPropertyBoolean("audio-pitch-correction", !vinylMode)
        MPVLib.setPropertyDouble("speed", tempo)

        if (useRubberBand) {
            // Pitch is handled inside the rubberband filter; the mpv `pitch`
            // property must stay at 1.0 so the resampler does not shift pitch a
            // second time.
            MPVLib.setPropertyDouble("pitch", 1.0)
            applyRubberBandFilter(semitonesToFactor(pitchSemitones))
        } else {
            MPVLib.setPropertyDouble(
                "pitch",
                if (vinylMode) 1.0 else semitonesToFactor(pitchSemitones)
            )
            removeRubberBandFilter()
        }
    }

    /** Converts a semitone shift into the frequency factor mpv expects. */
    private fun semitonesToFactor(semitones: Double): Double = 2.0.pow(semitones / 12.0)

    // =========================================================================
    // Rubber Band filter management (player looper only)
    // =========================================================================

    /**
     * One-time availability probe. Inserts the exact production filter string
     * and reads the `af` option back: if this libmpv build was compiled without
     * `af_rubberband` (or without the R3 engine option), the option parser
     * rejects the entry and the list stays empty. The probe runs while mpv is
     * idle, before any file is loaded, so it cannot affect audible playback.
     */
    private fun probeRubberBandAvailability() {
        if (!mpvReady) return
        MPVLib.command(arrayOf("af", "add", rubberBandFilterSpec(1.0)))
        val available = readRubberBandPitchScale() != null
        if (available) {
            MPVLib.command(arrayOf("af", "clr", ""))
        }
        rubberBandAvailable = available
        if (available) {
            Log.i(TAG, "Rubber Band R3 engine available")
        } else {
            Log.w(TAG, "Rubber Band filter not available in this libmpv build; using scaletempo2")
        }
    }

    /** Builds the labelled filter specification used for every insertion. */
    private fun rubberBandFilterSpec(pitchScale: Double): String =
        "@$RUBBERBAND_LABEL:rubberband=engine=finer:pitch-scale=$pitchScale"

    /**
     * Reads the current `pitch-scale` of our rubberband entry from the `af`
     * option (node format, JSON through the JNI bridge). Returns null when the
     * filter is not in the list. Mosich owns the whole audio filter chain, so
     * label matching is sufficient.
     */
    private fun readRubberBandPitchScale(): Double? {
        val json = MPVLib.getPropertyNode("af") ?: return null
        val filters = runCatching { JSONArray(json) }.getOrNull() ?: return null
        for (i in 0 until filters.length()) {
            val entry = filters.optJSONObject(i) ?: continue
            if (entry.optString("label") == RUBBERBAND_LABEL) {
                val params = entry.optJSONObject("params")
                return params?.optString("pitch-scale")?.toDoubleOrNull() ?: 1.0
            }
        }
        return null
    }

    /**
     * Ensures the rubberband filter processes with [pitchScale].
     *
     * - Absent: insert it with the current pitch so a fresh chain starts correct.
     * - Present while a file is active: update via `af-command`, which changes
     *   the running filter without rebuilding the chain (no audible rebuild on
     *   slider moves). The option entry may keep an older pitch-scale; the
     *   FILE_LOADED re-assert reconciles the runtime value on every load.
     * - Present while idle: there is no runtime chain and `af-command` would
     *   fail, so rebuild the option entry when the pitch changed; the next file
     *   load creates the filter with the current value.
     */
    private fun applyRubberBandFilter(pitchScale: Double) {
        val current = readRubberBandPitchScale()
        if (current == null) {
            MPVLib.command(arrayOf("af", "add", rubberBandFilterSpec(pitchScale)))
            return
        }
        val fileActive = MPVLib.getPropertyBoolean("idle-active") != true
        if (fileActive) {
            MPVLib.command(
                arrayOf("af-command", RUBBERBAND_LABEL, "set-pitch", pitchScale.toString())
            )
        } else if (current != pitchScale) {
            MPVLib.command(arrayOf("af", "clr", ""))
            MPVLib.command(arrayOf("af", "add", rubberBandFilterSpec(pitchScale)))
        }
    }

    /**
     * Removes the rubberband filter when the effective engine does not need it
     * (scaletempo2 selected, vinyl mode, or unavailable native build). `af clr`
     * clears the whole chain, which is safe because Mosich never inserts any
     * other audio filter. No command is issued when the chain is already empty,
     * so the scaletempo2 path adds no filter traffic compared to before.
     */
    private fun removeRubberBandFilter() {
        if (readRubberBandPitchScale() == null) return
        MPVLib.command(arrayOf("af", "clr", ""))
    }

    // =========================================================================
    // State reported to Media3
    // =========================================================================

    override fun getState(): State {
        // Publish the stored authoritative state. Position is refreshed by the
        // direct polling loop (pollPositionTick), not read on demand here.

        val size = currentPlaylist.size
        val hasNext = size > 0 &&
            (currentIndex < size - 1 || currentRepeatMode != Player.REPEAT_MODE_OFF)

        // Next/Previous: notification, headset and lock-screen controls use
        // SEEK_TO_NEXT / SEEK_TO_PREVIOUS (not only the *_MEDIA_ITEM
        // variants). SEEK_TO_DEFAULT_POSITION is used by the session to
        // restart after STATE_ENDED.
        val commands = Player.Commands.Builder()
            .add(Player.COMMAND_PLAY_PAUSE)
            .add(Player.COMMAND_PREPARE)
            .add(Player.COMMAND_STOP)
            .add(Player.COMMAND_RELEASE)
            .add(Player.COMMAND_SET_MEDIA_ITEM)
            .add(Player.COMMAND_CHANGE_MEDIA_ITEMS)
            .add(Player.COMMAND_GET_TIMELINE)
            .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_GET_METADATA)
            .add(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)
            .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
            .add(Player.COMMAND_SET_REPEAT_MODE)
        if (hasNext) {
            commands.add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            commands.add(Player.COMMAND_SEEK_TO_NEXT)
        }

        val items = currentPlaylist.mapIndexed { index, mediaItem ->
            buildMediaItemData(mediaItem, isCurrent = index == currentIndex)
        }

        return State.Builder()
            .setAvailableCommands(commands.build())
            .setPlaybackState(currentPlaybackState)
            .setPlayWhenReady(currentPlayWhenReady, playWhenReadyReason)
            .setPlaylist(items)
            .setCurrentMediaItemIndex(currentIndex)
            .setRepeatMode(currentRepeatMode)
            // Publish the real tempo so Media3 controllers extrapolate position
            // at the content-time rate between session updates. Without this they
            // assume 1.0x and the displayed position jumps on every reconciliation
            // whenever tempo != 1.0. Read-only: COMMAND_SET_SPEED_AND_PITCH is not
            // advertised, so controllers cannot change it back.
            .setPlaybackParameters(PlaybackParameters(tempo.toFloat()))
            .setContentPositionMs(currentPositionMs)
            .build()
    }

    private fun buildMediaItemData(mediaItem: MediaItem, isCurrent: Boolean): MediaItemData {
        val durationUs = if (isCurrent && currentDurationMs != C.TIME_UNSET) {
            currentDurationMs * 1000L
        } else {
            C.TIME_UNSET
        }
        return MediaItemData.Builder(mediaItem.mediaId.hashCode().toLong())
            .setMediaItem(mediaItem)
            .setDurationUs(durationUs)
            .setIsSeekable(true)
            .setIsPlaceholder(false)
            .setIsDynamic(false)
            .build()
    }

    // =========================================================================
    // Position polling (single writer, player looper only)
    // =========================================================================

    /**
     * Starts the position polling loop. Idempotent: never schedules a second
     * execution while one is already pending. The first read happens on the
     * next looper pass, so callers get a fresh value without reading mpv
     * synchronously inside a command handler.
     */
    private fun startPositionPolling(reason: String) {
        if (released || !mpvReady || positionPollActive) return
        positionPollActive = true
        handler.post(positionPollRunnable)
    }

    /** Stops the polling loop and cancels any pending execution. Idempotent. */
    private fun stopPositionPolling(reason: String) {
        if (!positionPollActive) return
        positionPollActive = false
        handler.removeCallbacks(positionPollRunnable)
    }

    /**
     * Reads `time-pos` directly from mpv and stores it when valid. On failure
     * (`null`, negative, non-finite) the last valid position is kept; it is
     * never converted to zero.
     */
    private fun readAndStorePosition(): Double? {
        val raw = MPVLib.getPropertyDouble("time-pos")
        if (raw != null && raw.isFinite() && raw >= 0.0) {
            currentPositionMs = (raw * 1000.0).toLong()
        }
        return raw
    }

    /**
     * One polling tick: reads `pause` and `time-pos` directly from mpv,
     * publishes the stored state and reschedules itself while playing.
     * When mpv reports paused, this tick acts as the final fresh read that
     * freezes the position and the loop stops without rescheduling.
     */
    private fun pollPositionTick() {
        if (!positionPollActive || released || !mpvReady) return
        val paused = MPVLib.getPropertyBoolean("pause")
        readAndStorePosition()
        invalidateState()
        if (paused == true) {
            positionPollActive = false
            return
        }
        handler.postDelayed(positionPollRunnable, POSITION_POLL_INTERVAL_MS)
    }

    /**
     * Publishes the stored state immediately. Used for discontinuities where
     * the UI must see the change right away (seek, track transition, pause,
     * end-of-file, playlist edits).
     */
    private fun publishPositionImmediately(reason: String) {
        invalidateState()
    }

    // =========================================================================
    // Public API (called from PlaybackService on the main thread)
    // =========================================================================

    /**
     * Replaces or merges the library playlist idempotently without interrupting
     * the currently playing track, and preserves it if the library temporarily
     * drops it.
     *
     * When the incoming list has the same media ids as the active queue in a
     * different order (and the active queue is [QUEUE_TRACKS_BY_DATE]), the
     * change is applied as a live reorder via [applyQueueReorder] instead of a
     * full rebuild, so the current track never stops and never reloads.
     */
    fun updateLibraryPlaylist(newPlaylist: List<MediaItem>) {
        handler.post {
            if (!released) applyLibraryUpdate(newPlaylist)
        }
    }

    /** Lowers / restores the output volume for audio-focus ducking. */
    fun setDucked(value: Boolean) {
        handler.post {
            if (released) return@post
            ducked = value
            applyVolume()
        }
    }

    /**
     * Result of the init-time Rubber Band availability probe.
     *
     * The probe runs synchronously during construction on the constructing
     * thread, so the playback service reads this immediately after creating the
     * adapter on the same (main) looper thread. Read only from that thread.
     */
    fun isRubberBandAvailable(): Boolean = rubberBandAvailable

    /**
     * Applies the audio-processing settings in one step, so tempo, pitch, vinyl
     * mode and engine can never be observed in a half-updated combination.
     *
     * Values outside the supported ranges are clamped: tempo to
     * [TEMPO_MIN]..[TEMPO_MAX] and pitch to
     * [PITCH_SEMITONES_MIN]..[PITCH_SEMITONES_MAX].
     *
     * @param tempo Playback speed factor (1.0 = original speed).
     * @param pitchSemitones Independent pitch shift in semitones, ignored while
     *   [vinylMode] is true but remembered for when it is turned off.
     * @param vinylMode When true, pitch follows speed (vinyl/tape behaviour).
     * @param engine Requested processing engine. Falls back to scaletempo2 when
     *   Rubber Band is not available in this native build; the stored
     *   preference is not modified.
     */
    fun setAudioProcessing(
        tempo: Double,
        pitchSemitones: Double,
        vinylMode: Boolean,
        engine: AudioProcessingEngine
    ) {
        handler.post {
            if (released) return@post
            this.tempo = tempo.coerceIn(TEMPO_MIN, TEMPO_MAX)
            this.pitchSemitones =
                pitchSemitones.coerceIn(PITCH_SEMITONES_MIN, PITCH_SEMITONES_MAX)
            this.vinylMode = vinylMode
            this.engine = engine
            applyAudioProcessing()
            // Publish the new speed immediately so controllers update their
            // position extrapolation without waiting for the next poll tick
            // (which does not run while paused).
            invalidateState()
        }
    }

    private fun applyLibraryUpdate(library: List<MediaItem>) {
        val currentItem = currentPlaylist.getOrNull(currentIndex)
        val currentId = currentItem?.mediaId
        val previousPaths = currentPlaylist.loadablePaths()

        // Live reorder path: the tracks queue already contains the same media
        // ids in a different order. Move them in place so the playing file is
        // never stopped and never reloaded, and so the spurious playlist-pos
        // events that the moves produce never reach the track-change logic.
        if (currentQueueId == QUEUE_TRACKS_BY_DATE &&
            currentPlaylist.isNotEmpty() &&
            currentPlaylist.size == library.size &&
            currentPlaylist.map { it.mediaId }.toSet() == library.map { it.mediaId }.toSet() &&
            currentPlaylist.map { it.mediaId } != library.map { it.mediaId }
        ) {
            applyQueueReorder(library)
            return
        }

        var target: List<MediaItem> = if (currentQueueId == QUEUE_LIBRARY) {
            library
        } else {
            val byId = library.associateBy { it.mediaId }
            currentPlaylist.mapNotNull { byId[it.mediaId] }
        }

        // Pin the currently playing item even if the library temporarily
        // drops it (e.g. during a rescan).
        if (currentItem != null && target.none { it.mediaId == currentId }) {
            val pinned = target.toMutableList()
            pinned.add(currentIndex.coerceIn(0, pinned.size), currentItem)
            target = pinned
        }

        if (target == currentPlaylist) return

        currentPlaylist = target
        val newIndex = if (currentId != null) target.indexOfFirst { it.mediaId == currentId } else -1
        currentIndex = (if (newIndex >= 0) newIndex else 0).coerceIn(0, max(0, target.size - 1))

        // mpv only cares about the file paths and their order. A library
        // emission that changes metadata alone must not rebuild the engine
        // playlist: doing so restarted the current track from zero and, while
        // the engine was idle, opened a track the user never selected.
        if (target.loadablePaths() != previousPaths) {
            val sameTrack = currentId != null && target.getOrNull(currentIndex)?.mediaId == currentId
            reloadMpvPlaylist(preservePosition = sameTrack)
        }
        publishPositionImmediately("library_update")
    }

    /**
     * Reorders the mpv internal playlist in place so the file that is currently
     * playing never stops and never reloads. Used when the tracks list is
     * reordered by criterion / direction while music is playing.
     *
     * Algorithm: walk the new order from left to right, and for each position
     * whose entry does not already carry the right media id, locate it in the
     * simulated playlist and issue a `playlist-move`. Because the walk is left
     * to right and the prefix is correct at every step, the source index is
     * always greater than the destination, so the moved entry ends up at the
     * destination as the input.rst wording promises for that case.
     *
     * The [isReorderingQueue] flag is raised before the first command and
     * cleared [REORDER_GUARD_WINDOW_MS] after the last one, so every
     * `playlist-pos` event produced by the moves is filtered out by the
     * observer and never reaches the track-change branch.
     */
    private fun applyQueueReorder(newOrder: List<MediaItem>) {
        val playingId = currentPlaylist.getOrNull(currentIndex)?.mediaId

        isReorderingQueue = true
        try {
            val simIds = currentPlaylist.map { it.mediaId }.toMutableList()
            val newIds = newOrder.map { it.mediaId }
            for (targetPos in newIds.indices) {
                val targetId = newIds[targetPos]
                val currentPos = simIds.indexOf(targetId)
                if (currentPos <= targetPos) continue

                // playlist-move src dst: moves the entry at src so that it
                // takes the place of the entry currently at dst. With
                // currentPos > targetPos guaranteed by the walk, the moved
                // entry ends up at targetPos.
                MPVLib.command(arrayOf("playlist-move", currentPos.toString(), targetPos.toString()))
                simIds.removeAt(currentPos)
                simIds.add(targetPos, targetId)
            }
        } finally {
            // The guard outlives the commands by a short window so any events
            // that the native side posted asynchronously still land while it
            // is active.
            handler.postDelayed({ isReorderingQueue = false }, REORDER_GUARD_WINDOW_MS)
        }

        currentPlaylist = newOrder
        currentIndex = playingId
            ?.let { id -> newOrder.indexOfFirst { it.mediaId == id } }
            ?.coerceAtLeast(0)
            ?: currentIndex

        publishPositionImmediately("queue_reorder")
    }

    // =========================================================================
    // Media3 command handlers
    // =========================================================================

    override fun handleSetMediaItems(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ): ListenableFuture<*> {
        val first = mediaItems.firstOrNull()
        // The MediaItem tag does not survive the session IPC; the queueId
        // travels in MediaMetadata.extras (tag is kept as fallback).
        currentQueueId = first?.mediaMetadata?.extras?.getString(EXTRA_QUEUE_ID)
            ?: (first?.localConfiguration?.tag as? String)
            ?: QUEUE_LIBRARY

        currentPlaylist = mediaItems.toList()
        val index = startIndex.coerceIn(0, max(0, currentPlaylist.size - 1))
        currentIndex = index
        currentPositionMs = startPositionMs.coerceAtLeast(0L)
        currentDurationMs = C.TIME_UNSET

        syncPlaylistToMpv(index, currentPositionMs)

        if (currentPlaylist.isEmpty()) {
            currentPlaybackState = Player.STATE_IDLE
            stopPositionPolling("set_items_empty")
        } else {
            currentPlaybackState = Player.STATE_READY
            if (currentPlayWhenReady) startPositionPolling("set_items")
        }
        publishPositionImmediately("set_items")
        return Futures.immediateVoidFuture()
    }

    override fun handleAddMediaItems(
        index: Int,
        mediaItems: MutableList<MediaItem>
    ): ListenableFuture<*> {
        val oldSize = currentPlaylist.size
        val at = index.coerceIn(0, oldSize)
        val newList = currentPlaylist.toMutableList()
        newList.addAll(at, mediaItems)
        currentPlaylist = newList
        if (oldSize > 0 && at <= currentIndex) currentIndex += mediaItems.size
        reloadMpvPlaylist(preservePosition = true)
        publishPositionImmediately("add_items")
        return Futures.immediateVoidFuture()
    }

    override fun handleRemoveMediaItems(
        fromIndex: Int,
        toIndex: Int
    ): ListenableFuture<*> {
        val size = currentPlaylist.size
        val from = fromIndex.coerceIn(0, size)
        val to = toIndex.coerceIn(from, size)
        if (from == to) return Futures.immediateVoidFuture()

        val removedCurrent = currentIndex in from until to
        val newList = currentPlaylist.toMutableList()
        newList.subList(from, to).clear()
        currentPlaylist = newList

        if (removedCurrent) {
            if (newList.isEmpty()) {
                currentIndex = 0
                currentPlayWhenReady = false
                if (mpvReady) MPVLib.command(arrayOf("stop"))
                currentPlaybackState = Player.STATE_IDLE
                currentPositionMs = 0L
                currentDurationMs = C.TIME_UNSET
                stopPositionPolling("queue_emptied")
            } else {
                currentIndex = from.coerceIn(0, newList.size - 1)
                // A different track now occupies the current index: its
                // position must start at zero, not inherit the removed one.
                reloadMpvPlaylist(preservePosition = false)
            }
        } else {
            if (currentIndex >= to) currentIndex -= (to - from)
            reloadMpvPlaylist(preservePosition = true)
        }

        publishPositionImmediately("remove_items")
        return Futures.immediateVoidFuture()
    }

    override fun handleMoveMediaItems(
        fromIndex: Int,
        toIndex: Int,
        newIndex: Int
    ): ListenableFuture<*> {
        if (fromIndex !in 0 until currentPlaylist.size) {
            return Futures.immediateVoidFuture()
        }
        val currentId = currentPlaylist.getOrNull(currentIndex)?.mediaId
        val safeTo = toIndex.coerceIn(fromIndex, currentPlaylist.size)

        val newList = currentPlaylist.toMutableList()
        val moved = newList.subList(fromIndex, safeTo).toList()
        newList.subList(fromIndex, safeTo).clear()
        newList.addAll(newIndex.coerceIn(0, newList.size), moved)
        currentPlaylist = newList

        if (currentId != null) {
            currentIndex = newList.indexOfFirst { it.mediaId == currentId }.coerceAtLeast(0)
        }
        reloadMpvPlaylist(preservePosition = true)
        publishPositionImmediately("move_items")
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        if (currentPlaylist.isEmpty()) {
            currentPlaybackState = Player.STATE_IDLE
            stopPositionPolling("prepare_empty")
        } else {
            currentPlaybackState = Player.STATE_READY
            if (currentPlayWhenReady && mpvReady) {
                MPVLib.command(arrayOf("set", "pause", "no"))
                startPositionPolling("prepare")
            }
        }
        publishPositionImmediately("prepare")
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        currentPlayWhenReady = playWhenReady
        playWhenReadyReason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST

        if (mpvReady) {
            if (playWhenReady && currentPlaylist.isNotEmpty()) {
                MPVLib.command(arrayOf("set", "pause", "no"))
                currentPlaybackState = Player.STATE_READY
                // Fresh position values come from the polling loop, which
                // reads mpv directly on this looper; no stale observer
                // payloads are involved in the resume path anymore.
                startPositionPolling("play_when_ready")
            } else {
                MPVLib.command(arrayOf("set", "pause", "yes"))
                // Stop the loop now so no tick races the pause; the `pause`
                // observer performs the final fresh read and freezes the
                // position when mpv confirms the pause.
                stopPositionPolling("pause_requested")
            }
        }

        invalidateState()
        return Futures.immediateVoidFuture()
    }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        currentRepeatMode = repeatMode
        // Phase 4 will delegate to mpv's loop-playlist / loop-file.
        invalidateState()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(
        mediaItemIndex: Int,
        positionMs: Long,
        seekCommand: Int
    ): ListenableFuture<*> {
        if (currentPlaylist.isEmpty()) {
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        val target = when {
            mediaItemIndex != C.INDEX_UNSET ->
                mediaItemIndex.coerceIn(0, currentPlaylist.size - 1)
            seekCommand == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
                seekCommand == Player.COMMAND_SEEK_TO_NEXT -> {
                val next = currentIndex + 1
                if (next < currentPlaylist.size) next else currentIndex
            }
            seekCommand == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ||
                seekCommand == Player.COMMAND_SEEK_TO_PREVIOUS -> {
                val prev = currentIndex - 1
                if (prev >= 0) prev else currentIndex
            }
            else -> currentIndex
        }

        val startMs = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0L)

        if (target != currentIndex) {
            // Track change (or recovery after ENDED/IDLE)
            currentIndex = target
            currentPositionMs = startMs
            currentDurationMs = C.TIME_UNSET
            if (mpvReady) {
                MPVLib.command(arrayOf("playlist-play-index", target.toString()))
                if (startMs > 0L) {
                    MPVLib.command(arrayOf("seek", (startMs / 1000.0).toString(), "absolute"))
                }
            }
        } else if (seekCommand == Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM ||
            seekCommand == Player.COMMAND_SEEK_TO_DEFAULT_POSITION ||
            startMs > 0L
        ) {
            // Seek within the current track
            currentPositionMs = startMs
            if (mpvReady) {
                MPVLib.command(arrayOf("seek", (startMs / 1000.0).toString(), "absolute"))
            }
        }

        currentPlaybackState = Player.STATE_READY
        // Publish the requested target immediately; the next poll tick
        // reconciles it with the actual mpv position. If playback is paused,
        // that single tick reads, publishes and stops itself.
        publishPositionImmediately("seek")
        startPositionPolling("seek")
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        if (mpvReady) {
            MPVLib.command(arrayOf("stop"))
        }
        currentPlayWhenReady = false
        playWhenReadyReason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
        currentPlaybackState = Player.STATE_IDLE
        currentPositionMs = 0L
        currentDurationMs = C.TIME_UNSET
        currentQueueId = QUEUE_LIBRARY
        stopPositionPolling("stop")
        invalidateState()
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> {
        released = true
        stopPositionPolling("release")
        handler.removeCallbacksAndMessages(null)
        if (mpvReady) {
            MPVLib.removeObserver(eventObserver)
            MPVLib.removeLogObserver(logObserver)
            try {
                MPVLib.destroy()
            } catch (t: Throwable) {
                Log.w(TAG, "MPVLib.destroy failed", t)
            }
            mpvReady = false
        }
        currentQueueId = QUEUE_LIBRARY
        return Futures.immediateVoidFuture()
    }

    // =========================================================================
    // mpv playlist synchronisation
    // =========================================================================

    /**
     * Resolves the loadable path for a [MediaItem].
     *
     * Returns `null` when the item has no usable local URI (deleted file,
     * not-yet-synced entry, etc.). Callers must map such items to
     * [PLACEHOLDER_URI] so that the mpv playlist keeps the same length as
     * [currentPlaylist] and `playlist-play-index` stays aligned with the
     * Media3 timeline.
     */
    private fun MediaItem.loadablePath(): String? {
        val path = localConfiguration?.uri?.path
        return if (!path.isNullOrEmpty()) path else null
    }

    /**
     * Loadable paths in playlist order. This is the only part of a MediaItem
     * list that mpv reproduces, so comparing two of these tells whether the
     * engine playlist actually needs to be rebuilt.
     */
    private fun List<MediaItem>.loadablePaths(): List<String?> = map { it.loadablePath() }

    /**
     * Empties the mpv playlist completely without auto-starting any track.
     *
     * A single `stop` command replaces the previous `playlist-clear` +
     * `playlist-remove current` pair. mpv's `stop` (without the
     * `keep-playlist` flag) calls `playlist_clear()` which empties the
     * entire playlist, and sets `stop_play = PT_STOP` — not `PT_NEXT_ENTRY`.
     * This means mpv goes idle without opening any file, eliminating the
     * ghost track that `playlist-remove current` used to trigger (the
     * "Opening failed or was aborted" entries in the trace).
     *
     * The transient `idle-active=true` that `stop` produces is filtered by
     * the `idle-active` observer's live-read guard: by the time the looper
     * processes the observer callback, the rebuild has already appended new
     * entries and selected a current index, so `idle-active` is back to
     * `false` and the guard discards the stale payload.
     */
    private fun clearMpvPlaylistCompletely() {
        MPVLib.command(arrayOf("stop"))
    }

    /**
     * Replaces the mpv internal playlist with [currentPlaylist] and
     * positions playback at the given index / offset.
     *
     * Items without a usable file path are mapped to [PLACEHOLDER_URI]
     * so that the mpv playlist length always matches [currentPlaylist].
     * Without this, skipping items with missing paths would shift every
     * subsequent `playlist-play-index` and play the wrong track.
     */
    private fun syncPlaylistToMpv(startIndex: Int, startPositionMs: Long) {
        if (!mpvReady) return

        clearMpvPlaylistCompletely()

        for (item in currentPlaylist) {
            val path = item.loadablePath()
            MPVLib.command(arrayOf("loadfile", path ?: PLACEHOLDER_URI, "append"))
        }

        if (startIndex in currentPlaylist.indices) {
            MPVLib.command(arrayOf("playlist-play-index", startIndex.toString()))
        }

        if (startPositionMs > 0L) {
            MPVLib.command(arrayOf("seek", (startPositionMs / 1000.0).toString(), "absolute"))
        }
    }

    /**
     * Rebuilds the mpv playlist from [currentPlaylist] after a structural
     * change (add / remove / move / library update).
     *
     * Same placeholder strategy as [syncPlaylistToMpv] to keep indices
     * aligned between the Kotlin playlist and the mpv playlist.
     *
     * Playback is only resumed when mpv already had a current entry. A library
     * update that arrives while the engine is idle is just preparing the queue:
     * selecting an index there would open a track the user never asked for.
     *
     * @param preservePosition true when the current item is still the same
     *   track after the change, so its position must survive the rebuild.
     *   false when a different track now occupies the current index.
     */
    private fun reloadMpvPlaylist(preservePosition: Boolean) {
        if (!mpvReady) return

        val hadCurrentEntry = (MPVLib.getPropertyInt("playlist-pos") ?: -1) >= 0
        val resumePositionMs = if (preservePosition && hadCurrentEntry) {
            val raw = MPVLib.getPropertyDouble("time-pos")
            if (raw != null && raw.isFinite() && raw > 0.0) (raw * 1000.0).toLong() else 0L
        } else {
            0L
        }
        val wasPaused = !currentPlayWhenReady

        clearMpvPlaylistCompletely()

        for (item in currentPlaylist) {
            val path = item.loadablePath()
            MPVLib.command(arrayOf("loadfile", path ?: PLACEHOLDER_URI, "append"))
        }

        if (hadCurrentEntry && currentIndex in currentPlaylist.indices) {
            MPVLib.command(arrayOf("playlist-play-index", currentIndex.toString()))
            if (resumePositionMs > 0L) {
                MPVLib.command(arrayOf("seek", (resumePositionMs / 1000.0).toString(), "absolute"))
            }
            if (wasPaused) {
                MPVLib.command(arrayOf("set", "pause", "yes"))
            }
        }
    }

    // =========================================================================
    // mpv event / property handlers (always on the player looper)
    // =========================================================================

    private fun onMpvPropertyLong(property: String, value: Long) {
        if (released) return
        when (property) {
            "playlist-pos" -> {
                val newIndex = value.toInt()
                // During a live queue reorder the playlist-pos events only
                // reflect the moved index of the current file. They are not a
                // real track change: do not reset the position or report a
                // track end.
                if (isReorderingQueue) return
                if (newIndex in currentPlaylist.indices && newIndex != currentIndex) {
                    // Publish the final position of the previous track so
                    // Media3 classifies the transition as AUTO and the
                    // playback-history tracker counts it as completed.
                    if (currentDurationMs != C.TIME_UNSET && currentDurationMs > 0L) {
                        currentPositionMs = max(currentPositionMs, currentDurationMs)
                    }
                    publishPositionImmediately("track_end_final")

                    // Track change is a real discontinuity: reset to zero and
                    // let the polling loop pick up fresh values for the new file.
                    currentIndex = newIndex
                    currentPositionMs = 0L
                    currentDurationMs = C.TIME_UNSET
                    currentPlaybackState = Player.STATE_READY
                    publishPositionImmediately("track_change")
                    startPositionPolling("track_change")
                }
            }
            "playlist-count" -> {
                // Informational; nothing to do for now.
            }
        }
    }

    private fun onMpvPropertyDouble(property: String, value: Double) {
        if (released) return
        when (property) {
            // `time-pos` is not observed anymore; position comes exclusively
            // from the direct polling loop.
            "duration" -> {
                val ms = if (value > 0.0) (value * 1000.0).toLong() else C.TIME_UNSET
                if (ms != currentDurationMs) {
                    currentDurationMs = ms
                    publishPositionImmediately("duration")
                }
            }
        }
    }

    private fun onMpvPropertyBoolean(property: String, value: Boolean) {
        if (released) return
        when (property) {
            "eof-reached" -> {
                if (value) {
                    if (currentDurationMs != C.TIME_UNSET && currentDurationMs > 0L) {
                        currentPositionMs = max(currentPositionMs, currentDurationMs)
                    }
                    publishPositionImmediately("eof")
                }
            }
            "idle-active" -> {
                if (value) {
                    // The payload can be stale: rebuilding the playlist empties
                    // it for an instant and queues idle-active=true, but
                    // playback is already restored by the time this runs.
                    // Confirm against the live property so an internal rebuild
                    // is never reported as the end of the queue.
                    if (MPVLib.getPropertyBoolean("idle-active") != true) return
                    stopPositionPolling("idle_active")
                    if (currentPlayWhenReady) {
                        // mpv ran out of playlist entries; mirror that state.
                        currentPlayWhenReady = false
                        playWhenReadyReason = Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM
                        currentPlaybackState = Player.STATE_ENDED
                        publishPositionImmediately("ended")
                    }
                }
            }
            "pause" -> {
                if (value) {
                    // Paused: stop the loop and perform a final FRESH read so
                    // the UI freezes at the exact position mpv reports now,
                    // not at a possibly stale stored value.
                    stopPositionPolling("pause_confirmed")
                    readAndStorePosition()
                    publishPositionImmediately("pause")
                } else {
                    // Resumed: fresh values come from the polling loop.
                    startPositionPolling("pause_observer_resume")
                }
            }
        }
    }

    private fun onMpvEvent(eventId: Int) {
        if (released) return
        when (eventId) {
            MPVLib.MpvEvent.MPV_EVENT_END_FILE -> {
                // Capture the final position before the track index
                // changes (playlist-pos fires right after this).
                if (currentDurationMs != C.TIME_UNSET && currentDurationMs > 0L) {
                    currentPositionMs = max(currentPositionMs, currentDurationMs)
                }
                publishPositionImmediately("end_file")
            }
            MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                currentPlaybackState = Player.STATE_READY
                // Re-assert the processing settings for the new file so any
                // option reset performed while advancing the playlist cannot
                // leave this track playing at the default speed/pitch.
                applyAudioProcessing()
                publishPositionImmediately("file_loaded")
                startPositionPolling("file_loaded")
            }
            MPVLib.MpvEvent.MPV_EVENT_SHUTDOWN -> {
                Log.w(TAG, "mpv shutdown")
                stopPositionPolling("shutdown")
                currentPlaybackState = Player.STATE_IDLE
                currentPlayWhenReady = false
                publishPositionImmediately("shutdown")
            }
        }
    }

    // =========================================================================
    // Constants
    // =========================================================================

    companion object {
        private const val TAG = "MpvPlayerAdapter"

        /**
         * Placeholder URI used for playlist entries whose backing file is
         * missing or whose path is empty. mpv resolves `file:///dev/null`
         * successfully but fails to decode it as audio, which makes it skip
         * to the next entry. The placeholder keeps the mpv playlist length
         * equal to [currentPlaylist] so that `playlist-play-index` stays
         * aligned with the Media3 timeline.
         */
        private const val PLACEHOLDER_URI = "file:///dev/null"

        /**
         * Interval between direct `time-pos` reads while playing. 250 ms
         * (4 reads/second) keeps Media3 invalidations bounded; the controller
         * extrapolates between session updates while playing, so the UI
         * progress stays smooth. Adjust only after on-device measurement.
         */
        private const val POSITION_POLL_INTERVAL_MS = 250L

        /** Identifier for the global library queue. */
        const val QUEUE_LIBRARY = "library"

        /** TracksScreen queue ordered by the active sort criterion and direction. */
        const val QUEUE_TRACKS_BY_DATE = "tracksByDate"

        /** Search results queue. */
        const val QUEUE_SEARCH = "search"

        /** Recently played queue. */
        const val QUEUE_RECENTLY_PLAYED = "recentlyPlayed"

        /** Key in [MediaItem.mediaMetadata] extras carrying the queue id. */
        const val EXTRA_QUEUE_ID = "twed_queue_id"

        /** Volume (%) applied while audio focus is ducked. */
        private const val DUCK_VOLUME = 20.0

        /**
         * Supported tempo range. mpv accepts a wider `speed` range, but these
         * are the limits Mosich exposes.
         */
        private const val TEMPO_MIN = 0.5
        private const val TEMPO_MAX = 2.0

        /**
         * Supported independent pitch range in semitones (one octave down / up,
         * i.e. frequency factors 0.5 to 2.0).
         *
         * With scaletempo2, mpv achieves pitch shifting by combining
         * pitch-preserving speed change with resampling, so the usable range is
         * bounded by scaletempo2's `min-speed` (0.25) and `max-speed` (8.0)
         * defaults. This range stays inside them; extreme tempo + pitch
         * combinations approach those limits and must be checked on device.
         * With the Rubber Band engine the same factor is applied through the
         * filter's `pitch-scale` (valid range 0.01 to 100), well inside its
         * limits.
         */
        private const val PITCH_SEMITONES_MIN = -12.0
        private const val PITCH_SEMITONES_MAX = 12.0

        /**
         * Fixed label of the manually inserted rubberband filter. Used both to
         * target `af-command` and to recognise our entry in the `af` node.
         */
        private const val RUBBERBAND_LABEL = "mossic_rb"

        /**
         * Window (ms) during which `playlist-pos` events are ignored after a
         * live queue reorder. Long enough for every event the native side
         * posts asynchronously in response to the `playlist-move` commands to
         * land while the guard is still active; short enough that a real track
         * change right after a reorder is not missed.
         */
        private const val REORDER_GUARD_WINDOW_MS = 500L
    }
}