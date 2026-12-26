package com.example.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.example.MainActivity
import com.example.R

/**
 * Exposes platform MediaSession playback actions and compact notification controls
 * strictly for capabilities supported by the active GeckoView MediaSession or queue.
 */
internal object BrowserMediaSessionActionPolicy {
    fun showPrevious(state: BrowserMediaUiState): Boolean =
        state.canSkipPrevious || state.supportsPrevious || state.dedicatedMediaTabId != null

    fun showNext(state: BrowserMediaUiState): Boolean =
        state.canSkipNext || state.supportsNext || state.dedicatedMediaTabId != null

    fun actionsFor(state: BrowserMediaUiState): Long {
        var actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP
        if (showPrevious(state)) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (showNext(state)) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (state.supportsSeek && state.durationMs > 0L) {
            actions = actions or PlaybackState.ACTION_SEEK_TO
        }
        return actions
    }
}

/**
 * Foreground MediaPlayback service publishing platform MediaSession & lock-screen controls
 * synced with BrowserMediaController (no extra dependencies required).
 */
class BrowserMediaService : Service() {

    private var mediaSession: MediaSession? = null
    private var playbackWakeLock: PowerManager.WakeLock? = null
    private var playbackWifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        MediaEventLog.record("SERVICE", "onCreate")
        ensureChannel()
        mediaSession = MediaSession(this, "TrueSeekrMediaSession").apply {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                setFlags(
                    MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS,
                )
            }
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    BrowserMediaController.getInstance(this@BrowserMediaService).play(caller = "media_session")
                }

                override fun onPause() {
                    BrowserMediaController.getInstance(this@BrowserMediaService).pause(caller = "media_session")
                }

                override fun onSkipToNext() {
                    BrowserMediaController.getInstance(this@BrowserMediaService).skipNext()
                }

                override fun onSkipToPrevious() {
                    BrowserMediaController.getInstance(this@BrowserMediaService).skipPrevious()
                }

                override fun onStop() {
                    BrowserMediaController.getInstance(this@BrowserMediaService).stop(caller = "media_session")
                }

                override fun onSeekTo(pos: Long) {
                    BrowserMediaController.getInstance(this@BrowserMediaService).seekTo(pos)
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_SYNC
        val controller = BrowserMediaController.getInstance(this)
        MediaEventLog.record("SERVICE", "onStartCommand action=$action")
        when (action) {
            ACTION_TOGGLE -> controller.togglePlayPause(caller = "notification")
            ACTION_PREV -> controller.skipPrevious()
            ACTION_NEXT -> controller.skipNext()
            ACTION_STOP -> {
                controller.stop(caller = "notification_stop")
                promoteToForegroundSafely(buildNotification(controller.state.value), reason = "ACTION_STOP")
                stopSelfCleanly(controller)
                return START_NOT_STICKY
            }
            ACTION_SELF_STOP -> {
                val state = controller.state.value
                promoteToForegroundSafely(buildNotification(state), reason = "ACTION_SELF_STOP")
                if (!state.shouldKeepServiceAlive) {
                    stopSelfCleanly(controller)
                    return START_NOT_STICKY
                }
                MediaEventLog.record("SERVICE", "self-stop aborted: alive again")
            }
        }

        val state = controller.state.value
        if (!state.shouldKeepServiceAlive) {
            promoteToForegroundSafely(buildNotification(state), reason = "inactive_self_stop")
            stopSelfCleanly(controller)
            return START_NOT_STICKY
        }

        syncPlaybackLocks(keepAwake = state.isPlaying)
        updateSession(state)
        val notification = buildNotification(state)
        return if (promoteToForegroundSafely(notification, reason = "active_sync")) {
            START_STICKY
        } else {
            stopSelfCleanly(controller)
            START_NOT_STICKY
        }
    }

    private fun stopSelfCleanly(controller: BrowserMediaController) {
        releasePlaybackLocks()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        controller.onServiceStopped()
        MediaEventLog.record("SERVICE", "stopSelfCleanly")
        stopSelf()
    }

    private fun promoteToForegroundSafely(notification: Notification, reason: String): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        MediaEventLog.record("SERVICE", "startForeground ok ($reason)")
        true
    } catch (err: Throwable) {
        val state = BrowserMediaController.getInstance(this).state.value
        val stack = err.stackTrace.take(3).joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        val sanitizedMessage = err.message.orEmpty()
            .replace(Regex("https?://\\S+"), "<url>")
            .take(80)
        MediaEventLog.record(
            "SERVICE",
            "startForeground FAIL reason=$reason running=$isRunning status=${state.status} tab=${state.sourceTabId} ded=${state.dedicatedMediaTabId} err=${err.javaClass.simpleName}:$sanitizedMessage at=$stack",
        )
        Log.w(TAG, "Unable to start media foreground service ($reason)", err)
        false
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
        MediaEventLog.record("SERVICE", "onDestroy")
        BrowserMediaController.getInstance(this).onServiceStopped()
        releasePlaybackLocks()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    /** Hold lightweight CPU & Wi-Fi locks strictly while background GeckoView audio is playing. */
    private fun syncPlaybackLocks(keepAwake: Boolean) {
        if (keepAwake) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (powerManager != null) {
                val wakeLock = playbackWakeLock ?: powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "$packageName:BrowserMediaPlayback",
                ).apply {
                    setReferenceCounted(false)
                }.also { playbackWakeLock = it }
                if (!wakeLock.isHeld) {
                    runCatching { wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS) }
                        .onFailure { err -> Log.w(TAG, "Failed to acquire playback WakeLock", err) }
                }
            }
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiManager != null) {
                val wifiMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                val wifiLock = playbackWifiLock ?: wifiManager.createWifiLock(
                    wifiMode,
                    "$packageName:BrowserMediaWifi",
                ).apply {
                    setReferenceCounted(false)
                }.also { playbackWifiLock = it }
                if (!wifiLock.isHeld) {
                    runCatching { wifiLock.acquire() }
                        .onFailure { err -> Log.w(TAG, "Failed to acquire playback WifiLock", err) }
                }
            }
        } else {
            releasePlaybackLocks()
        }
    }

    private fun releasePlaybackLocks() {
        playbackWakeLock?.let { lock ->
            if (lock.isHeld) {
                runCatching { lock.release() }
                    .onFailure { err -> Log.w(TAG, "Failed to release playback WakeLock", err) }
            }
        }
        playbackWifiLock?.let { lock ->
            if (lock.isHeld) {
                runCatching { lock.release() }
                    .onFailure { err -> Log.w(TAG, "Failed to release playback WifiLock", err) }
            }
        }
    }

    private fun updateSession(state: BrowserMediaUiState) {
        val session = mediaSession ?: return
        val metadataBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, state.title.ifBlank { getString(R.string.media_player_title) })
            .putString(MediaMetadata.METADATA_KEY_ARTIST, state.artist.ifBlank { state.sourceHost })
        if (state.durationMs > 0L) {
            metadataBuilder.putLong(MediaMetadata.METADATA_KEY_DURATION, state.durationMs)
        }
        state.artworkBitmap?.let { art ->
            metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
        }
        session.setMetadata(metadataBuilder.build())

        val actions = BrowserMediaSessionActionPolicy.actionsFor(state)

        val pbState = when (state.status) {
            MediaPlaybackStatus.PLAYING -> PlaybackState.STATE_PLAYING
            MediaPlaybackStatus.PAUSED -> PlaybackState.STATE_PAUSED
            MediaPlaybackStatus.LOADING -> PlaybackState.STATE_BUFFERING
            MediaPlaybackStatus.ERROR -> PlaybackState.STATE_ERROR
            else -> PlaybackState.STATE_STOPPED
        }

        val reportedPos = if (state.durationMs > 0L) state.positionMs else PlaybackState.PLAYBACK_POSITION_UNKNOWN
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(pbState, reportedPos, if (state.isPlaying) state.playbackSpeed else 0f)
                .build(),
        )
    }

    private fun buildNotification(state: BrowserMediaUiState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val showPrev = BrowserMediaSessionActionPolicy.showPrevious(state)
        val showNext = BrowserMediaSessionActionPolicy.showNext(state)
        val togglePending = servicePendingIntent(ACTION_TOGGLE, 2)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setSmallIcon(R.drawable.trueseekr)
            .setContentTitle(state.title.ifBlank { getString(R.string.media_player_title) })
            .setContentText(state.artist.ifBlank { state.sourceHost.ifBlank { getString(R.string.app_name) } })
            .setContentIntent(contentPending)
            .setDeleteIntent(servicePendingIntent(ACTION_STOP, 4))
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
        state.artworkBitmap?.let { art ->
            builder.setLargeIcon(art)
        }

        val compactIndices = mutableListOf<Int>()
        var idx = 0
        if (showPrev) {
            builder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_media_previous),
                    getString(R.string.media_player_prev),
                    servicePendingIntent(ACTION_PREV, 1),
                ).build(),
            )
            compactIndices.add(idx++)
        }
        builder.addAction(
            Notification.Action.Builder(
                Icon.createWithResource(
                    this,
                    if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                ),
                getString(if (state.isPlaying) R.string.media_player_pause else R.string.media_player_play),
                togglePending,
            ).build(),
        )
        compactIndices.add(idx++)
        if (showNext) {
            builder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_media_next),
                    getString(R.string.media_player_next),
                    servicePendingIntent(ACTION_NEXT, 3),
                ).build(),
            )
            compactIndices.add(idx)
        }

        mediaSession?.sessionToken?.let { token ->
            builder.setStyle(
                Notification.MediaStyle()
                    .setMediaSession(token)
                    .setShowActionsInCompactView(*compactIndices.toIntArray()),
            )
        }
        return builder.build()
    }

    private fun servicePendingIntent(action: String, reqCode: Int): PendingIntent {
        val i = Intent(this, BrowserMediaService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            reqCode,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.media_player_title),
                    NotificationManager.IMPORTANCE_LOW,
                )
                nm.createNotificationChannel(ch)
            }
        }
    }

    companion object {
        private const val TAG = "BrowserMediaService"
        private const val WAKE_LOCK_TIMEOUT_MS = 4L * 60L * 60L * 1000L
        const val CHANNEL_ID = "trueseekr_media_playback"
        const val NOTIFICATION_ID = 4107
        const val ACTION_SYNC = "com.example.media.ACTION_SYNC"
        const val ACTION_TOGGLE = "com.example.media.ACTION_TOGGLE"
        const val ACTION_PREV = "com.example.media.ACTION_PREV"
        const val ACTION_NEXT = "com.example.media.ACTION_NEXT"
        const val ACTION_STOP = "com.example.media.ACTION_STOP"
        const val ACTION_SELF_STOP = "com.example.media.ACTION_SELF_STOP"

        @Volatile
        var isRunning: Boolean = false
    }
}
