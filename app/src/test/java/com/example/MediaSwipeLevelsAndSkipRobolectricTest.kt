package com.example

import android.app.Application
import android.media.session.PlaybackState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.example.browser.BrowserActionId
import com.example.media.BrowserMediaController
import com.example.media.BrowserMediaSessionActionPolicy
import com.example.media.BrowserMediaUiState
import com.example.media.MediaPlaybackStatus
import com.example.media.SoundSourceItem
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.FloatingMediaControllerState
import com.example.ui.components.FloatingMediaDeckSection
import com.example.ui.components.FloatingMediaState
import com.example.ui.components.MediaTabPopupFrameOverlay
import com.example.ui.design.LocalReducedMotion
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MediaSwipeLevelsAndSkipRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun unifiedSwipeLevels_stepUpAndDownOneLevelAtATimeAndKeepMutualExclusivity() {
        var state = FloatingMediaControllerState()
            .onMediaChanged(isActive = true, sessionKey = "10|https://youtube.com/watch?v=a", hasDedicatedMediaTab = true)
        assertEquals(FloatingMediaState.CIRCLE, state.displayState)
        assertEquals(1, state.displayState.level)

        // Level 1 -> Level 0 -> Level 1
        state = state.onSwipeDown()
        assertEquals(FloatingMediaState.HIDDEN, state.displayState)
        assertEquals(0, state.displayState.level)

        // Swipe down at level 0 stays at level 0
        state = state.onSwipeDown()
        assertEquals(FloatingMediaState.HIDDEN, state.displayState)

        state = state.onSwipeUp(hasMediaTab = true)
        assertEquals(FloatingMediaState.CIRCLE, state.displayState)
        assertEquals(1, state.displayState.level)

        // Level 1 -> Level 2
        state = state.onSwipeUp(hasMediaTab = true)
        assertEquals(FloatingMediaState.DECK, state.displayState)
        assertEquals(2, state.displayState.level)

        // Level 2 without a media tab stays at Level 2 on swipe up
        val stuckAtDeck = state.onSwipeUp(hasMediaTab = false)
        assertEquals(FloatingMediaState.DECK, stuckAtDeck.displayState)

        // Level 2 -> Level 3 with dedicated media tab
        state = state.onSwipeUp(hasMediaTab = true)
        assertEquals(FloatingMediaState.VIEW_TAB, state.displayState)
        assertEquals(3, state.displayState.level)

        // Next track starting inside dedicated tab keeps user at Level 3
        state = state.onMediaChanged(
            isActive = true,
            sessionKey = "10|https://youtube.com/watch?v=b",
            hasDedicatedMediaTab = true,
        )
        assertEquals(FloatingMediaState.VIEW_TAB, state.displayState)

        // Swipe up at Level 3 does nothing
        assertEquals(FloatingMediaState.VIEW_TAB, state.onSwipeUp(hasMediaTab = true).displayState)

        // Back from Level 3 lands on Level 2 (DECK)
        val (afterBack, consumed) = state.onBack()
        assertTrue(consumed)
        assertEquals(FloatingMediaState.DECK, afterBack.displayState)
        assertEquals(2, afterBack.displayState.level)

        // Swipe down from Level 3 -> 2 -> 1 -> 0
        state = state.onSwipeDown()
        assertEquals(FloatingMediaState.DECK, state.displayState)
        state = state.onSwipeDown()
        assertEquals(FloatingMediaState.CAPSULE, state.displayState)
        assertEquals(1, state.displayState.level)
        state = state.onSwipeDown()
        assertEquals(FloatingMediaState.HIDDEN, state.displayState)
        assertEquals(0, state.displayState.level)
    }

    @Test
    fun browserMediaController_cachesAndRestoresPerTabFeaturesAcrossStops() {
        val controller = BrowserMediaController()

        controller.attachDedicatedMediaTab(
            tabId = 20L,
            title = "Other",
            url = "https://example.org/a",
        )
        assertFalse(controller.state.value.supportsNext)
        assertFalse(controller.state.value.supportsPrevious)
        assertTrue(controller.state.value.supportsSeek)

        // Features reported for a non-active tab are cached without overwriting tab 20
        controller.onNativeMediaFeatures(
            tabId = 10L,
            supportsNext = true,
            supportsPrev = true,
            supportsSeek = false,
        )
        assertFalse(controller.state.value.supportsNext)
        assertFalse(controller.state.value.supportsPrevious)
        assertTrue(controller.state.value.supportsSeek)

        // Attaching tab 10 restores its cached features
        controller.attachDedicatedMediaTab(
            tabId = 10L,
            title = "Song A",
            url = "https://music.youtube.com/watch?v=1",
        )
        assertTrue(controller.state.value.supportsNext)
        assertTrue(controller.state.value.supportsPrevious)
        assertFalse(controller.state.value.supportsSeek)

        // Native stop and stopMediaForTab preserve cached features for the dedicated media tab
        controller.onNativeMediaStop(10L)
        controller.stopMediaForTab(10L)
        controller.attachDedicatedMediaTab(
            tabId = 10L,
            title = "Song A",
            url = "https://music.youtube.com/watch?v=1",
        )
        assertTrue(controller.state.value.supportsNext)
        assertTrue(controller.state.value.supportsPrevious)
        assertFalse(controller.state.value.supportsSeek)

        // Closing the tab clears its cached features
        controller.onTabClosed(10L)
        controller.attachDedicatedMediaTab(
            tabId = 10L,
            title = "Song A",
            url = "https://music.youtube.com/watch?v=1",
        )
        assertFalse(controller.state.value.supportsNext)
        assertFalse(controller.state.value.supportsPrevious)
        assertTrue(controller.state.value.supportsSeek)
    }

    @Test
    fun mediaSessionPolicy_alwaysShowsSkipActionsForDedicatedMediaTab() {
        val state = BrowserMediaUiState(
            status = MediaPlaybackStatus.PLAYING,
            sourceTabId = 42L,
            dedicatedMediaTabId = 42L,
            supportsPrevious = false,
            supportsNext = false,
        )
        assertTrue(BrowserMediaSessionActionPolicy.showPrevious(state))
        assertTrue(BrowserMediaSessionActionPolicy.showNext(state))

        val actions = BrowserMediaSessionActionPolicy.actionsFor(state)
        assertTrue((actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L)
        assertTrue((actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L)
    }

    @Test
    fun trackSkipDispatchHelpers_useMediaSessionOnlyWhenFeatureSupported() {
        assertTrue(BrowserMediaController.shouldUseMediaSessionSkip(hasMediaSession = true, featureSupported = true))
        assertFalse(BrowserMediaController.shouldUseMediaSessionSkip(hasMediaSession = true, featureSupported = false))
        assertFalse(BrowserMediaController.shouldUseMediaSessionSkip(hasMediaSession = false, featureSupported = true))

        assertTrue(BrowserMediaController.didPageTrackNavigationSucceed("true"))
        assertTrue(BrowserMediaController.didPageTrackNavigationSucceed("\"true\""))
        assertFalse(BrowserMediaController.didPageTrackNavigationSucceed("false"))
        assertFalse(BrowserMediaController.didPageTrackNavigationSucceed(null))
    }

    @Test
    fun floatingMediaDeck_showsHandleHintSkipButtonsAndSupportsSwipeUpDownAndTalkBack() {
        var expandedToView = 0
        var collapsedToLevel1 = 0
        val sampleState = BrowserMediaUiState(
            status = MediaPlaybackStatus.PLAYING,
            title = "Track One",
            sourceHost = "music.youtube.com",
            sourceTabId = 7L,
            dedicatedMediaTabId = 7L,
            durationMs = 180_000L,
            positionMs = 30_000L,
            supportsPrevious = false,
            supportsNext = false,
            soundSources = listOf(
                SoundSourceItem(
                    tabId = 7L,
                    host = "music.youtube.com",
                    title = "Track One",
                    isMediaTab = true,
                    isPlaying = true,
                    isMuted = false,
                ),
            ),
        )

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Box(modifier = Modifier.width(400.dp)) {
                        FloatingMediaDeckSection(
                            mediaState = sampleState,
                            visible = true,
                            onCollapseToCapsule = { collapsedToLevel1++ },
                            onStopMedia = {},
                            onOpenFullSheet = {},
                            onTogglePlayPause = {},
                            onSkipPrevious = {},
                            onSkipNext = {},
                            onSeekTo = {},
                            hasMediaTab = true,
                            mediaTabHost = "music.youtube.com",
                            onBrowseMediaTab = { expandedToView++ },
                            onSelectSoundSourceTab = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("media_deck_grab_handle").assertIsDisplayed()
        composeRule.onNodeWithTag("media_deck_swipe_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("media_deck_prev").assertIsEnabled()
        composeRule.onNodeWithTag("media_deck_next").assertIsEnabled()

        val deckActions = composeRule.onNodeWithTag("floating_media_deck")
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsActions.CustomActions)
            .orEmpty()
        assertTrue(deckActions.any { it.label == "ขยาย" })
        assertTrue(deckActions.any { it.label == "ย่อ" })

        // Swipe UP on grab handle -> open media tab view (Level 3)
        composeRule.onNodeWithTag("media_deck_grab_handle").performTouchInput {
            down(center)
            moveBy(Offset(0f, -140f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, expandedToView)

        // Swipe DOWN on grab handle -> collapse to Level 1
        composeRule.onNodeWithTag("media_deck_grab_handle").performTouchInput {
            down(center)
            moveBy(Offset(0f, 140f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, collapsedToLevel1)

        // Open Sound Source list -> swipe DOWN on header returns to player
        composeRule.onNodeWithTag("media_deck_source_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_sound_source_header").assertIsDisplayed()
        composeRule.onNodeWithTag("media_sound_source_header").performTouchInput {
            down(center)
            moveBy(Offset(0f, 140f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_deck_grab_handle").assertIsDisplayed()
        assertEquals(1, collapsedToLevel1)
    }

    @Test
    fun popupFrameHeader_showsSwipeDownHintAndIgnoresDragsOverWebArea() {
        var returnedToPlayer = 0

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MediaTabPopupFrameOverlay(
                            visible = true,
                            host = "music.youtube.com",
                            onSwipeDownToPlayer = { returnedToPlayer++ },
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("ปัดลง").assertIsDisplayed()

        val headerActions = composeRule.onNodeWithTag("media_tab_popup_frame_header")
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsActions.CustomActions)
            .orEmpty()
        assertTrue(headerActions.any { it.label == "ย่อ" })

        // Dragging over the center web area must NOT dismiss
        composeRule.onNodeWithTag("media_tab_popup_frame").performTouchInput {
            down(center)
            moveBy(Offset(0f, 180f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0, returnedToPlayer)

        // Dragging down on the popup header DOES dismiss back to player
        composeRule.onNodeWithTag("media_tab_popup_frame_header").performTouchInput {
            down(center)
            moveBy(Offset(0f, 140f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, returnedToPlayer)
    }

    @Test
    fun bottomBarMediaButton_swipeUpRestoresWithoutTriggeringTapAndHasExpandAction() {
        var restored = 0
        var executedActions = 0
        val mediaTag = "bottom_action_${BrowserActionId.MEDIA_PLAYER.id}"
        val activeState = BrowserMediaUiState(
            status = MediaPlaybackStatus.PLAYING,
            sourceTabId = 5L,
            dedicatedMediaTabId = 5L,
            title = "Playing Track",
        )

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    BrowserBottomBar(
                        buttonIds = listOf(
                            BrowserActionId.HOME.id,
                            BrowserActionId.MEDIA_PLAYER.id,
                            BrowserActionId.TABS.id,
                        ),
                        mediaState = activeState,
                        isMediaCircleHidden = true,
                        onRestoreMediaCircle = { restored++ },
                        isHome = false,
                        isLoading = false,
                        canGoBack = false,
                        canGoForward = false,
                        canSaveManga = false,
                        mangaJobActive = false,
                        mangaJobProgressText = null,
                        isDesktopMode = false,
                        isAdBlockActive = false,
                        tabCount = 1,
                        onExecuteAction = { executedActions++ },
                    )
                }
            }
        }

        val actions = composeRule.onNodeWithTag(mediaTag)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsActions.CustomActions)
            .orEmpty()
        assertTrue(actions.any { it.label == "ขยาย" })

        composeRule.onNodeWithTag(mediaTag).performTouchInput {
            down(center)
            moveBy(Offset(0f, -140f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, restored)
        assertEquals(0, executedActions)
    }
}
