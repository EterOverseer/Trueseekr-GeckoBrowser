package com.example

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.browser.BrowserActionId
import com.example.browser.MediaTabManager
import com.example.browser.TabGroupManager
import com.example.browser.TabWorkspaceState
import com.example.browser.UrlUtils
import com.example.browser.engine.BrowserEngineSession
import com.example.browser.engine.BrowserEngineSettings
import com.example.crash.CrashRecorder
import com.example.data.db.TabEntity
import com.example.data.db.TabGroupEntity
import com.example.media.BrowserMediaController
import com.example.media.BrowserMediaUiState
import com.example.media.BrowserMediaService
import com.example.media.MediaEventLog
import com.example.media.MediaPlaybackStatus
import com.example.ui.components.BrowserBottomBar
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MediaPlayerRound2RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeSession(override val tabId: Long) : BrowserEngineSession {
        override val currentUrl: String = "https://m.youtube.com/watch?v=abc"
        override val currentTitle: String = "Video"
        override val canGoBack: Boolean = false
        override val canGoForward: Boolean = false
        override val isPrivate: Boolean = false
        var playCalls = 0
        var pauseCalls = 0
        var stopCalls = 0
        val keepAliveCalls = mutableListOf<Boolean>()

        override fun attachToView(view: View) {}
        override fun detachFromView() {}
        override fun loadUrl(url: String, headers: Map<String, String>) {}
        override fun goBack() {}
        override fun goForward() {}
        override fun reload(bypassCache: Boolean) {}
        override fun stop() {}
        override fun applySettings(settings: BrowserEngineSettings) {}
        override fun setActive(active: Boolean) {}
        override fun setFocused(focused: Boolean) {}
        override fun setKeepAwakeForBackgroundMedia(enabled: Boolean) {
            keepAliveCalls.add(enabled)
        }
        override fun saveSessionStateBytes(): ByteArray? = null
        override fun restoreSessionStateBytes(bytes: ByteArray?): Boolean = false
        override fun evaluateScript(script: String, callback: ((String?) -> Unit)?) {
            callback?.invoke(null)
        }
        override fun injectCss(css: String) {}
        override fun playMedia() { playCalls++ }
        override fun pauseMedia() { pauseCalls++ }
        override fun stopMedia() { stopCalls++ }
        override fun seekMediaTo(positionMs: Long) {}
        override fun nextTrackMedia() {}
        override fun previousTrackMedia() {}
        override fun setMediaMuted(muted: Boolean) {}
        override fun notifyAudioFocusChange(focusChange: Int) {}
        override fun exitFullscreen() {}
        override fun close() {}
    }

    @Before
    fun setUp() {
        MediaEventLog.clear()
        BrowserMediaService.isRunning = false
    }

    @Test
    fun serviceStartThenImmediateIdle_debouncesAndSelfStopsWithoutCrash() {
        val dispatched = mutableListOf<String>()
        val controller = BrowserMediaController(context = null)
        controller.serviceStopDebounceMs = 2_000L
        controller.isServiceRunningProvider = { false }
        controller.serviceActionDispatcher = { action, _ -> dispatched.add(action) }

        controller.attachDedicatedMediaTab(
            tabId = 10L,
            title = "Track",
            url = "https://m.youtube.com/watch?v=10",
            startPaused = false,
            preserveIfAlreadyPlaying = false,
        )
        assertEquals(listOf(BrowserMediaService.ACTION_SYNC), dispatched)

        // Immediately go IDLE: must NOT stop immediately (debounced ~2s)
        controller.detachDedicatedMediaTab(tabId = 10L, pausePlayback = true)
        assertEquals(listOf(BrowserMediaService.ACTION_SYNC), dispatched)

        // Advance past debounce: must send ACTION_SELF_STOP (never stopService)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2_100L))
        assertEquals(
            listOf(BrowserMediaService.ACTION_SYNC, BrowserMediaService.ACTION_SELF_STOP),
            dispatched,
        )

        // Verify BrowserMediaService handles ACTION_SELF_STOP by starting foreground then stopping itself
        val svcController = Robolectric.buildService(BrowserMediaService::class.java).create()
        val svc = svcController.get()
        svc.onStartCommand(Intent().setAction(BrowserMediaService.ACTION_SELF_STOP), 0, 1)
        val shadowSvc = Shadows.shadowOf(svc)
        assertTrue(shadowSvc.isStoppedBySelf)
        assertTrue(shadowSvc.isForegroundStopped)
    }

    @Test
    fun serviceStartThenIdleThenResume_cancelsDebouncedStop() {
        val dispatched = mutableListOf<String>()
        val controller = BrowserMediaController(context = null)
        controller.serviceStopDebounceMs = 2_000L
        controller.isServiceRunningProvider = { false }
        controller.serviceActionDispatcher = { action, _ -> dispatched.add(action) }

        controller.attachDedicatedMediaTab(11L, "Track", "https://m.youtube.com/watch?v=11")
        controller.detachDedicatedMediaTab(11L, pausePlayback = true)
        // Re-attach before 2s debounce expires
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500L))
        controller.attachDedicatedMediaTab(11L, "Track", "https://m.youtube.com/watch?v=11")
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2_500L))

        assertFalse(dispatched.contains(BrowserMediaService.ACTION_SELF_STOP))
    }

    @Test
    fun mediaEventLog_capsAt200Entries_andIsIncludedInCrashReport() {
        repeat(240) { i ->
            MediaEventLog.record("TEST", "event_$i")
        }
        assertEquals(MediaEventLog.MAX_ENTRIES, MediaEventLog.size())
        val dump = MediaEventLog.dump()
        assertFalse(dump.contains("event_0\n"))
        assertTrue(dump.contains("event_40"))
        assertTrue(dump.contains("event_239"))

        val report = CrashRecorder.buildReport(
            threadName = "main",
            throwable = RuntimeException("boom"),
            appVersionName = "1.1.0",
            appVersionCode = 2,
            androidRelease = "16",
            androidSdkInt = 36,
            deviceManufacturer = "nubia",
            deviceModel = "NX809J",
            timestampMs = 1_700_000_000_000L,
        )
        assertTrue(report.contains("--- Media Event Log ---"))
        assertTrue(report.contains("event_239"))
    }

    @Test
    fun moveTabToMediaPlayer_hidesActiveBackgroundGroupedAndOnlyTab() {
        val group = TabGroupEntity(id = 90L, title = "Videos", isExpanded = true)
        val ytA = TabEntity(id = 1L, url = "https://m.youtube.com/watch?v=a", title = "YT A", position = 0, groupId = 90L)
        val webB = TabEntity(id = 2L, url = "https://example.com/b", title = "Web B", position = 1)
        val ytC = TabEntity(id = 3L, url = "https://www.youtube.com/watch?v=c", title = "YT C", position = 2)

        fun assertHiddenAndReturnRestoresOnce(workspace: TabWorkspaceState, mediaId: Long, expectedTotalAfterReturn: Int) {
            val visible = MediaTabManager.visibleWorkspace(workspace, mediaId)
            val strip = TabGroupManager.buildStripEntries(visible, visible.tabs.firstOrNull()?.id ?: -1L)
            val sheet = TabGroupManager.buildSheetEntries(visible, visible.tabs.firstOrNull()?.id ?: -1L)
            assertFalse("visible tabs must hide $mediaId", visible.tabs.any { it.id == mediaId })
            assertFalse("strip must hide $mediaId", strip.toString().contains("id=$mediaId,"))
            assertFalse("sheet must hide $mediaId", sheet.toString().contains("id=$mediaId,"))

            val returned = MediaTabManager.resolveReturnFromMediaPlayer(
                workspace = workspace,
                currentActiveTabId = visible.tabs.firstOrNull()?.id ?: -1L,
                mediaTabId = mediaId,
            )
            assertEquals(1, returned.tabs.count { it.id == mediaId })
            assertEquals(expectedTotalAfterReturn, returned.tabs.size)
        }

        // 1. Active tab (normal, ungrouped)
        val activeRes = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(webB, ytC), emptyList()),
            currentActiveTabId = 3L,
            currentMediaTabId = null,
            targetTabId = 3L,
            startPageFactory = { TabEntity(id = 98L, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )
        assertNotNull(activeRes)
        assertEquals(2L, activeRes!!.nextActiveTabId)
        assertHiddenAndReturnRestoresOnce(activeRes.updatedWorkspace, 3L, expectedTotalAfterReturn = 2)

        // 2. Active tab inside a group
        val groupedRes = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(ytA, webB), listOf(group)),
            currentActiveTabId = 1L,
            currentMediaTabId = null,
            targetTabId = 1L,
            startPageFactory = { TabEntity(id = 99L, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )
        assertNotNull(groupedRes)
        assertHiddenAndReturnRestoresOnce(groupedRes!!.updatedWorkspace, 1L, expectedTotalAfterReturn = 2)
        assertTrue(MediaTabManager.visibleWorkspace(groupedRes.updatedWorkspace, 1L).groups.isEmpty())

        // 3. Background tab
        val bgRes = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(webB, ytC), emptyList()),
            currentActiveTabId = 2L,
            currentMediaTabId = null,
            targetTabId = 3L,
            startPageFactory = { TabEntity(id = 99L, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )
        assertNotNull(bgRes)
        assertEquals(2L, bgRes!!.nextActiveTabId)
        assertHiddenAndReturnRestoresOnce(bgRes.updatedWorkspace, 3L, expectedTotalAfterReturn = 2)

        // 4. Only tab -> opens start page and hides YT tab
        val onlyRes = MediaTabManager.resolveMoveToMediaPlayer(
            workspace = TabWorkspaceState(listOf(ytC), emptyList()),
            currentActiveTabId = 3L,
            currentMediaTabId = null,
            targetTabId = 3L,
            startPageFactory = { TabEntity(id = 100L, url = UrlUtils.HOME_URL, title = "Home", position = 0) },
        )
        assertNotNull(onlyRes)
        assertEquals(100L, onlyRes!!.nextActiveTabId)
        assertHiddenAndReturnRestoresOnce(onlyRes.updatedWorkspace, 3L, expectedTotalAfterReturn = 2)
        assertEquals(1, MediaTabManager.visibleWorkspace(onlyRes.updatedWorkspace, 3L).tabs.size)
    }

    @Test
    fun repeatedSmallPositionUpdates_doNotChurnForegroundService() {
        val dispatched = mutableListOf<String>()
        val controller = BrowserMediaController(context = null)
        controller.isServiceRunningProvider = { false }
        controller.serviceActionDispatcher = { action, _ -> dispatched.add(action) }

        controller.attachDedicatedMediaTab(22L, "Track", "https://m.youtube.com/watch?v=22")
        controller.onNativeMediaPlay(22L)
        val countAfterPlay = dispatched.size

        // Small position ticks within the same 5s bucket must not re-dispatch ACTION_SYNC
        controller.onNativeMediaPosition(22L, 1_000L, 180_000L)
        controller.onNativeMediaPosition(22L, 2_200L, 180_000L)
        controller.onNativeMediaPosition(22L, 3_500L, 180_000L)
        assertEquals(countAfterPlay + 1, dispatched.size) // only the initial duration update
    }

    @Test
    fun mediaDeck_magnifierButtonReachesCallback() {
        var browseTapped = false
        val activeMedia = BrowserMediaUiState(
            status = MediaPlaybackStatus.PLAYING,
            sourceTabId = 5L,
            dedicatedMediaTabId = 5L,
            title = "Live Stream",
        )
        composeRule.setContent {
            TrueSeekrBrowserTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.design.LocalReducedMotion provides true,
                ) {
                    Box(modifier = Modifier.width(360.dp)) {
                        com.example.ui.components.FloatingMediaDeckSection(
                            mediaState = activeMedia,
                            visible = true,
                            hasMediaTab = true,
                            mediaTabHost = "m.youtube.com",
                            onCollapseToCapsule = {},
                            onStopMedia = {},
                            onOpenFullSheet = {},
                            onTogglePlayPause = {},
                            onSkipPrevious = {},
                            onSkipNext = {},
                            onSeekTo = {},
                            onBrowseMediaTab = { browseTapped = true },
                            onReturnMediaTab = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_deck_browse").performClick()
        assertTrue(browseTapped)
    }

    @Test
    fun playDoesNotSetPlayingOptimistically_nativeEventsOwnStateAndDedicatedTabKeepsAlive() {
        val session = FakeSession(tabId = 77L)
        val keepAliveLog = mutableListOf<Pair<Long, Boolean>>()
        val controller = BrowserMediaController(context = null)
        controller.attachSessionProvider { if (it == 77L) session else null }
        controller.attachKeepAliveListener { id, enabled -> keepAliveLog.add(id to enabled) }

        controller.attachDedicatedMediaTab(
            tabId = 77L,
            title = "Long Video",
            url = "https://m.youtube.com/watch?v=77",
            startPaused = false,
            preserveIfAlreadyPlaying = true,
        )
        // Dedicated media tab keeps keep-alive enabled even while paused (fixes suspendMediaWhenInactive=true)
        assertEquals(77L to true, keepAliveLog.last())
        assertEquals(MediaPlaybackStatus.PAUSED, controller.state.value.status)

        // play() sends command to GeckoView WITHOUT optimistically setting PLAYING
        controller.play(caller = "test")
        assertEquals(1, session.playCalls)
        assertEquals(MediaPlaybackStatus.PAUSED, controller.state.value.status)

        // GeckoView native onPlay transitions to PLAYING
        controller.onNativeMediaPlay(77L)
        assertEquals(MediaPlaybackStatus.PLAYING, controller.state.value.status)

        // Transient deactivation on dedicated media tab must NOT flip PLAYING to PAUSED
        controller.onNativeMediaDeactivated(77L)
        assertEquals(MediaPlaybackStatus.PLAYING, controller.state.value.status)

        // GeckoView native onPause transitions to PAUSED
        controller.onNativeMediaPause(77L)
        assertEquals(MediaPlaybackStatus.PAUSED, controller.state.value.status)

        // onNativeMediaStop on dedicated media tab keeps dedicatedMediaTabId alive (as PAUSED)
        controller.onNativeMediaStop(77L)
        assertEquals(77L, controller.state.value.dedicatedMediaTabId)
        assertEquals(MediaPlaybackStatus.PAUSED, controller.state.value.status)
        assertNull(controller.state.value.errorMessage.ifBlank { null })
    }

    @Test
    fun browserBottomBar_hidesMediaGlyphWhenDiscVisible_andPreservesSlotAndClick() {
        val buttons = listOf(
            BrowserActionId.BACK.id,
            BrowserActionId.FORWARD.id,
            BrowserActionId.HOME.id,
            BrowserActionId.TABS.id,
            BrowserActionId.MEDIA_PLAYER.id,
            BrowserActionId.MENU.id,
        )
        var executed: String? = null
        val activeMedia = BrowserMediaUiState(
            status = MediaPlaybackStatus.PLAYING,
            sourceTabId = 1L,
            dedicatedMediaTabId = 1L,
            title = "Song",
        )

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    BrowserBottomBar(
                        buttonIds = buttons,
                        mediaState = activeMedia,
                        hideMediaButtonGlyph = true,
                        isHome = false,
                        isLoading = false,
                        canGoBack = true,
                        canGoForward = false,
                        canSaveManga = false,
                        mangaJobActive = false,
                        mangaJobProgressText = null,
                        isDesktopMode = false,
                        isAdBlockActive = true,
                        tabCount = 2,
                        heightDp = 72,
                        selectedDestinationId = BrowserActionId.HOME.id,
                        onExecuteAction = { executed = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val hiddenSlotBounds = composeRule.onNodeWithTag("media_button_glyph_slot", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue((hiddenSlotBounds.right - hiddenSlotBounds.left).value > 0f)
        composeRule.onNodeWithTag("media_button_glyph_icon", useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithTag("bottom_action_${BrowserActionId.MEDIA_PLAYER.id}").performClick()
        assertEquals(BrowserActionId.MEDIA_PLAYER.id, executed)
    }

    @Test
    fun browserBottomBar_showsMediaGlyphWhenDiscHiddenOrNoMedia() {
        val buttons = listOf(
            BrowserActionId.BACK.id,
            BrowserActionId.FORWARD.id,
            BrowserActionId.HOME.id,
            BrowserActionId.TABS.id,
            BrowserActionId.MEDIA_PLAYER.id,
            BrowserActionId.MENU.id,
        )
        val activeMedia = BrowserMediaUiState(
            status = MediaPlaybackStatus.PLAYING,
            sourceTabId = 1L,
            title = "Song",
        )

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    BrowserBottomBar(
                        buttonIds = buttons,
                        mediaState = activeMedia,
                        isMediaCircleHidden = true,
                        hideMediaButtonGlyph = false,
                        isHome = false,
                        isLoading = false,
                        canGoBack = true,
                        canGoForward = false,
                        canSaveManga = false,
                        mangaJobActive = false,
                        mangaJobProgressText = null,
                        isDesktopMode = false,
                        isAdBlockActive = true,
                        tabCount = 2,
                        heightDp = 72,
                        selectedDestinationId = BrowserActionId.HOME.id,
                        onExecuteAction = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_button_glyph_icon", useUnmergedTree = true).assertExists()
    }
}
