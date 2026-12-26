package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.browser.BrowserActionId
import com.example.browser.UrlUtils
import com.example.crash.CrashRecorder
import com.example.media.BrowserMediaService
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.isDestinationNavAction
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MediaAndNavFixesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun crashRecorder_writesPendingAndLast_clearingPendingKeepsLast() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val crashDir = File(context.filesDir, CrashRecorder.CRASH_DIR_NAME)
        if (crashDir.exists()) crashDir.deleteRecursively()

        val sampleError = IllegalStateException("Test crash boom")
        val report = CrashRecorder.buildReport(
            threadName = "main",
            throwable = sampleError,
            appVersionName = "1.2.3",
            appVersionCode = 42,
            androidRelease = "14",
            androidSdkInt = 34,
            deviceManufacturer = "TestMaker",
            deviceModel = "TestPhone",
            timestampMs = 1_700_000_000_000L,
        )
        assertTrue(report.contains("App Version: 1.2.3 (42)"))
        assertTrue(report.contains("Android: 14 (API 34)"))
        assertTrue(report.contains("Device: TestMaker TestPhone"))
        assertTrue(report.contains("IllegalStateException: Test crash boom"))
        assertFalse(report.contains("https://"))
        assertFalse(report.contains("Cookie"))

        CrashRecorder.recordCrash(context, "main", sampleError)
        assertNotNull(CrashRecorder.readPendingCrash(context))
        assertNotNull(CrashRecorder.readLastCrash(context))

        CrashRecorder.clearPendingCrash(context)
        assertNull(CrashRecorder.readPendingCrash(context))
        assertNotNull(CrashRecorder.readLastCrash(context))
    }

    @Test
    fun menuAction_isNeverDestinationAndNeverExpandsIntoPill() {
        assertFalse(isDestinationNavAction(BrowserActionId.MENU.id))
        assertTrue(isDestinationNavAction(BrowserActionId.HOME.id))
        assertTrue(isDestinationNavAction(BrowserActionId.TABS.id))

        val sixButtons = listOf(
            BrowserActionId.BACK.id,
            BrowserActionId.FORWARD.id,
            BrowserActionId.HOME.id,
            BrowserActionId.TABS.id,
            BrowserActionId.MEDIA_PLAYER.id,
            BrowserActionId.MENU.id,
        )
        var executedAction: String? = null

        composeRule.setContent {
            TrueSeekrBrowserTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    BrowserBottomBar(
                        buttonIds = sixButtons,
                        isHome = true,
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
                        onExecuteAction = { executedAction = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val initialMenuBounds = composeRule.onNodeWithTag("menu_button").getUnclippedBoundsInRoot()
        val initialPillBounds = composeRule.onNodeWithTag("nav_selected_pill").getUnclippedBoundsInRoot()

        composeRule.onNodeWithTag("menu_button").performClick()
        composeRule.waitForIdle()

        assertEquals(BrowserActionId.MENU.id, executedAction)
        val afterMenuBounds = composeRule.onNodeWithTag("menu_button").getUnclippedBoundsInRoot()
        val afterPillBounds = composeRule.onNodeWithTag("nav_selected_pill").getUnclippedBoundsInRoot()

        assertEquals(
            (initialMenuBounds.right - initialMenuBounds.left).value,
            (afterMenuBounds.right - afterMenuBounds.left).value,
            0.5f,
        )
        assertEquals(initialPillBounds.left.value, afterPillBounds.left.value, 0.5f)
        assertEquals(initialPillBounds.right.value, afterPillBounds.right.value, 0.5f)
        composeRule.onNodeWithText("Home", useUnmergedTree = true).assertExists()
    }

    @Test
    fun isYouTubeWatchOrShortsUrl_filtersCorrectly() {
        assertTrue(UrlUtils.isYouTubeWatchOrShortsUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(UrlUtils.isYouTubeWatchOrShortsUrl("https://www.youtube.com/watch?list=PL123&v=abcDEF"))
        assertTrue(UrlUtils.isYouTubeWatchOrShortsUrl("https://m.youtube.com/shorts/xyz123"))
        assertTrue(UrlUtils.isYouTubeWatchOrShortsUrl("https://youtu.be/dQw4w9WgXcQ"))

        assertFalse(UrlUtils.isYouTubeWatchOrShortsUrl("https://m.youtube.com/"))
        assertFalse(UrlUtils.isYouTubeWatchOrShortsUrl("https://m.youtube.com/results?search_query=lofi"))
        assertFalse(UrlUtils.isYouTubeWatchOrShortsUrl("https://m.youtube.com/@SomeChannel"))
        assertFalse(UrlUtils.isYouTubeWatchOrShortsUrl("https://www.youtube.com/watch"))
        assertFalse(UrlUtils.isYouTubeWatchOrShortsUrl("https://example.com/watch?v=123"))
    }

    @Test
    fun browserMediaService_actionStopAndInactive_callStartForegroundBeforeStopping() {
        val stopController = Robolectric.buildService(BrowserMediaService::class.java).create()
        val stopService = stopController.get()
        stopService.onStartCommand(Intent().setAction(BrowserMediaService.ACTION_STOP), 0, 1)
        val stopShadow = Shadows.shadowOf(stopService)
        assertTrue(stopShadow.isStoppedBySelf)
        assertTrue(stopShadow.isForegroundStopped)

        val inactiveController = Robolectric.buildService(BrowserMediaService::class.java).create()
        val inactiveService = inactiveController.get()
        inactiveService.onStartCommand(Intent(), 0, 2)
        val inactiveShadow = Shadows.shadowOf(inactiveService)
        assertTrue(inactiveShadow.isStoppedBySelf)
        assertTrue(inactiveShadow.isForegroundStopped)
    }
}
