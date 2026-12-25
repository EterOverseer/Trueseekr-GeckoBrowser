package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.browser.BarHeightRegistry
import com.example.browser.BrowserActionId
import com.example.browser.BrowserBarBlock
import com.example.browser.BrowserBarDesignConfig
import com.example.data.backup.BackupSettingsRecord
import com.example.data.backup.BackupSettingsRegistry
import com.example.data.prefs.BrowserPreferences
import com.example.data.prefs.BrowserSettingsState
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.computeNavPillWidthDp
import com.example.ui.theme.TrueSeekrBrowserTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NavbarSizeAndMigrationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun migrateLegacyButtonBarHeight_onlyMigrates52Once() {
        assertEquals(72, BarHeightRegistry.migrateLegacyButtonBarHeight(52, alreadyMigrated = false))
        assertEquals(52, BarHeightRegistry.migrateLegacyButtonBarHeight(52, alreadyMigrated = true))
        assertEquals(44, BarHeightRegistry.migrateLegacyButtonBarHeight(44, alreadyMigrated = false))
        assertEquals(55, BarHeightRegistry.migrateLegacyButtonBarHeight(55, alreadyMigrated = false))
        assertEquals(60, BarHeightRegistry.migrateLegacyButtonBarHeight(60, alreadyMigrated = false))
        assertEquals(72, BarHeightRegistry.migrateLegacyButtonBarHeight(72, alreadyMigrated = false))
    }

    @Test
    fun backupRestore_migratesLegacy52AndPreservesOtherHeights() {
        val legacyByHeightKey = BackupSettingsRecord(
            extraValues = mapOf("barHeightButtonBarDp" to 52),
        )
        val restoredFromKey = BackupSettingsRegistry.applyOnto(legacyByHeightKey, BrowserSettingsState())
        assertEquals(72, restoredFromKey.barHeightFor(BrowserBarBlock.BUTTON_BAR))

        val legacyEncoded = BrowserBarDesignConfig.defaultConfig()
            .withHeight(BrowserBarBlock.BUTTON_BAR, 52)
            .encode()
        val legacyByDesign = BackupSettingsRecord(barDesignConfigEncoded = legacyEncoded)
        val restoredFromDesign = BackupSettingsRegistry.applyOnto(legacyByDesign, BrowserSettingsState())
        assertEquals(72, restoredFromDesign.barHeightFor(BrowserBarBlock.BUTTON_BAR))

        val customRecord = BackupSettingsRecord(
            extraValues = mapOf("barHeightButtonBarDp" to 60),
        )
        val restoredCustom = BackupSettingsRegistry.applyOnto(customRecord, BrowserSettingsState())
        assertEquals(60, restoredCustom.barHeightFor(BrowserBarBlock.BUTTON_BAR))
    }

    @Test
    fun dataStoreMigration_migrates52To72OnceAndNeverRepeats() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = BrowserPreferences(context)

        // Simulate legacy user with saved height 52dp
        prefs.setBarHeightDp(BrowserBarBlock.BUTTON_BAR, 52)
        prefs.migrateLegacyButtonBarHeightIfNeeded()
        assertEquals(72, prefs.settings.first().barHeightFor(BrowserBarBlock.BUTTON_BAR))

        // After migration ran once, if the user explicitly picks 52dp again, it must stay 52dp
        prefs.setBarHeightDp(BrowserBarBlock.BUTTON_BAR, 52)
        prefs.migrateLegacyButtonBarHeightIfNeeded()
        assertEquals(52, prefs.settings.first().barHeightFor(BrowserBarBlock.BUTTON_BAR))
    }

    @Test
    fun computeNavPillWidthDp_matchesSectionBFormula() {
        // 360dp phone: bar=344dp, inner=328dp -> 328 - 240 = 88 -> clamped min 92dp; others = 47.2dp
        assertEquals(92f, computeNavPillWidthDp(328f, 6), 0.01f)
        // 412dp phone: bar=396dp, inner=380dp -> 380 - 240 = 140 -> clamped max 104dp; others = 55.2dp
        assertEquals(104f, computeNavPillWidthDp(380f, 6), 0.01f)
        // 300dp narrow phone: bar=284dp, inner=268dp -> others never below 38dp -> pill = 78dp
        assertEquals(78f, computeNavPillWidthDp(268f, 6), 0.01f)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun browserBottomBar_360x72_matchesSectionBDimensions() {
        val sixButtons = listOf(
            BrowserActionId.BACK.id,
            BrowserActionId.FORWARD.id,
            BrowserActionId.HOME.id,
            BrowserActionId.TABS.id,
            BrowserActionId.MEDIA_PLAYER.id,
            BrowserActionId.MENU.id,
        )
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
                        tabCount = 3,
                        heightDp = 72,
                        selectedDestinationId = BrowserActionId.HOME.id,
                        onExecuteAction = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val barBounds = composeRule.onNodeWithTag("browser_button_bar").getUnclippedBoundsInRoot()
        assertEquals(344f, (barBounds.right - barBounds.left).value, 1.0f)
        assertEquals(72f, (barBounds.bottom - barBounds.top).value, 1.0f)
        assertEquals(8f, barBounds.left.value, 1.0f)

        val pillBounds = composeRule.onNodeWithTag("nav_selected_pill").getUnclippedBoundsInRoot()
        assertEquals(92f, (pillBounds.right - pillBounds.left).value, 1.0f)
        assertEquals(56f, (pillBounds.bottom - pillBounds.top).value, 1.0f)

        val backBounds = composeRule.onNodeWithTag("back_button").getUnclippedBoundsInRoot()
        assertEquals(47.2f, (backBounds.right - backBounds.left).value, 1.0f)
        assertEquals(56f, (backBounds.bottom - backBounds.top).value, 1.0f)

        composeRule.onNodeWithText("Home", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun browserBottomBar_below56dp_hidesPillLabel() {
        val sixButtons = listOf(
            BrowserActionId.BACK.id,
            BrowserActionId.FORWARD.id,
            BrowserActionId.HOME.id,
            BrowserActionId.TABS.id,
            BrowserActionId.MEDIA_PLAYER.id,
            BrowserActionId.MENU.id,
        )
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
                        tabCount = 3,
                        heightDp = 55,
                        selectedDestinationId = BrowserActionId.HOME.id,
                        onExecuteAction = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Home", useUnmergedTree = true).assertDoesNotExist()
    }
}
