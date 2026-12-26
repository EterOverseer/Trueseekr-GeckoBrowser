package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.browser.engine.BrowserEngineSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

enum class MediaPlaybackStatus {
    IDLE,
    LOADING,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR,
}

data class MediaQueueItem(
    val id: String,
    val title: String,
    val sourceHost: String,
    val sourceUrl: String,
    val sourceTabId: Long,
    val isVideo: Boolean = false,
    val durationMs: Long = 0L,
)

data class SoundSourceItem(
    val tabId: Long,
    val host: String,
    val title: String,
    val isMediaTab: Boolean,
    val isPlaying: Boolean,
    val isMuted: Boolean = false,
)

data class BrowserMediaUiState(
    val status: MediaPlaybackStatus = MediaPlaybackStatus.IDLE,
    val title: String = "",
    val artist: String = "",
    val artworkBitmap: Bitmap? = null,
    val sourceHost: String = "",
    val sourceUrl: String = "",
    val sourceTabId: Long? = null,
    val dedicatedMediaTabId: Long? = null,
    val isVideo: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val supportsSeek: Boolean = true,
    val supportsPrevious: Boolean = false,
    val supportsNext: Boolean = false,
    val isDrmOrLimited: Boolean = false,
    val errorMessage: String = "",
    val queue: List<MediaQueueItem> = emptyList(),
    val currentQueueIndex: Int = -1,
    val autoDetectEnabled: Boolean = true,
    val backgroundPlaybackEnabled: Boolean = true,
    val showMiniControls: Boolean = true,
    val isExpandedSheetOpen: Boolean = false,
    val soundSources: List<SoundSourceItem> = emptyList(),
) {
    val hasDedicatedMediaTab: Boolean
        get() = dedicatedMediaTabId != null

    val shouldKeepServiceAlive: Boolean
        get() = (isActive || hasDedicatedMediaTab) && backgroundPlaybackEnabled

    val isActive: Boolean
        get() = status == MediaPlaybackStatus.PLAYING ||
            status == MediaPlaybackStatus.PAUSED ||
            status == MediaPlaybackStatus.LOADING

    val isPlaying: Boolean
        get() = status == MediaPlaybackStatus.PLAYING

    val canSkipPrevious: Boolean
        get() = currentQueueIndex > 0

    val canSkipNext: Boolean
        get() = currentQueueIndex >= 0 && currentQueueIndex < queue.lastIndex

    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Tab-independent controller coordinating Mozilla GeckoView MediaSession playback,
 * queue state, Android audio focus forwarding, and foreground MediaSession notifications.
 */
class BrowserMediaController(
    context: Context? = null,
) {
    private val appContext = context?.applicationContext
    private val audioManager = appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var sessionProvider: ((Long) -> BrowserEngineSession?)? = null
    private var keepAliveListener: ((Long, Boolean) -> Unit)? = null
    private var noPlayableMediaListener: ((Long) -> Unit)? = null
    private data class TabMediaFeatures(
        val supportsNext: Boolean = false,
        val supportsPrev: Boolean = false,
        val supportsSeek: Boolean = true,
    )

    private val sourcesLock = Any()
    private val trackedSources = LinkedHashMap<Long, SoundSourceItem>()
    private val tabFeaturesLock = Any()
    private val tabFeatures = HashMap<Long, TabMediaFeatures>()

    private fun saveTabFeatures(
        tabId: Long,
        supportsNext: Boolean,
        supportsPrev: Boolean,
        supportsSeek: Boolean,
    ) {
        synchronized(tabFeaturesLock) {
            tabFeatures[tabId] = TabMediaFeatures(
                supportsNext = supportsNext,
                supportsPrev = supportsPrev,
                supportsSeek = supportsSeek,
            )
        }
    }

    private fun savedFeaturesFor(tabId: Long): TabMediaFeatures? =
        synchronized(tabFeaturesLock) { tabFeatures[tabId] }

    private fun removeTabFeatures(tabId: Long) {
        synchronized(tabFeaturesLock) { tabFeatures.remove(tabId) }
    }
    private val mainHandler by lazy(LazyThreadSafetyMode.NONE) {
        runCatching { Handler(Looper.getMainLooper()) }.getOrNull()
    }
    private val playRequestSeq = AtomicLong(0L)
    @Volatile
    private var backgroundPlaybackRequested = false
    @Volatile
    private var resumeOnAudioFocusGain = false
    @Volatile
    private var manuallyPaused = false
    @Volatile
    private var lastKeepAliveTabId: Long? = null
    @Volatile
    private var hasAudioFocus = false
    @Volatile
    private var isHandlingFocusChange = false
    @Volatile
    private var serviceStartRequested = false
    @Volatile
    private var lastServiceSyncSignature: String? = null
    private var pendingStopRunnable: Runnable? = null

    internal var serviceStopDebounceMs: Long = SERVICE_STOP_DEBOUNCE_MS
    internal var serviceActionDispatcher: ((action: String, useForegroundService: Boolean) -> Unit)? = null
    internal var isServiceRunningProvider: () -> Boolean = { BrowserMediaService.isRunning }

    private val _state = MutableStateFlow(BrowserMediaUiState())
    val state: StateFlow<BrowserMediaUiState> = _state.asStateFlow()

    internal val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val activeTabId = _state.value.sourceTabId
        val isDedicated = activeTabId != null && _state.value.dedicatedMediaTabId == activeTabId
        val wasPlaying = _state.value.isPlaying
        if (isHandlingFocusChange) return@OnAudioFocusChangeListener
        isHandlingFocusChange = true
        var forwardedToGecko = false
        try {
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    hasAudioFocus = false
                    resumeOnAudioFocusGain = false
                    if (activeTabId != null && !isDedicated) {
                        forwardedToGecko = true
                        runOnMain {
                            runCatching {
                                sessionProvider?.invoke(activeTabId)?.notifyAudioFocusChange(focusChange)
                            }
                        }
                    }
                    if (_state.value.isPlaying) {
                        pauseInternal(fromTransientFocusLoss = true, caller = "audio_focus_loss")
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    hasAudioFocus = false
                    val current = _state.value
                    val preserveBackgroundHandoff = backgroundPlaybackRequested && current.backgroundPlaybackEnabled
                    if (current.isPlaying && !preserveBackgroundHandoff) {
                        resumeOnAudioFocusGain = !manuallyPaused
                        if (activeTabId != null && !isDedicated) {
                            forwardedToGecko = true
                            runOnMain {
                                runCatching {
                                    sessionProvider?.invoke(activeTabId)?.notifyAudioFocusChange(focusChange)
                                }
                            }
                        }
                        pauseInternal(fromTransientFocusLoss = true, caller = "audio_focus_loss_transient")
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    // Keep playing ducked by Android audio policy without pausing playback.
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    hasAudioFocus = true
                    if (activeTabId != null && !isDedicated && !_state.value.isPlaying) {
                        forwardedToGecko = true
                        runOnMain {
                            runCatching {
                                sessionProvider?.invoke(activeTabId)?.notifyAudioFocusChange(focusChange)
                            }
                        }
                    }
                    if (resumeOnAudioFocusGain && !manuallyPaused) {
                        resumeOnAudioFocusGain = false
                        if (!_state.value.isPlaying && _state.value.sourceTabId != null) {
                            play(caller = "audio_focus_gain")
                        }
                    } else {
                        resumeOnAudioFocusGain = false
                    }
                }
            }
        } finally {
            isHandlingFocusChange = false
            MediaEventLog.record(
                "AUDIO_FOCUS",
                "origin=app change=$focusChange fwdGecko=$forwardedToGecko tab=$activeTabId ded=$isDedicated wasPlaying=$wasPlaying nowPlaying=${_state.value.isPlaying} manualPause=$manuallyPaused",
            )
        }
    }

    fun attachSessionProvider(provider: (Long) -> BrowserEngineSession?) {
        sessionProvider = provider
    }

    fun attachKeepAliveListener(listener: (Long, Boolean) -> Unit) {
        keepAliveListener = listener
        syncKeepAlive()
    }

    fun attachNoPlayableMediaListener(listener: (Long) -> Unit) {
        noPlayableMediaListener = listener
    }

    private fun snapshotSoundSourcesLocked(dedicatedId: Long?): List<SoundSourceItem> =
        trackedSources.values
            .map { item -> item.copy(isMediaTab = item.tabId == dedicatedId) }
            .sortedWith(compareByDescending<SoundSourceItem> { it.isMediaTab }.thenByDescending { it.isPlaying })

    private fun updateSoundSource(
        tabId: Long,
        host: String? = null,
        title: String? = null,
        isPlaying: Boolean? = null,
        isMuted: Boolean? = null,
        isMediaTab: Boolean? = null,
    ) {
        val dedicatedId = _state.value.dedicatedMediaTabId
        val nextList = synchronized(sourcesLock) {
            val prev = trackedSources[tabId]
            val resolvedHost = host?.takeIf { it.isNotBlank() } ?: prev?.host.orEmpty()
            val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: prev?.title.orEmpty().ifBlank { resolvedHost }
            val resolvedMediaTab = isMediaTab ?: (tabId == dedicatedId)
            trackedSources[tabId] = SoundSourceItem(
                tabId = tabId,
                host = resolvedHost,
                title = resolvedTitle,
                isMediaTab = resolvedMediaTab,
                isPlaying = isPlaying ?: prev?.isPlaying ?: false,
                isMuted = isMuted ?: prev?.isMuted ?: false,
            )
            snapshotSoundSourcesLocked(dedicatedId)
        }
        _state.update { it.copy(soundSources = nextList) }
    }

    private fun removeSoundSource(tabId: Long) {
        val dedicatedId = _state.value.dedicatedMediaTabId
        val nextList = synchronized(sourcesLock) {
            if (trackedSources.remove(tabId) == null) return@synchronized null
            snapshotSoundSourcesLocked(dedicatedId)
        } ?: return
        _state.update { it.copy(soundSources = nextList) }
    }

    fun onNativeMediaActivated(tabId: Long, pageUrl: String, pageTitle: String) {
        val host = com.example.browser.UrlUtils.displayHostOrUrl(pageUrl)
        val cleanTitle = pageTitle.trim().ifBlank { host }
        updateSoundSource(
            tabId = tabId,
            host = host,
            title = cleanTitle,
        )
        val dedicatedId = _state.value.dedicatedMediaTabId
        if ((dedicatedId == null || dedicatedId == tabId) && _state.value.autoDetectEnabled) {
            onNativeMediaMetadata(tabId, pageTitle, pageUrl, pageTitle)
        }
    }

    fun syncDedicatedTabNavigation(tabId: Long, pageUrl: String, pageTitle: String) {
        val host = com.example.browser.UrlUtils.displayHostOrUrl(pageUrl)
        val cleanTitle = pageTitle.trim().ifBlank { host }
        updateSoundSource(
            tabId = tabId,
            host = host,
            title = cleanTitle,
            isMediaTab = tabId == _state.value.dedicatedMediaTabId,
        )
        if (_state.value.sourceTabId == tabId) {
            _state.update {
                it.copy(
                    sourceUrl = pageUrl.ifBlank { it.sourceUrl },
                    sourceHost = host.ifBlank { it.sourceHost },
                    title = cleanTitle.ifBlank { it.title },
                )
            }
            syncService()
        }
    }

    fun toggleMuteForTab(tabId: Long) {
        val dedicatedId = _state.value.dedicatedMediaTabId
        val result = synchronized(sourcesLock) {
            val prev = trackedSources[tabId] ?: return@synchronized null
            val nextMuted = !prev.isMuted
            trackedSources[tabId] = prev.copy(isMuted = nextMuted)
            nextMuted to snapshotSoundSourcesLocked(dedicatedId)
        } ?: return
        val (nextMuted, nextList) = result
        _state.update { it.copy(soundSources = nextList) }
        runOnMain {
            runCatching { sessionProvider?.invoke(tabId)?.setMediaMuted(nextMuted) }
        }
        MediaEventLog.record("SOURCE", "toggleMute tab=$tabId muted=$nextMuted")
    }

    fun stopMediaForTab(tabId: Long) {
        val current = _state.value
        val isDedicated = current.dedicatedMediaTabId == tabId
        runOnMain {
            runCatching { sessionProvider?.invoke(tabId)?.stopMedia() }
        }
        if (isDedicated) {
            updateSoundSource(tabId = tabId, isPlaying = false, isMediaTab = true)
            if (current.sourceTabId == tabId) {
                playRequestSeq.incrementAndGet()
                resumeOnAudioFocusGain = false
                manuallyPaused = true
                abandonAudioFocus()
                _state.update {
                    it.copy(
                        status = MediaPlaybackStatus.PAUSED,
                        positionMs = 0L,
                    )
                }
                syncKeepAlive()
                syncService()
            }
        } else {
            removeSoundSource(tabId)
            if (current.sourceTabId == tabId) {
                stop(caller = "sound_source_stop")
            }
        }
        MediaEventLog.record("SOURCE", "stopMedia tab=$tabId dedicated=$isDedicated")
    }

    fun openExpandedSheet() {
        _state.update { it.copy(isExpandedSheetOpen = true) }
    }

    fun closeExpandedSheet() {
        _state.update { it.copy(isExpandedSheetOpen = false) }
    }

    /** Called while the Activity is still visible, immediately before the user leaves the app. */
    fun onHostActivityLeaving() {
        val current = _state.value
        if (current.isPlaying && current.backgroundPlaybackEnabled) {
            backgroundPlaybackRequested = true
            MediaEventLog.record("LIFECYCLE", "onHostActivityLeaving tab=${current.sourceTabId}")
            syncKeepAlive()
            if (current.dedicatedMediaTabId != current.sourceTabId) {
                requestAudioFocus()
            }
            syncService()
        }
    }

    /** Clears the background guard only after the browser Activity is visible again. */
    fun onHostActivityReturned() {
        backgroundPlaybackRequested = false
        syncKeepAlive()
    }

    fun applyPreferences(
        autoDetect: Boolean,
        backgroundPlayback: Boolean,
        showMiniControls: Boolean,
    ) {
        _state.update {
            it.copy(
                autoDetectEnabled = autoDetect,
                backgroundPlaybackEnabled = backgroundPlayback,
                showMiniControls = showMiniControls,
            )
        }
        syncKeepAlive()
        syncService()
    }

    fun onMediaDetected(
        tabId: Long,
        title: String,
        sourceUrl: String,
        sourceHost: String,
        isVideo: Boolean,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        isDrmOrLimited: Boolean = false,
        isEnded: Boolean = false,
    ) {
        if (!_state.value.autoDetectEnabled) return
        val previous = _state.value
        // Preserve a playing source when another tab only exposes a paused preview.
        if (previous.isPlaying && previous.sourceTabId != null && previous.sourceTabId != tabId && !isPlaying) return
        if (isPlaying && previous.isPlaying && previous.sourceTabId != null && previous.sourceTabId != tabId) {
            evalOnTab(previous.sourceTabId, mediaElementCommand("m.pause();"))
        }
        val cleanTitle = title.trim().ifBlank { sourceHost.ifBlank { "Media" } }
        val preserveBackgroundPlayback = !isEnded &&
            backgroundPlaybackRequested &&
            previous.backgroundPlaybackEnabled &&
            previous.isPlaying &&
            previous.sourceTabId == tabId &&
            previous.sourceUrl == sourceUrl &&
            !isPlaying
        val newStatus = when {
            isPlaying || preserveBackgroundPlayback -> MediaPlaybackStatus.PLAYING
            isEnded && previous.sourceTabId == tabId -> MediaPlaybackStatus.ENDED
            else -> MediaPlaybackStatus.PAUSED
        }
        if (isPlaying && (!previous.isPlaying || previous.sourceTabId != tabId)) requestAudioFocus()
        if (newStatus == MediaPlaybackStatus.ENDED) abandonAudioFocus()

        _state.update { cur ->
            val itemId = "$tabId|$sourceUrl"
            val updatedQueue = if (cur.queue.none { it.id == itemId }) {
                (cur.queue + MediaQueueItem(
                    id = itemId,
                    title = cleanTitle,
                    sourceHost = sourceHost,
                    sourceUrl = sourceUrl,
                    sourceTabId = tabId,
                    isVideo = isVideo,
                    durationMs = durationMs.coerceAtLeast(0L),
                )).takeLast(30)
            } else {
                cur.queue.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            title = cleanTitle,
                            durationMs = durationMs.coerceAtLeast(item.durationMs),
                        )
                    } else {
                        item
                    }
                }
            }
            val queueIdx = updatedQueue.indexOfFirst { it.id == itemId }
            cur.copy(
                status = if (
                    preserveBackgroundPlayback &&
                    cur.sourceTabId == tabId &&
                    cur.sourceUrl == sourceUrl
                ) MediaPlaybackStatus.PLAYING else newStatus,
                title = cleanTitle,
                sourceHost = sourceHost,
                sourceUrl = sourceUrl,
                sourceTabId = tabId,
                isVideo = isVideo,
                // Hidden-page probes can briefly report an old/zero position as well as paused.
                positionMs = if (preserveBackgroundPlayback) {
                    maxOf(cur.positionMs, positionMs.coerceAtLeast(0L))
                } else {
                    positionMs.coerceAtLeast(0L)
                },
                durationMs = durationMs.coerceAtLeast(0L),
                supportsSeek = durationMs > 0L && !isDrmOrLimited,
                isDrmOrLimited = isDrmOrLimited,
                errorMessage = "",
                queue = updatedQueue,
                currentQueueIndex = queueIdx,
            )
        }
        syncKeepAlive()
        if (previous.status != _state.value.status ||
            previous.sourceTabId != _state.value.sourceTabId ||
            previous.title != _state.value.title ||
            abs(previous.positionMs - _state.value.positionMs) >= 4_000L ||
            previous.durationMs != _state.value.durationMs
        ) syncService()
    }

    /** Stops advertising playback only when a missing media element is confirmed in the foreground. */
    fun onMediaUnavailable(tabId: Long) {
        val current = _state.value
        if (current.sourceTabId != tabId || !current.isActive) return

        // WebView/YouTube can temporarily stop exposing its media element as Android backgrounds
        // the Activity. Keep the source and MediaSession so the lock-screen Resume action remains
        // available; a later user-initiated play can still target the retained WebView.
        if (backgroundPlaybackRequested && current.backgroundPlaybackEnabled) {
            // A backgrounded WebView can temporarily stop answering DOM probes while its HTML5
            // media pipeline continues playing. Do not publish PAUSED or release audio focus here:
            // the foreground media service must retain PLAYING state and its playback wake lock
            // until the Activity returns and a real foreground probe can confirm playback state.
            syncService()
            return
        }

        abandonAudioFocus()
        _state.update {
            it.copy(
                status = MediaPlaybackStatus.ENDED,
                sourceTabId = null,
                positionMs = 0L,
                durationMs = 0L,
                supportsSeek = false,
            )
        }
        syncKeepAlive()
        syncService()
    }

    /**
     * Requests playback on the GeckoView MediaSession without optimistically setting
     * [MediaPlaybackStatus.PLAYING]. GeckoView MediaSession delegate callbacks
     * ([onNativeMediaPlay]/[onNativeMediaPause]/[onNativeMediaStop]) are the single
     * authoritative owner of playing/paused UI state.
     */
    fun play(caller: String = "unknown") {
        val cur = _state.value
        val tabId = cur.sourceTabId ?: run {
            MediaEventLog.record("CTRL", "play ignored (no sourceTabId) caller=$caller")
            return
        }
        val targetSession = sessionProvider?.invoke(tabId)
        if (targetSession == null) {
            playRequestSeq.incrementAndGet()
            MediaEventLog.record("CTRL", "play failed (no session) caller=$caller tab=$tabId")
            setError("Media tab is unavailable")
            return
        }
        val token = playRequestSeq.incrementAndGet()
        resumeOnAudioFocusGain = false
        manuallyPaused = false
        MediaEventLog.record("CTRL", "play caller=$caller tab=$tabId status=${cur.status}")
        if (cur.errorMessage.isNotEmpty() || cur.status == MediaPlaybackStatus.ERROR || cur.status == MediaPlaybackStatus.ENDED) {
            _state.update { it.copy(status = MediaPlaybackStatus.LOADING, errorMessage = "") }
        }
        syncKeepAlive()
        syncService()

        runOnMain {
            try {
                if (cur.backgroundPlaybackEnabled || cur.dedicatedMediaTabId == tabId) {
                    targetSession.setKeepAwakeForBackgroundMedia(true)
                }
                targetSession.playMedia(
                    onNoMediaFound = {
                        MediaEventLog.record("CTRL", "noPlayableMedia tab=$tabId caller=$caller")
                        if (playRequestSeq.get() == token) {
                            noPlayableMediaListener?.invoke(tabId)
                        }
                    },
                )
            } catch (err: Throwable) {
                logWarning("Failed to invoke media play() on GeckoView session", err)
                MediaEventLog.record("CTRL", "play threw caller=$caller tab=$tabId err=${err.javaClass.simpleName}")
                if (playRequestSeq.get() == token) {
                    setError(err.message?.takeIf { it.isNotBlank() } ?: "Unable to resume playback")
                }
            }
        }
    }

    fun onNativeMediaPlay(tabId: Long) {
        val prev = _state.value
        val prevTabId = prev.sourceTabId
        val dedicatedId = prev.dedicatedMediaTabId
        MediaEventLog.record("NATIVE", "onPlay tab=$tabId prev=${prev.status} ded=$dedicatedId")
        updateSoundSource(tabId = tabId, isPlaying = true, isMediaTab = tabId == dedicatedId)
        if (dedicatedId != null && tabId != dedicatedId) {
            return
        }
        if (prevTabId != null && prevTabId != tabId && prev.isPlaying) {
            // Pause competing tab so only one authoritative MediaSession holds audio output.
            runOnMain {
                runCatching { sessionProvider?.invoke(prevTabId)?.pauseMedia() }
            }
        }
        manuallyPaused = false
        if (dedicatedId != tabId && !hasAudioFocus && !isHandlingFocusChange) {
            requestAudioFocus()
        }
        val savedFeatures = savedFeaturesFor(tabId)
        _state.update {
            val switchingTab = it.sourceTabId != tabId
            it.copy(
                sourceTabId = tabId,
                status = MediaPlaybackStatus.PLAYING,
                supportsNext = savedFeatures?.supportsNext ?: if (switchingTab) false else it.supportsNext,
                supportsPrevious = savedFeatures?.supportsPrev ?: if (switchingTab) false else it.supportsPrevious,
                supportsSeek = savedFeatures?.supportsSeek ?: if (switchingTab) true else it.supportsSeek,
                errorMessage = "",
            )
        }
        syncKeepAlive()
        syncService()
    }

    fun onNativeMediaPause(tabId: Long) {
        val prev = _state.value
        MediaEventLog.record("NATIVE", "onPause tab=$tabId prev=${prev.status} src=${prev.sourceTabId}")
        if (synchronized(sourcesLock) { trackedSources.containsKey(tabId) }) {
            updateSoundSource(tabId = tabId, isPlaying = false)
        }
        if (prev.sourceTabId == tabId && prev.status != MediaPlaybackStatus.PAUSED && prev.status != MediaPlaybackStatus.IDLE) {
            _state.update { it.copy(status = MediaPlaybackStatus.PAUSED) }
            syncKeepAlive()
            syncService()
        }
    }

    /**
     * Handles GeckoView MediaSession.Delegate.onDeactivated().
     * GeckoView may deactivate a MediaSession during background/screen-off lifecycle
     * transitions or player-view reattachment; do NOT flip PLAYING to PAUSED while
     * background playback is active or the tab is hosted in the dedicated Media Player.
     */
    fun onNativeMediaDeactivated(tabId: Long) {
        val current = _state.value
        MediaEventLog.record(
            "NATIVE",
            "onDeactivated tab=$tabId status=${current.status} ded=${current.dedicatedMediaTabId} bg=$backgroundPlaybackRequested",
        )
        if (current.dedicatedMediaTabId != tabId &&
            !(backgroundPlaybackRequested && current.backgroundPlaybackEnabled && current.sourceTabId == tabId && current.isPlaying)
        ) {
            removeSoundSource(tabId)
        }
        if (current.sourceTabId != tabId) return
        if ((backgroundPlaybackRequested && current.backgroundPlaybackEnabled && current.isPlaying) ||
            (current.dedicatedMediaTabId == tabId && current.isPlaying)
        ) {
            syncKeepAlive()
            syncService()
            return
        }
        if (current.isPlaying) {
            _state.update { it.copy(status = MediaPlaybackStatus.PAUSED) }
            syncKeepAlive()
            syncService()
        }
    }

    /** Safely stops playback and releases locks/service when the source media tab is closed. */
    fun onTabClosed(tabId: Long) {
        removeSoundSource(tabId)
        removeTabFeatures(tabId)
        if (_state.value.sourceTabId == tabId || _state.value.dedicatedMediaTabId == tabId) {
            stop(caller = "tab_closed")
        }
    }

    fun onNativeMediaStop(tabId: Long) {
        val cur = _state.value
        MediaEventLog.record(
            "NATIVE",
            "onStop tab=$tabId status=${cur.status} ded=${cur.dedicatedMediaTabId}",
        )
        val keepDedicated = cur.dedicatedMediaTabId == tabId
        if (keepDedicated) {
            updateSoundSource(tabId = tabId, isPlaying = false, isMediaTab = true)
        } else {
            removeSoundSource(tabId)
        }
        if (cur.sourceTabId == tabId) {
            abandonAudioFocus()
            _state.update {
                it.copy(
                    status = if (keepDedicated) MediaPlaybackStatus.PAUSED else MediaPlaybackStatus.IDLE,
                    positionMs = 0L,
                    supportsPrevious = if (keepDedicated) it.supportsPrevious else false,
                    supportsNext = if (keepDedicated) it.supportsNext else false,
                    artworkBitmap = if (keepDedicated) it.artworkBitmap else null,
                )
            }
            syncKeepAlive()
            syncService()
        }
    }

    fun onNativeMediaPosition(tabId: Long, positionMs: Long, durationMs: Long) {
        if (_state.value.sourceTabId == tabId) {
            val prevPos = _state.value.positionMs
            val prevDur = _state.value.durationMs
            val safePos = positionMs.coerceAtLeast(0L)
            val nextDur = if (durationMs > 0L) durationMs else prevDur
            _state.update {
                it.copy(
                    positionMs = safePos,
                    durationMs = nextDur,
                )
            }
            if (prevDur != nextDur || abs(prevPos - safePos) >= 10_000L) {
                MediaEventLog.record(
                    "NATIVE",
                    "onPosition tab=$tabId pos=${safePos / 1000}s dur=${nextDur / 1000}s",
                )
            }
            if (abs(prevPos - safePos) >= 2_000L || prevDur != durationMs) {
                syncService()
            }
        }
    }

    fun onNativeMediaFeatures(
        tabId: Long,
        supportsNext: Boolean,
        supportsPrev: Boolean,
        supportsSeek: Boolean,
    ) {
        val prevSaved = savedFeaturesFor(tabId)
        saveTabFeatures(
            tabId = tabId,
            supportsNext = supportsNext,
            supportsPrev = supportsPrev,
            supportsSeek = supportsSeek,
        )
        val current = _state.value
        if (current.sourceTabId != null && current.sourceTabId != tabId) {
            if (prevSaved?.supportsNext != supportsNext ||
                prevSaved.supportsPrev != supportsPrev ||
                prevSaved.supportsSeek != supportsSeek
            ) {
                MediaEventLog.record(
                    "NATIVE",
                    "onFeatures cached tab=$tabId next=$supportsNext prev=$supportsPrev seek=$supportsSeek",
                )
            }
            return
        }
        val changed = current.supportsNext != supportsNext ||
            current.supportsPrevious != supportsPrev ||
            current.supportsSeek != supportsSeek
        _state.update {
            it.copy(
                supportsNext = supportsNext,
                supportsPrevious = supportsPrev,
                supportsSeek = supportsSeek,
            )
        }
        if (changed) {
            MediaEventLog.record(
                "NATIVE",
                "onFeatures tab=$tabId next=$supportsNext prev=$supportsPrev seek=$supportsSeek",
            )
        }
        syncService()
    }

    fun onNativeMediaMetadata(
        tabId: Long,
        title: String,
        pageUrl: String,
        pageTitle: String,
        artist: String = "",
        artworkBitmap: Bitmap? = null,
    ) {
        val host = com.example.browser.UrlUtils.displayHostOrUrl(pageUrl)
        val cleanTitle = title.ifBlank { pageTitle }.ifBlank { host.ifBlank { "Browser Media" } }
        val dedicatedId = _state.value.dedicatedMediaTabId
        updateSoundSource(
            tabId = tabId,
            host = host,
            title = cleanTitle,
            isMediaTab = tabId == dedicatedId,
        )
        if (dedicatedId != null && tabId != dedicatedId) {
            return
        }
        val savedFeatures = savedFeaturesFor(tabId)
        _state.update {
            val switchingTab = it.sourceTabId != tabId
            it.copy(
                sourceTabId = tabId,
                title = cleanTitle,
                artist = artist.ifBlank { if (switchingTab) "" else it.artist },
                artworkBitmap = artworkBitmap ?: if (switchingTab) null else it.artworkBitmap,
                sourceUrl = pageUrl.ifBlank { it.sourceUrl },
                sourceHost = host.ifBlank { it.sourceHost },
                supportsNext = savedFeatures?.supportsNext ?: if (switchingTab) false else it.supportsNext,
                supportsPrevious = savedFeatures?.supportsPrev ?: if (switchingTab) false else it.supportsPrevious,
                supportsSeek = savedFeatures?.supportsSeek ?: if (switchingTab) true else it.supportsSeek,
            )
        }
        syncService()
    }

    /**
     * Parses the JSON payload from [buildPlayCommandScript] or [buildReadPlayResultScript].
     * Returns true when a JS Promise is still pending and should be polled shortly afterwards.
     */
    internal fun handlePlayScriptResult(token: Long, rawJson: String?): Boolean {
        if (playRequestSeq.get() != token || rawJson.isNullOrBlank() || rawJson == "null") {
            return false
        }
        val unwrapped = unwrapJsString(rawJson)
        if (extractJsonBoolean(unwrapped, "found") == false) {
            setError("No playable media found in this tab")
            return false
        }
        if (extractJsonBoolean(unwrapped, "ended") == true) {
            abandonAudioFocus()
            _state.update { it.copy(status = MediaPlaybackStatus.ENDED, errorMessage = "") }
            syncKeepAlive()
            syncService()
            return false
        }
        if (extractJsonBoolean(unwrapped, "ok") == false) {
            val errName = extractJsonString(unwrapped, "errorName")
            val errMsg = extractJsonString(unwrapped, "errorMessage")
            val detail = listOfNotNull(
                errName.takeIf { it.isNotBlank() },
                errMsg.takeIf { it.isNotBlank() && it != errName },
            ).joinToString(": ").ifBlank { "Playback blocked by browser" }
            setError(detail)
            return false
        }
        if (extractJsonBoolean(unwrapped, "pending") == true) {
            return true
        }
        if (extractJsonBoolean(unwrapped, "hasPromise") == true &&
            extractJsonBoolean(unwrapped, "ok") == null
        ) {
            return true
        }
        return false
    }

    fun pause(caller: String = "unknown") {
        pauseInternal(fromTransientFocusLoss = false, caller = caller)
    }

    private fun pauseInternal(fromTransientFocusLoss: Boolean, caller: String) {
        playRequestSeq.incrementAndGet()
        if (!fromTransientFocusLoss) {
            resumeOnAudioFocusGain = false
            manuallyPaused = true
        }
        val cur = _state.value
        val tabId = cur.sourceTabId
        MediaEventLog.record(
            "CTRL",
            "pause caller=$caller tab=$tabId prev=${cur.status} transient=$fromTransientFocusLoss",
        )
        if (tabId != null) {
            runOnMain {
                runCatching { sessionProvider?.invoke(tabId)?.pauseMedia() }
            }
        }
        _state.update {
            if (it.status == MediaPlaybackStatus.PLAYING || it.status == MediaPlaybackStatus.LOADING) {
                it.copy(status = MediaPlaybackStatus.PAUSED)
            } else {
                it
            }
        }
        syncKeepAlive()
        syncService()
    }

    fun togglePlayPause(caller: String = "unknown") {
        val currentlyPlaying = _state.value.isPlaying
        MediaEventLog.record("CTRL", "togglePlayPause caller=$caller isPlaying=$currentlyPlaying")
        if (currentlyPlaying) pause(caller = "$caller/toggle") else play(caller = "$caller/toggle")
    }

    fun seekTo(positionMs: Long) {
        val cur = _state.value
        val clamped = if (cur.durationMs > 0L) positionMs.coerceIn(0L, cur.durationMs) else positionMs.coerceAtLeast(0L)
        val tabId = cur.sourceTabId
        if (tabId != null && cur.supportsSeek) {
            runOnMain {
                runCatching { sessionProvider?.invoke(tabId)?.seekMediaTo(clamped) }
            }
        }
        _state.update { it.copy(positionMs = clamped) }
        syncService()
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val tabId = _state.value.sourceTabId
        if (tabId != null) {
            evalOnTab(tabId, mediaElementCommand("m.playbackRate=$clamped;"))
        }
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun skipNext() {
        val cur = _state.value
        if (cur.canSkipNext) {
            playQueueItemAt(cur.currentQueueIndex + 1)
            return
        }
        val tabId = cur.sourceTabId
        if (tabId == null) {
            MediaEventLog.record("SKIP", "next no_source")
            return
        }
        runOnMain {
            val session = sessionProvider?.invoke(tabId)
            if (session == null) {
                MediaEventLog.record("SKIP", "next no_session tab=$tabId")
            } else {
                runCatching { session.nextTrackMedia() }
                    .onFailure { err ->
                        MediaEventLog.record("SKIP", "next error tab=$tabId err=${err.javaClass.simpleName}")
                    }
            }
        }
    }

    fun skipPrevious() {
        val cur = _state.value
        if (cur.canSkipPrevious) {
            playQueueItemAt(cur.currentQueueIndex - 1)
            return
        }
        val tabId = cur.sourceTabId
        if (tabId == null) {
            MediaEventLog.record("SKIP", "prev no_source")
            return
        }
        runOnMain {
            val session = sessionProvider?.invoke(tabId)
            if (session == null) {
                MediaEventLog.record("SKIP", "prev no_session tab=$tabId")
            } else {
                runCatching { session.previousTrackMedia() }
                    .onFailure { err ->
                        MediaEventLog.record("SKIP", "prev error tab=$tabId err=${err.javaClass.simpleName}")
                    }
            }
        }
    }

    fun playQueueItemAt(index: Int) {
        val cur = _state.value
        val item = cur.queue.getOrNull(index) ?: return
        _state.update {
            it.copy(
                title = item.title,
                sourceHost = item.sourceHost,
                sourceUrl = item.sourceUrl,
                sourceTabId = item.sourceTabId,
                isVideo = item.isVideo,
                positionMs = 0L,
                durationMs = item.durationMs,
                currentQueueIndex = index,
                status = MediaPlaybackStatus.LOADING,
                errorMessage = "",
            )
        }
        play(caller = "queue")
    }

    fun setError(message: String) {
        _state.update {
            it.copy(
                status = MediaPlaybackStatus.ERROR,
                errorMessage = message.take(200),
            )
        }
        syncKeepAlive()
        syncService()
    }

    fun stop(caller: String = "unknown") {
        playRequestSeq.incrementAndGet()
        resumeOnAudioFocusGain = false
        manuallyPaused = false
        backgroundPlaybackRequested = false
        val tabId = _state.value.sourceTabId
        MediaEventLog.record("CTRL", "stop caller=$caller tab=$tabId")
        if (tabId != null) {
            runOnMain {
                runCatching { sessionProvider?.invoke(tabId)?.stopMedia() }
            }
        }
        val nextSources = synchronized(sourcesLock) {
            if (tabId != null) trackedSources.remove(tabId)
            val ded = _state.value.dedicatedMediaTabId
            if (ded != null) trackedSources.remove(ded)
            snapshotSoundSourcesLocked(null)
        }
        abandonAudioFocus()
        _state.update {
            it.copy(
                status = MediaPlaybackStatus.IDLE,
                title = "",
                artist = "",
                artworkBitmap = null,
                sourceHost = "",
                sourceUrl = "",
                sourceTabId = null,
                dedicatedMediaTabId = null,
                positionMs = 0L,
                durationMs = 0L,
                supportsPrevious = false,
                supportsNext = false,
                errorMessage = "",
                isExpandedSheetOpen = false,
                soundSources = nextSources,
            )
        }
        syncKeepAlive()
        syncService()
    }

    /**
     * Associates a web tab moved into the Media Player with this controller without
     * reloading or losing playback position. When [startPaused] is true (e.g. app restart),
     * publishes the tab in PAUSED state so it never auto-plays unexpectedly.
     */
    fun attachDedicatedMediaTab(
        tabId: Long,
        title: String,
        url: String,
        startPaused: Boolean = false,
        preserveIfAlreadyPlaying: Boolean = true,
    ) {
        val current = _state.value
        val previousDedicatedId = current.dedicatedMediaTabId
        val alreadySamePlaying = preserveIfAlreadyPlaying && current.sourceTabId == tabId && current.isPlaying
        val nextStatus = when {
            startPaused -> MediaPlaybackStatus.PAUSED
            alreadySamePlaying -> MediaPlaybackStatus.PLAYING
            current.sourceTabId == tabId && current.isActive -> current.status
            else -> MediaPlaybackStatus.PAUSED
        }
        if (startPaused) {
            resumeOnAudioFocusGain = false
            manuallyPaused = true
        }
        val host = com.example.browser.UrlUtils.displayHostOrUrl(url)
        val cleanTitle = title.trim().ifBlank { host }
        val nextSources = synchronized(sourcesLock) {
            if (previousDedicatedId != null && previousDedicatedId != tabId) {
                val prev = trackedSources[previousDedicatedId]
                if (prev != null) {
                    if (prev.isPlaying) {
                        trackedSources[previousDedicatedId] = prev.copy(isMediaTab = false, isPlaying = false)
                    } else {
                        trackedSources.remove(previousDedicatedId)
                    }
                }
            }
            val existing = trackedSources[tabId]
            trackedSources[tabId] = SoundSourceItem(
                tabId = tabId,
                host = host.ifBlank { existing?.host.orEmpty() },
                title = cleanTitle.ifBlank { existing?.title.orEmpty() },
                isMediaTab = true,
                isPlaying = nextStatus == MediaPlaybackStatus.PLAYING,
                isMuted = existing?.isMuted ?: false,
            )
            snapshotSoundSourcesLocked(tabId)
        }
        val savedFeatures = savedFeaturesFor(tabId)
        _state.update {
            val sameTab = it.sourceTabId == tabId
            it.copy(
                sourceTabId = tabId,
                dedicatedMediaTabId = tabId,
                title = cleanTitle,
                sourceUrl = url,
                sourceHost = host,
                isVideo = true,
                status = nextStatus,
                positionMs = if (sameTab) it.positionMs else 0L,
                durationMs = if (sameTab) it.durationMs else 0L,
                supportsNext = savedFeatures?.supportsNext ?: if (sameTab) it.supportsNext else false,
                supportsPrevious = savedFeatures?.supportsPrev ?: if (sameTab) it.supportsPrevious else false,
                supportsSeek = savedFeatures?.supportsSeek ?: if (sameTab) it.supportsSeek else true,
                errorMessage = "",
                soundSources = nextSources,
            )
        }
        MediaEventLog.record(
            "PLAYER",
            "attachDedicatedMediaTab tab=$tabId status=$nextStatus startPaused=$startPaused",
        )
        syncKeepAlive()
        syncService()
    }

    /** Detaches the dedicated media tab when returned to the strip without deleting the tab. */
    fun detachDedicatedMediaTab(tabId: Long, pausePlayback: Boolean = true) {
        val current = _state.value
        MediaEventLog.record(
            "PLAYER",
            "detachDedicatedMediaTab tab=$tabId pause=$pausePlayback curSrc=${current.sourceTabId}",
        )
        if (pausePlayback && current.sourceTabId == tabId) {
            runOnMain {
                runCatching { sessionProvider?.invoke(tabId)?.pauseMedia() }
            }
        }
        val nextSources = synchronized(sourcesLock) {
            val prev = trackedSources[tabId]
            if (prev != null) {
                if (pausePlayback || !prev.isPlaying) {
                    trackedSources.remove(tabId)
                } else {
                    trackedSources[tabId] = prev.copy(isMediaTab = false)
                }
            }
            snapshotSoundSourcesLocked(
                current.dedicatedMediaTabId?.takeIf { it != tabId },
            )
        }
        if (current.sourceTabId == tabId || current.dedicatedMediaTabId == tabId) {
            playRequestSeq.incrementAndGet()
            resumeOnAudioFocusGain = false
            manuallyPaused = true
            backgroundPlaybackRequested = false
            abandonAudioFocus()
            _state.update {
                it.copy(
                    status = MediaPlaybackStatus.IDLE,
                    title = "",
                    artist = "",
                    artworkBitmap = null,
                    sourceHost = "",
                    sourceUrl = "",
                    sourceTabId = null,
                    dedicatedMediaTabId = null,
                    positionMs = 0L,
                    durationMs = 0L,
                    supportsPrevious = false,
                    supportsNext = false,
                    errorMessage = "",
                    isExpandedSheetOpen = false,
                    soundSources = nextSources,
                )
            }
            syncKeepAlive()
            syncService()
        } else {
            _state.update { it.copy(soundSources = nextSources) }
        }
    }

    private fun mediaElementCommand(command: String): String = """
        (function(){
            var yt=document.querySelector('.html5-main-video');
            var list=Array.prototype.slice.call(document.querySelectorAll('video,audio'));
            var m=list.find(function(x){return !x.paused&&!x.ended;})||
                  (yt&&yt.readyState>0?yt:null)||
                  list.find(function(x){return x.readyState>0&&!!(x.currentSrc||x.src);})||
                  yt||list[0];
            if(m){try{$command}catch(e){}}
        })();
    """.trimIndent()

    private fun evalOnTab(tabId: Long, script: String) {
        val session = sessionProvider?.invoke(tabId) ?: return
        runOnMain {
            try {
                session.evaluateScript(script, null)
            } catch (err: Throwable) {
                logWarning("Failed to evaluate media JS command", err)
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        val handler = mainHandler
        if (handler == null) {
            block()
        } else if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            handler.post(block)
        }
    }

    private fun syncKeepAlive() {
        val cur = _state.value
        val targetTabId = cur.sourceTabId.takeIf { tabId ->
            cur.backgroundPlaybackEnabled && (
                cur.isPlaying ||
                    cur.dedicatedMediaTabId == tabId ||
                    (backgroundPlaybackRequested && cur.isActive)
                )
        }
        val prevTabId = lastKeepAliveTabId
        if (prevTabId != null && prevTabId != targetTabId) {
            keepAliveListener?.invoke(prevTabId, false)
        }
        if (targetTabId != null) {
            keepAliveListener?.invoke(targetTabId, true)
        }
        lastKeepAliveTabId = targetTabId
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        try {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                    .also { focusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(focusChangeListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
            hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            MediaEventLog.record("AUDIO_FOCUS", "request result=$result")
        } catch (err: Throwable) {
            MediaEventLog.record("AUDIO_FOCUS", "request failed: ${err.javaClass.simpleName}")
        }
    }

    private fun abandonAudioFocus() {
        hasAudioFocus = false
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
            MediaEventLog.record("AUDIO_FOCUS", "abandon")
        } catch (_: Throwable) {
        }
    }

    internal fun onServiceStopped() {
        serviceStartRequested = false
        lastServiceSyncSignature = null
    }

    /**
     * Coordinates [BrowserMediaService] without ever calling [Context.stopService].
     * Calling stopService() after startForegroundService() before the service calls
     * startForeground() throws ForegroundServiceDidNotStartInTimeException on Android 12+.
     * Instead, stops are debounced and delivered as [BrowserMediaService.ACTION_SELF_STOP]
     * so the service promotes to foreground first and stops itself cleanly.
     */
    internal fun syncService() {
        val cur = _state.value
        val shouldKeepAlive = cur.shouldKeepServiceAlive
        val handler = mainHandler
        if (shouldKeepAlive) {
            pendingStopRunnable?.let { pending ->
                handler?.removeCallbacks(pending)
                pendingStopRunnable = null
                MediaEventLog.record("SERVICE", "pending stop cancelled (alive again)")
            }
            val signature = buildString {
                append(cur.status).append('|')
                append(cur.sourceTabId).append('|')
                append(cur.dedicatedMediaTabId).append('|')
                append(cur.title.hashCode()).append('|')
                append(cur.artist.hashCode()).append('|')
                append(cur.durationMs).append('|')
                append(cur.supportsSeek).append('|')
                append(cur.supportsPrevious).append('|')
                append(cur.supportsNext).append('|')
                append(cur.canSkipPrevious).append('|')
                append(cur.canSkipNext).append('|')
                append(cur.positionMs / 5_000L)
            }
            val alive = serviceStartRequested || isServiceRunningProvider()
            if (!alive || signature != lastServiceSyncSignature) {
                lastServiceSyncSignature = signature
                serviceStartRequested = true
                dispatchServiceAction(
                    action = BrowserMediaService.ACTION_SYNC,
                    reason = "sync status=${cur.status} tab=${cur.sourceTabId} ded=${cur.dedicatedMediaTabId}",
                )
            }
        } else {
            lastServiceSyncSignature = null
            if (!serviceStartRequested && !isServiceRunningProvider()) {
                return
            }
            if (pendingStopRunnable != null) {
                return
            }
            val stopTask = Runnable {
                pendingStopRunnable = null
                if (_state.value.shouldKeepServiceAlive) {
                    MediaEventLog.record("SERVICE", "debounced stop skipped (alive again)")
                    return@Runnable
                }
                if (serviceStartRequested || isServiceRunningProvider()) {
                    serviceStartRequested = false
                    dispatchServiceAction(
                        action = BrowserMediaService.ACTION_SELF_STOP,
                        reason = "debounced_self_stop",
                    )
                }
            }
            pendingStopRunnable = stopTask
            MediaEventLog.record("SERVICE", "schedule stop in ${serviceStopDebounceMs}ms")
            if (handler != null) {
                handler.postDelayed(stopTask, serviceStopDebounceMs)
            } else {
                stopTask.run()
            }
        }
    }

    private fun dispatchServiceAction(action: String, reason: String) {
        val customDispatcher = serviceActionDispatcher
        if (customDispatcher != null) {
            MediaEventLog.record("SERVICE", "dispatch $action ($reason)")
            customDispatcher(action, Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            return
        }
        val ctx = appContext ?: return
        try {
            val intent = Intent(ctx, BrowserMediaService::class.java).apply {
                this.action = action
            }
            MediaEventLog.record("SERVICE", "start $action ($reason)")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(intent)
            } else {
                ctx.startService(intent)
            }
        } catch (err: Throwable) {
            val msg = "${err.javaClass.simpleName}: ${err.message.orEmpty().take(120)}"
            MediaEventLog.record("SERVICE", "start FAIL $action: $msg")
            logWarning("Failed to dispatch BrowserMediaService action=$action", err)
            if (action == BrowserMediaService.ACTION_SYNC) {
                serviceStartRequested = false
                lastServiceSyncSignature = null
            }
        }
    }

    private fun logWarning(message: String, err: Throwable) {
        runCatching { Log.w(TAG, message, err) }
    }

    companion object {
        private const val TAG = "BrowserMediaController"
        private const val PLAY_RESULT_POLL_DELAY_MS = 450L
        internal const val SERVICE_STOP_DEBOUNCE_MS = 2_000L
        val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

        @Volatile
        private var sharedInstance: BrowserMediaController? = null

        fun getInstance(context: Context): BrowserMediaController {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: BrowserMediaController(context).also { sharedInstance = it }
            }
        }

        fun formatTimeMs(ms: Long): String {
            val totalSec = (ms.coerceAtLeast(0L)) / 1000L
            val h = totalSec / 3600L
            val m = (totalSec % 3600L) / 60L
            val s = totalSec % 60L
            return if (h > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", h, m, s)
            } else {
                String.format(Locale.US, "%d:%02d", m, s)
            }
        }

        /**
         * Fallback for site-managed playlists when the browser queue has no adjacent media item.
         * This is deliberately scoped to YouTube controls; it does not guess controls on arbitrary
         * websites or bypass cross-origin iframe restrictions.
         */
        /**
         * Returns true when GeckoView MediaSession.nextTrack()/previousTrack() should be invoked
         * directly (only when a session is active AND the page explicitly reported that feature).
         */
        internal fun shouldUseMediaSessionSkip(
            hasMediaSession: Boolean,
            featureSupported: Boolean,
        ): Boolean = hasMediaSession && featureSupported

        /** Parses the boolean JS result returned by [buildPageTrackNavigationScript]. */
        internal fun didPageTrackNavigationSucceed(rawResult: String?): Boolean =
            rawResult?.trim()?.trim('"', '\'') == "true"

        fun buildPageTrackNavigationScript(next: Boolean): String {
            val selectors = if (next) {
                """[".ytp-next-button", "ytmusic-player-bar #next-button"]"""
            } else {
                """[".ytp-prev-button", "ytmusic-player-bar #previous-button"]"""
            }
            return """
                (function(){
                    var host=(location.hostname||'').toLowerCase();
                    var isYouTube=host==='youtube.com'||host.endsWith('.youtube.com');
                    if(!isYouTube) return false;
                    var candidates=$selectors;
                    for(var i=0;i<candidates.length;i++){
                        var control=document.querySelector(candidates[i]);
                        if(!control) continue;
                        if(control.disabled||control.getAttribute('aria-disabled')==='true') continue;
                        control.click();
                        return true;
                    }
                    return false;
                })();
            """.trimIndent()
        }

        /**
         * JavaScript snippet injected on demand to inspect the active page's primary HTML5
         * <video>/<audio> element. Does not bypass DRM or cross-origin iframe security boundaries.
         */
        fun buildProbeScript(): String = """
            (function(){
                var list=Array.prototype.slice.call(document.querySelectorAll('video,audio'));
                if(!list.length) return JSON.stringify({found:false});
                var playing=list.filter(function(x){return !x.paused&&!x.ended;});
                var ready=list.filter(function(x){return x.readyState>0||!!(x.currentSrc||x.src);});
                // Prefer audible active video first (including MSE/blob-backed YouTube video),
                // then other active media, then a ready video/audio element.
                var el=playing.find(function(x){return x.tagName.toLowerCase()==='video'&&!x.muted;})||
                       playing.find(function(x){return !x.muted;})||
                       playing[0]||
                       ready.find(function(x){return x.tagName.toLowerCase()==='video';})||
                       ready[0]||list[0];
                if(!el) return JSON.stringify({found:false});
                var dur=isFinite(el.duration)?Math.round(el.duration*1000):0;
                var pos=isFinite(el.currentTime)?Math.round(el.currentTime*1000):0;
                var sessionTitle='';
                try {
                    sessionTitle=navigator.mediaSession&&navigator.mediaSession.metadata
                        ?(navigator.mediaSession.metadata.title||''):'';
                } catch(e) {}
                return JSON.stringify({
                    found:true,
                    isVideo:el.tagName.toLowerCase()==='video',
                    playing:!el.paused&&!el.ended,
                    ended:!!el.ended,
                    title:sessionTitle||document.title||'',
                    posMs:pos,
                    durMs:dur,
                    readyState:el.readyState||0,
                    networkState:el.networkState||0,
                    currentSrc:el.currentSrc||el.src||'',
                    muted:!!el.muted,
                    drm:!!el.mediaKeys,
                    mediaCount:list.length
                });
            })();
        """.trimIndent()

        fun buildPlayCommandScript(): String = """
            (function(){
                var yt=document.querySelector('.html5-main-video');
                var list=Array.prototype.slice.call(document.querySelectorAll('video,audio'));
                var m=list.find(function(x){return !x.paused&&!x.ended;})||
                      (yt&&yt.readyState>0?yt:null)||
                      list.find(function(x){return x.readyState>0&&!!(x.currentSrc||x.src);})||
                      yt||list[0];
                if(!m){
                    window.__tsLastPlayResult={found:false};
                    return JSON.stringify(window.__tsLastPlayResult);
                }
                if(m.ended){
                    window.__tsLastPlayResult={found:true,ended:true,ok:false};
                    return JSON.stringify(window.__tsLastPlayResult);
                }
                window.__tsLastPlayResult={found:true,pending:true,muted:!!m.muted};
                try{
                    var p=m.play();
                    if(p&&typeof p.then==='function'){
                        p.then(function(){
                            window.__tsLastPlayResult={found:true,ok:!m.paused,paused:!!m.paused,ended:!!m.ended,muted:!!m.muted,errorName:m.paused?'Paused':'',errorMessage:m.paused?'Player paused immediately':''};
                        },function(e){
                            window.__tsLastPlayResult={found:true,ok:false,paused:true,ended:!!m.ended,muted:!!m.muted,errorName:(e&&e.name)||'PlayRejected',errorMessage:(e&&e.message)||'Playback rejected'};
                        });
                        return JSON.stringify({found:true,hasPromise:true,pending:true,muted:!!m.muted});
                    }
                    window.__tsLastPlayResult={found:true,ok:!m.paused,paused:!!m.paused,ended:!!m.ended,muted:!!m.muted};
                    return JSON.stringify(window.__tsLastPlayResult);
                }catch(e){
                    window.__tsLastPlayResult={found:true,ok:false,errorName:(e&&e.name)||'Error',errorMessage:(e&&e.message)||'Playback failed'};
                    return JSON.stringify(window.__tsLastPlayResult);
                }
            })();
        """.trimIndent()

        fun buildReadPlayResultScript(): String =
            "JSON.stringify(window.__tsLastPlayResult || null);"

        private fun unwrapJsString(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.length >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
                return trimmed.substring(1, trimmed.length - 1)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\")
                    .replace("\\n", "\n")
            }
            return trimmed
        }

        private fun extractJsonBoolean(json: String, key: String): Boolean? {
            val match = Regex("\"$key\"\\s*:\\s*(true|false)").find(json) ?: return null
            return match.groupValues[1] == "true"
        }

        private fun extractJsonString(json: String, key: String): String {
            val match = Regex("\"$key\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"").find(json) ?: return ""
            return match.groupValues[1]
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
        }
    }
}
