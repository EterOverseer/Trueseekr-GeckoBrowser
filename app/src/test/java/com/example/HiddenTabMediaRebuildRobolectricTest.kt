package com.example

import android.app.Application
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.example.browser.MediaTabManager
import com.example.browser.TabStripEntry
import com.example.browser.UrlUtils
import com.example.browser.engine.BrowserEngineSession
import com.example.browser.engine.BrowserEngineSettings
import com.example.data.db.TabEntity
import com.example.data.db.TabGroupEntity
import com.example.media.BrowserMediaController
import com.example.media.BrowserMediaUiState
import com.example.media.MediaPlaybackStatus
import com.example.media.SoundSourceItem
import com.example.ui.components.FloatingMediaDeckSection
import com.example.ui.components.MediaTabPopupFrameOverlay
import com.example.ui.components.MediaTabReturnButton
import com.example.ui.components.TabStripBar
import com.example.ui.design.LocalReducedMotion
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HiddenTabMediaRebuildRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeSession(
        override val tabId: Long,
        override val currentUrl: String = "https://example.org/watch",
        private val reportNoMediaOnPlay: Boolean = false,
    ) : BrowserEngineSession {
        override val currentTitle: String = "Title $tabId"
        override val canGoBack: Boolean = false
        override val canGoForward: Boolean = false
        override val isPrivate: Boolean = false
        var playCalls = 0
        var stopCalls = 0
        val mutedCalls = mutableListOf<Boolean>()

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
        override fun setKeepAwakeForBackgroundMedia(enabled: Boolean) {}
        override fun saveSessionStateBytes(): ByteArray? = null
        override fun restoreSessionStateBytes(bytes: ByteArray?): Boolean = false
        override fun evaluateScript(script: String, callback: ((String?) -> Unit)?) {
            callback?.invoke(null)
        }
        override fun injectCss(css: String) {}
        override fun playMedia() {
            playCalls++
        }
        override fun playMedia(onNoMediaFound: (() -> Unit)?) {
            playCalls++
            if (reportNoMediaOnPlay) {
                onNoMediaFound?.invoke()
            }
        }
        override fun pauseMedia() {}
        override fun stopMedia() {
            stopCalls++
        }
        override fun seekMediaTo(positionMs: Long) {}
        override fun nextTrackMedia() {}
        override fun previousTrackMedia() {}
        override fun setMediaMuted(muted: Boolean) {
            mutedCalls.add(muted)
        }
        override fun notifyAudioFocusChange(focusChange: Int) {}
        override fun exitFullscreen() {}
        override fun close() {}
    }

    @Test
    fun isMovableWebUrl_acceptsWebPagesAndRejectsHomeOrBlank() {
        assertTrue(MediaTabManager.isMovableWebUrl("https://m.youtube.com/watch?v=123"))
        assertTrue(MediaTabManager.isMovableWebUrl("https://music.example.org/album"))
        assertTrue(MediaTabManager.isMovableWebUrl("http://radio.local/stream"))
        assertFalse(MediaTabManager.isMovableWebUrl(UrlUtils.HOME_URL))
        assertFalse(MediaTabManager.isMovableWebUrl("about:blank"))
        assertFalse(MediaTabManager.isMovableWebUrl(""))
        assertFalse(MediaTabManager.isMovableWebUrl(null))
    }

    @Test
    fun tabStripBar_dragReadsLatestTabAfterNavigatingFromStartPage() {
        val currentTabState = mutableStateOf(
            TabEntity(
                id = 42L,
                url = UrlUtils.HOME_URL,
                title = "Home",
                position = 0,
            ),
        )
        var draggedTab: TabEntity? = null

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    val latest = currentTabState.value
                    TabStripBar(
                        entries = listOf(TabStripEntry.StandaloneTab(latest)),
                        allTabs = listOf(latest),
                        activeTabId = 42L,
                        heightDp = 42,
                        showTopDivider = false,
                        showBottomDivider = false,
                        onSelectTab = {},
                        onCloseTab = {},
                        onNewTab = {},
                        onToggleGroupExpanded = {},
                        onRenameGroup = { _, _ -> },
                        onUngroup = {},
                        onCloseGroup = {},
                        onApplyDrop = { _, _ -> },
                        canDragToMediaPlayer = true,
                        onMediaDragStart = { tab, _ -> draggedTab = tab },
                        onMediaDragMove = { _, _ -> },
                        onMediaDragEnd = { _, _ -> },
                        onMediaDragCancel = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Navigate the same tab ID from start page to a real web page.
        currentTabState.value = currentTabState.value.copy(
            url = "https://example.org/podcast",
            title = "Podcast",
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tab_strip_pill_42").performTouchInput {
            down(center)
            advanceEventTime(700L)
            moveBy(Offset(0f, 120f))
            moveBy(Offset(0f, 80f))
            up()
        }
        composeRule.waitForIdle()

        assertNotNull("Expected drag start after tab navigated off start page", draggedTab)
        assertEquals(42L, draggedTab?.id)
        assertEquals("https://example.org/podcast", draggedTab?.url)
    }

    @Test
    fun browserMediaController_tracksSoundSourcesAndTargetsMuteStopPerTab() {
        val mediaSession = FakeSession(tabId = 10L, currentUrl = "https://radio.example/live")
        val topSession = FakeSession(tabId = 20L, currentUrl = "https://video.example/clip")
        val closingSession = FakeSession(tabId = 21L, currentUrl = "https://audio.example/track")
        val sessions = mapOf(10L to mediaSession, 20L to topSession, 21L to closingSession)

        val controller = BrowserMediaController(context = null)
        controller.attachSessionProvider { sessions[it] }

        controller.attachDedicatedMediaTab(
            tabId = 10L,
            title = "Live Radio",
            url = "https://radio.example/live",
            startPaused = true,
        )
        controller.onNativeMediaPlay(20L)
        controller.onNativeMediaMetadata(20L, "Top Clip", "https://video.example/clip", "Top Clip", "Channel", null)
        controller.onNativeMediaPlay(21L)
        controller.onNativeMediaMetadata(21L, "Second Track", "https://audio.example/track", "Second Track", "Artist", null)

        val sources = controller.state.value.soundSources
        assertEquals(3, sources.size)
        val mediaSource = sources.first { it.tabId == 10L }
        val topSource = sources.first { it.tabId == 20L }
        assertTrue(mediaSource.isMediaTab)
        assertFalse(topSource.isMediaTab)
        assertTrue(topSource.isPlaying)
        assertEquals(10L, controller.state.value.dedicatedMediaTabId)

        // Mute only the top tab
        controller.toggleMuteForTab(20L)
        assertEquals(listOf(true), topSession.mutedCalls)
        assertTrue(mediaSession.mutedCalls.isEmpty())
        assertTrue(controller.state.value.soundSources.first { it.tabId == 20L }.isMuted)

        // Unmute the top tab
        controller.toggleMuteForTab(20L)
        assertEquals(listOf(true, false), topSession.mutedCalls)
        assertFalse(controller.state.value.soundSources.first { it.tabId == 20L }.isMuted)

        // Stop only tab 20 — stops its session and removes the non-dedicated tab from the list
        controller.stopMediaForTab(20L)
        assertEquals(1, topSession.stopCalls)
        assertEquals(0, mediaSession.stopCalls)
        assertFalse(controller.state.value.soundSources.any { it.tabId == 20L })

        // Closing tab 21 removes it from the list, leaving only the media tab
        controller.onTabClosed(21L)
        assertEquals(listOf(10L), controller.state.value.soundSources.map { it.tabId })
    }

    @Test
    fun browserMediaController_firesNoPlayableMediaListenerWhenEngineReportsNone() {
        val session = FakeSession(tabId = 33L, reportNoMediaOnPlay = true)
        val noMediaTabs = mutableListOf<Long>()
        val controller = BrowserMediaController(context = null)
        controller.attachSessionProvider { if (it == 33L) session else null }
        controller.attachNoPlayableMediaListener { noMediaTabs.add(it) }

        controller.attachDedicatedMediaTab(
            tabId = 33L,
            title = "Plain Article",
            url = "https://news.example/story",
            startPaused = true,
        )
        controller.play(caller = "test_no_media")

        assertEquals(1, session.playCalls)
        assertEquals(listOf(33L), noMediaTabs)
    }

    @Test
    fun floatingMediaDeck_opensSoundSourceListWithBadgesAndPerRowActions() {
        var selectedTabId: Long? = null
        var mutedTabId: Long? = null
        var stoppedTabId: Long? = null

        val state = BrowserMediaUiState(
            status = MediaPlaybackStatus.PAUSED,
            sourceTabId = 10L,
            dedicatedMediaTabId = 10L,
            title = "Radio Show",
            soundSources = listOf(
                SoundSourceItem(
                    tabId = 10L,
                    host = "radio.example",
                    title = "Radio Show",
                    isMediaTab = true,
                    isPlaying = false,
                    isMuted = false,
                ),
                SoundSourceItem(
                    tabId = 20L,
                    host = "video.example",
                    title = "Top Video",
                    isMediaTab = false,
                    isPlaying = true,
                    isMuted = false,
                ),
            ),
        )

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    FloatingMediaDeckSection(
                        mediaState = state,
                        visible = true,
                        hasMediaTab = true,
                        mediaTabHost = "radio.example",
                        onCollapseToCapsule = {},
                        onStopMedia = {},
                        onOpenFullSheet = {},
                        onTogglePlayPause = {},
                        onSkipPrevious = {},
                        onSkipNext = {},
                        onSeekTo = {},
                        onBrowseMediaTab = {},
                        onReturnMediaTab = {},
                        onSelectSoundSourceTab = { selectedTabId = it },
                        onToggleMuteSource = { mutedTabId = it },
                        onStopSource = { stoppedTabId = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Main deck shows the sound source chip and opens the inline list on tap.
        composeRule.onNodeWithTag("media_deck_source_chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_sound_source_list").assertIsDisplayed()
        composeRule.onNodeWithText("ใน Media").assertIsDisplayed()
        composeRule.onNodeWithText("แท็บบน").assertIsDisplayed()

        composeRule.onNodeWithTag("media_sound_source_mute_20").performClick()
        composeRule.onNodeWithTag("media_sound_source_stop_20").performClick()
        assertEquals(20L, mutedTabId)
        assertEquals(20L, stoppedTabId)

        // Back button returns to the main deck.
        composeRule.onNodeWithTag("media_sound_sources_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_deck_source_chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Tapping a row selects it and collapses back to the deck.
        composeRule.onNodeWithTag("media_sound_source_row_20").performClick()
        composeRule.waitForIdle()
        assertEquals(20L, selectedTabId)
        composeRule.onNodeWithTag("media_deck_source_chip").assertIsDisplayed()
    }

    @Test
    fun mediaTabPopupFrame_rendersHeaderWithHost() {
        composeRule.setContent {
            TrueSeekrBrowserTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Box(modifier = Modifier.width(360.dp)) {
                        MediaTabPopupFrameOverlay(
                            visible = true,
                            host = "m.youtube.com",
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_tab_popup_frame").assertIsDisplayed()
        composeRule.onNodeWithTag("media_tab_popup_frame_header").assertIsDisplayed()
        composeRule.onNodeWithText("เปิดผ่าน Media Player · m.youtube.com").assertIsDisplayed()
    }

    @Test
    fun mediaTabReturnButton_rendersEqualizerAndSupportsTapAndSwipeDown() {
        var returnCount = 0
        composeRule.setContent {
            TrueSeekrBrowserTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Box(modifier = Modifier.width(360.dp)) {
                        MediaTabReturnButton(
                            visible = true,
                            isPlaying = false,
                            onReturnToMediaMode = { returnCount++ },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_tab_return_button").assertIsDisplayed()
        composeRule.onNodeWithTag("media_tab_return_equalizer", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("กลับโหมด Media").assertIsDisplayed()

        val bounds = composeRule.onNodeWithTag("media_tab_return_button").getUnclippedBoundsInRoot()
        assertEquals(52f, (bounds.bottom - bounds.top).value, 1.5f)

        composeRule.onNodeWithTag("media_tab_return_button").performClick()
        assertEquals(1, returnCount)

        composeRule.onNodeWithTag("media_tab_return_button").performTouchInput {
            down(center)
            moveBy(Offset(0f, 120f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(2, returnCount)
    }

    @Test
    fun tabStripBar_usesNarrowChipsAndCompactCloseTarget() {
        val group = TabGroupEntity(id = 7L, title = "Very Long Group Name", isExpanded = true)
        val t1 = TabEntity(id = 1L, url = "https://a.example", title = "A", position = 0)
        val t2 = TabEntity(id = 2L, url = "https://b.example", title = "A Very Very Long Tab Title Here", position = 1)
        val t3 = TabEntity(id = 3L, url = "https://c.example", title = "Grouped Long Tab Title", position = 2, groupId = 7L)
        val t4 = TabEntity(id = 4L, url = "https://d.example", title = "News", position = 3)

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                Box(modifier = Modifier.width(412.dp)) {
                    TabStripBar(
                        entries = listOf(
                            TabStripEntry.StandaloneTab(t1),
                            TabStripEntry.StandaloneTab(t2),
                            TabStripEntry.GroupChip(group, listOf(t3), containsActiveTab = false),
                            TabStripEntry.GroupedChildTab(t3, group),
                            TabStripEntry.StandaloneTab(t4),
                        ),
                        allTabs = listOf(t1, t2, t3, t4),
                        activeTabId = 1L,
                        heightDp = 42,
                        showTopDivider = false,
                        showBottomDivider = false,
                        onSelectTab = {},
                        onCloseTab = {},
                        onNewTab = {},
                        onToggleGroupExpanded = {},
                        onRenameGroup = { _, _ -> },
                        onUngroup = {},
                        onCloseGroup = {},
                        onApplyDrop = { _, _ -> },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        fun assertChipWidthInRange(tag: String) {
            val b = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            val w = (b.right - b.left).value
            assertTrue("Expected $tag width $w in 76..112dp", w in 75.5f..112.5f)
        }

        assertChipWidthInRange("tab_strip_pill_1")
        assertChipWidthInRange("tab_strip_pill_2")
        assertChipWidthInRange("tab_group_chip_7")
        assertChipWidthInRange("tab_strip_pill_3")

        val closeBounds = composeRule.onNodeWithTag("tab_strip_close_1", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(28f, (closeBounds.right - closeBounds.left).value, 1.0f)
        assertTrue((closeBounds.bottom - closeBounds.top).value >= 39.5f)
    }
}
