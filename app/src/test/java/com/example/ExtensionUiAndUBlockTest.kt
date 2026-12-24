package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.extensions.BundledUBlockOriginSpec
import com.example.extensions.ExtensionActionPolicy
import com.example.extensions.ExtensionInstallSource
import com.example.extensions.ExtensionPrimaryAction
import com.example.extensions.ExtensionToolbarAction
import com.example.extensions.InstalledExtensionItem
import com.example.extensions.InstalledExtensionsList
import com.example.ui.components.BrowserTopBar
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
@Config(sdk = [36])
class ExtensionUiAndUBlockTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun makeExt(
        id: String,
        name: String,
        enabled: Boolean = true,
        optionsPageUrl: String? = null,
        hasToolbarAction: Boolean = false,
        source: ExtensionInstallSource = ExtensionInstallSource.AMO,
    ) = InstalledExtensionItem(
        id = id,
        name = name,
        description = "Test extension",
        version = "1.0.0",
        developer = "Tester",
        source = source,
        enabled = enabled,
        optionsPageUrl = optionsPageUrl,
        optionsPageOpenInTab = true,
        toolbarAction = if (hasToolbarAction) {
            ExtensionToolbarAction(
                extensionId = id,
                title = name,
                isEnabled = true,
            )
        } else {
            null
        },
    )

    @Test
    fun `extension manager renders exactly one primary action per extension without duplicate open and settings buttons`() {
        val extBoth = makeExt(
            id = "uBlock0@raymondhill.net",
            name = "uBlock Origin",
            optionsPageUrl = "moz-extension://ublock/dashboard.html",
            hasToolbarAction = true,
            source = ExtensionInstallSource.BUNDLED,
        )
        val extSettingsOnly = makeExt(
            id = "settings-only@example.org",
            name = "Settings Only",
            optionsPageUrl = "moz-extension://settings/options.html",
            hasToolbarAction = false,
        )
        val extNeither = makeExt(
            id = "neither@example.org",
            name = "Background Helper",
            optionsPageUrl = null,
            hasToolbarAction = false,
        )

        val openClicks = mutableListOf<String>()
        val settingsClicks = mutableListOf<String>()

        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = false) {
                InstalledExtensionsList(
                    items = listOf(extBoth, extSettingsOnly, extNeither),
                    onToggle = { _, _ -> },
                    onDetails = {},
                    onOptions = { settingsClicks.add(it.id) },
                    onUpdate = {},
                    onUninstall = {},
                    onTriggerPopup = { openClicks.add(it.id) },
                    onBrowseAmo = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // 1. Extension with popup + options renders single "Open" action (no Settings button).
        composeTestRule.onAllNodesWithTag("ext_primary_action_${extBoth.id}").assertCountEquals(1)
        composeTestRule.onNodeWithTag("ext_primary_action_${extBoth.id}").assertIsDisplayed().performClick()
        assertEquals(listOf(extBoth.id), openClicks)
        assertTrue(settingsClicks.isEmpty())
        assertTrue(ExtensionActionPolicy.resolvePrimaryAction(extBoth) is ExtensionPrimaryAction.OpenAction)

        // 2. Extension with options only renders single "Settings" action.
        composeTestRule.onAllNodesWithTag("ext_primary_action_${extSettingsOnly.id}").assertCountEquals(1)
        composeTestRule.onNodeWithTag("ext_primary_action_${extSettingsOnly.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(listOf(extSettingsOnly.id), settingsClicks)
        assertTrue(ExtensionActionPolicy.resolvePrimaryAction(extSettingsOnly) is ExtensionPrimaryAction.OpenSettings)

        // 3. Extension with neither shows muted status text and no dead action button.
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("ext_card_${extNeither.id}"))
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("ext_primary_action_${extNeither.id}").assertCountEquals(0)
        composeTestRule.onNodeWithTag("ext_primary_unavailable_${extNeither.id}")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("No popup or settings").assertIsDisplayed()
        assertTrue(ExtensionActionPolicy.resolvePrimaryAction(extNeither) is ExtensionPrimaryAction.Unavailable)
    }

    @Test
    fun `address bar preserves strict Shield URL Bookmark Refresh order with no extension toolbar icons`() {
        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = false) {
                BrowserTopBar(
                    currentUrl = "https://example.org/manga/chapter-1",
                    pageTitle = "Chapter 1",
                    isLoading = false,
                    progress = 100,
                    isBookmarked = false,
                    isAdBlockActive = true,
                    isDesktopMode = false,
                    hasSslError = false,
                    isEditingAddress = false,
                    onAddressFocusChange = {},
                    onSubmitAddress = {},
                    onShieldClick = {},
                    onBookmarkToggle = {},
                    onReloadOrStop = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        val shieldLeft = composeTestRule.onNodeWithTag("shield_button")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot.left
        val urlLeft = composeTestRule.onNodeWithTag("address_bar_container")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot.left
        val bookmarkLeft = composeTestRule.onNodeWithTag("bookmark_button")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot.left
        val reloadLeft = composeTestRule.onNodeWithTag("reload_stop_button")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot.left

        assertTrue("Expected Shield before URL", shieldLeft < urlLeft)
        assertTrue("Expected URL before Bookmark", urlLeft < bookmarkLeft)
        assertTrue("Expected Bookmark before Refresh/Stop", bookmarkLeft < reloadLeft)

        composeTestRule.onAllNodesWithTag("ext_toolbar_action_${BundledUBlockOriginSpec.EXTENSION_ID}")
            .assertCountEquals(0)
    }

    @Test
    fun `bundled uBlock Origin asset passes SHA-256 verification and respects provisioning rules`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val verification = BundledUBlockOriginSpec.verifyBundledAsset(context)
        assertTrue(
            "Expected verified SHA-256 asset, got $verification",
            verification is BundledUBlockOriginSpec.AssetVerificationResult.Verified,
        )
        assertEquals(
            BundledUBlockOriginSpec.EXPECTED_SHA256,
            (verification as BundledUBlockOriginSpec.AssetVerificationResult.Verified).sha256,
        )

        // Provisioning guard rules.
        assertTrue(
            BundledUBlockOriginSpec.shouldProvisionOnStartup(
                installedIds = emptySet(),
                alreadyProvisioned = false,
                removedByUser = false,
            ),
        )
        assertFalse(
            BundledUBlockOriginSpec.shouldProvisionOnStartup(
                installedIds = setOf(BundledUBlockOriginSpec.EXTENSION_ID),
                alreadyProvisioned = false,
                removedByUser = false,
            ),
        )
        assertFalse(
            BundledUBlockOriginSpec.shouldProvisionOnStartup(
                installedIds = emptySet(),
                alreadyProvisioned = false,
                removedByUser = true,
            ),
        )
        assertFalse(
            BundledUBlockOriginSpec.shouldProvisionOnStartup(
                installedIds = emptySet(),
                alreadyProvisioned = true,
                removedByUser = false,
            ),
        )

        // Reviewed install prompt approval & rejection rules.
        assertTrue(
            BundledUBlockOriginSpec.isReviewedInstallPrompt(
                extensionId = BundledUBlockOriginSpec.EXTENSION_ID,
                isProvisioningBundledUBlock = true,
                permissions = BundledUBlockOriginSpec.REVIEWED_PERMISSIONS,
                origins = BundledUBlockOriginSpec.REVIEWED_ORIGINS,
                dataCollectionPermissions = listOf("none"),
            ),
        )
        assertFalse(
            BundledUBlockOriginSpec.isReviewedInstallPrompt(
                extensionId = BundledUBlockOriginSpec.EXTENSION_ID,
                isProvisioningBundledUBlock = true,
                permissions = BundledUBlockOriginSpec.REVIEWED_PERMISSIONS + "nativeMessaging",
                origins = BundledUBlockOriginSpec.REVIEWED_ORIGINS,
                dataCollectionPermissions = listOf("none"),
            ),
        )
        assertFalse(
            BundledUBlockOriginSpec.isReviewedInstallPrompt(
                extensionId = "evil@example.org",
                isProvisioningBundledUBlock = true,
                permissions = listOf("storage"),
                origins = emptyList(),
                dataCollectionPermissions = listOf("none"),
            ),
        )
        assertFalse(
            BundledUBlockOriginSpec.isReviewedInstallPrompt(
                extensionId = BundledUBlockOriginSpec.EXTENSION_ID,
                isProvisioningBundledUBlock = false,
                permissions = listOf("storage"),
                origins = emptyList(),
                dataCollectionPermissions = listOf("none"),
            ),
        )
    }
}
