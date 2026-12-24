package com.example

import android.media.AudioManager
import android.view.View
import com.example.browser.engine.BridgeDispatchBuffer
import com.example.browser.engine.BrowserEngineSession
import com.example.browser.engine.BrowserEngineSettings
import com.example.media.BrowserMediaController
import com.example.media.MediaPlaybackStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackgroundPlaybackRepairTest {

    private class FakeMediaSession(
        override val tabId: Long,
        override var currentUrl: String = "https://www.youtube.com/watch?v=test",
        override var currentTitle: String = "Test Track",
    ) : BrowserEngineSession {
        override val canGoBack: Boolean = false
        override val canGoForward: Boolean = false
        override val isPrivate: Boolean = false

        var playCalls = 0
        var pauseCalls = 0
        var stopCalls = 0
        val keepAwakeHistory = mutableListOf<Boolean>()
        val audioFocusChanges = mutableListOf<Int>()

        override fun attachToView(view: View) {}
        override fun detachFromView() {}
        override fun loadUrl(url: String, headers: Map<String, String>) {
            currentUrl = url
        }
        override fun goBack() {}
        override fun goForward() {}
        override fun reload(bypassCache: Boolean) {}
        override fun stop() {}
        override fun applySettings(settings: BrowserEngineSettings) {}
        override fun setActive(active: Boolean) {}
        override fun setFocused(focused: Boolean) {}
        override fun setKeepAwakeForBackgroundMedia(enabled: Boolean) {
            keepAwakeHistory.add(enabled)
        }
        override fun saveSessionStateBytes(): ByteArray? = null
        override fun restoreSessionStateBytes(bytes: ByteArray?): Boolean = false
        override fun evaluateScript(script: String, callback: ((String?) -> Unit)?) {
            callback?.invoke(null)
        }
        override fun injectCss(css: String) {}
        override fun playMedia() {
            playCalls++
        }
        override fun pauseMedia() {
            pauseCalls++
        }
        override fun stopMedia() {
            stopCalls++
        }
        override fun seekMediaTo(positionMs: Long) {}
        override fun nextTrackMedia() {}
        override fun previousTrackMedia() {}
        override fun setMediaMuted(muted: Boolean) {}
        override fun notifyAudioFocusChange(focusChange: Int) {
            audioFocusChanges.add(focusChange)
        }
        override fun exitFullscreen() {}
        override fun close() {}
    }

    private fun startPlayingController(
        tabId: Long = 42L,
        backgroundEnabled: Boolean = true,
        sessions: Map<Long, FakeMediaSession> = mapOf(tabId to FakeMediaSession(tabId)),
    ): Pair<BrowserMediaController, MutableList<Pair<Long, Boolean>>> {
        val keepAliveEvents = mutableListOf<Pair<Long, Boolean>>()
        val controller = BrowserMediaController(context = null)
        controller.attachSessionProvider { sessions[it] }
        controller.attachKeepAliveListener { id, enabled -> keepAliveEvents.add(id to enabled) }
        controller.applyPreferences(
            autoDetect = true,
            backgroundPlayback = backgroundEnabled,
            showMiniControls = true,
        )
        controller.onMediaDetected(
            tabId = tabId,
            title = "Long Mix",
            sourceUrl = "https://www.youtube.com/watch?v=mix",
            sourceHost = "youtube.com",
            isVideo = true,
            isPlaying = true,
            positionMs = 15_000L,
            durationMs = 600_000L,
        )
        return controller to keepAliveEvents
    }

    @Test
    fun `1 background playback enabled keeps source session active`() {
        val (controller, keepAliveEvents) = startPlayingController(tabId = 7L, backgroundEnabled = true)
        controller.onHostActivityLeaving()

        assertEquals(MediaPlaybackStatus.PLAYING, controller.state.value.status)
        assertTrue(keepAliveEvents.any { it == (7L to true) })
        assertFalse(keepAliveEvents.lastOrNull() == (7L to false))
    }

    @Test
    fun `2 background playback disabled disables keep alive for source tab`() {
        val (controller, keepAliveEvents) = startPlayingController(tabId = 9L, backgroundEnabled = true)
        assertTrue(keepAliveEvents.last() == (9L to true))

        controller.applyPreferences(
            autoDetect = true,
            backgroundPlayback = false,
            showMiniControls = true,
        )
        assertEquals(9L to false, keepAliveEvents.last())
        assertFalse(controller.state.value.backgroundPlaybackEnabled)
    }

    @Test
    fun `3 bridge dispatch buffer targets exact appTabId and pageUrl`() {
        val buffer = BridgeDispatchBuffer()
        val tabA = 101L
        val tabB = 202L
        val urlA = "https://www.youtube.com/watch?v=aaa"
        val urlB = "https://music.youtube.com/watch?v=bbb"

        buffer.recordKeepAlive(tabA, urlA, true)
        buffer.recordKeepAlive(tabB, urlB, false)
        buffer.enqueue(
            "eval",
            JSONObject()
                .put("type", "eval")
                .put("appTabId", tabA)
                .put("pageUrl", urlA)
                .put("code", "1+1"),
        )

        val entries = buffer.desiredKeepAliveEntries()
        assertEquals(1, entries.size)
        assertEquals(tabA, entries.single().appTabId)
        assertEquals(urlA, entries.single().pageUrl)
        assertTrue(buffer.isKeepAliveDesired(tabA))
        assertFalse(buffer.isKeepAliveDesired(tabB))

        val drained = buffer.drainPending()
        assertEquals(1, drained.size)
        assertEquals(tabA, drained.single().second.optLong("appTabId"))
        assertEquals(urlA, drained.single().second.optString("pageUrl"))
    }

    @Test
    fun `4 bridge not ready buffer queues messages and replays active keep alive without dropping state`() {
        val buffer = BridgeDispatchBuffer(maxQueuedMessages = 2)
        buffer.recordKeepAlive(55L, "https://example.org/audio", true)
        buffer.enqueue("msg1", JSONObject().put("id", 1))
        buffer.enqueue("msg2", JSONObject().put("id", 2))
        buffer.enqueue("msg3", JSONObject().put("id", 3))

        assertEquals(2, buffer.pendingCount())
        val drainedIds = buffer.drainPending().map { it.second.optInt("id") }
        assertEquals(listOf(2, 3), drainedIds)

        // Active keep-alive desired state survives pending queue eviction and drain.
        val replayed = buffer.desiredKeepAliveEntries()
        assertEquals(1, replayed.size)
        assertEquals(55L, replayed.single().appTabId)
        assertTrue(replayed.single().enabled)
    }

    @Test
    fun `5 activity background transition and transient unavailable do not stop playback`() {
        val (controller, _) = startPlayingController(tabId = 12L, backgroundEnabled = true)
        controller.onHostActivityLeaving()
        controller.onMediaUnavailable(12L)

        assertEquals(MediaPlaybackStatus.PLAYING, controller.state.value.status)
        assertEquals(12L, controller.state.value.sourceTabId)
    }

    @Test
    fun `6 onNativeMediaDeactivated does not stop active background playback`() {
        val (controller, keepAliveEvents) = startPlayingController(tabId = 15L, backgroundEnabled = true)
        controller.onHostActivityLeaving()
        controller.onNativeMediaDeactivated(15L)

        assertEquals(MediaPlaybackStatus.PLAYING, controller.state.value.status)
        assertEquals(15L, controller.state.value.sourceTabId)
        assertEquals(15L to true, keepAliveEvents.last())
    }

    @Test
    fun `7 actual stop clears active state sourceTabId and releases keep alive`() {
        val session = FakeMediaSession(tabId = 21L)
        val (controller, keepAliveEvents) = startPlayingController(
            tabId = 21L,
            sessions = mapOf(21L to session),
        )

        controller.stop()

        assertEquals(1, session.stopCalls)
        assertEquals(MediaPlaybackStatus.IDLE, controller.state.value.status)
        assertNull(controller.state.value.sourceTabId)
        assertEquals(21L to false, keepAliveEvents.last())
    }

    @Test
    fun `8 manual pause is not automatically resumed on AUDIOFOCUS_GAIN or returning to app`() {
        val session = FakeMediaSession(tabId = 31L)
        val (controller, _) = startPlayingController(
            tabId = 31L,
            sessions = mapOf(31L to session),
        )

        controller.pause()
        assertEquals(MediaPlaybackStatus.PAUSED, controller.state.value.status)
        assertEquals(1, session.pauseCalls)
        assertEquals(0, session.playCalls)

        controller.onHostActivityLeaving()
        controller.focusChangeListener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        controller.focusChangeListener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        controller.onHostActivityReturned()

        assertEquals(MediaPlaybackStatus.PAUSED, controller.state.value.status)
        assertEquals(0, session.playCalls)
    }

    @Test
    fun `9 returning to app does not duplicate playback or clear playing status`() {
        val session = FakeMediaSession(tabId = 41L)
        val (controller, keepAliveEvents) = startPlayingController(
            tabId = 41L,
            sessions = mapOf(41L to session),
        )

        controller.onHostActivityLeaving()
        controller.onHostActivityReturned()

        assertEquals(MediaPlaybackStatus.PLAYING, controller.state.value.status)
        assertEquals(41L, controller.state.value.sourceTabId)
        assertEquals(0, session.playCalls)
        assertEquals(41L to true, keepAliveEvents.last())
    }

    @Test
    fun `10 closing source tab stops playback safely and ignores unrelated tabs`() {
        val session = FakeMediaSession(tabId = 51L)
        val (controller, keepAliveEvents) = startPlayingController(
            tabId = 51L,
            sessions = mapOf(51L to session),
        )

        controller.onTabClosed(999L)
        assertEquals(MediaPlaybackStatus.PLAYING, controller.state.value.status)
        assertEquals(0, session.stopCalls)

        controller.onTabClosed(51L)
        assertEquals(1, session.stopCalls)
        assertEquals(MediaPlaybackStatus.IDLE, controller.state.value.status)
        assertNull(controller.state.value.sourceTabId)
        assertEquals(51L to false, keepAliveEvents.last())
    }
}
