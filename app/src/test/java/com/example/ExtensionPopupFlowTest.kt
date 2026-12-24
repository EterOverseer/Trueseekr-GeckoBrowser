package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.extensions.BundledUBlockOriginSpec
import com.example.extensions.ExtensionActionPolicy
import com.example.extensions.ExtensionInstallSource
import com.example.extensions.ExtensionOpenDecision
import com.example.extensions.ExtensionPopupCoordinator
import com.example.extensions.ExtensionPopupDialogContent
import com.example.extensions.ExtensionPrimaryAction
import com.example.extensions.ExtensionToolbarAction
import com.example.extensions.InstalledExtensionItem
import com.example.extensions.XpiValidationResult
import com.example.extensions.XpiValidator
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExtensionPopupFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakePopupSession(val label: String) {
        var closeCount: Int = 0
        fun close() {
            closeCount++
        }
    }

    private fun makeExt(
        id: String = BundledUBlockOriginSpec.EXTENSION_ID,
        name: String = "uBlock Origin",
        enabled: Boolean = true,
        optionsPageUrl: String? = "moz-extension://ublock/dashboard.html",
        hasToolbarAction: Boolean = true,
        hasKnownPopup: Boolean? = null,
    ) = InstalledExtensionItem(
        id = id,
        name = name,
        description = "Test extension",
        version = "1.78.2",
        developer = "Raymond Hill",
        source = ExtensionInstallSource.BUNDLED,
        enabled = enabled,
        optionsPageUrl = optionsPageUrl,
        optionsPageOpenInTab = true,
        homepageUrl = "https://github.com/gorhill/uBlock",
        toolbarAction = if (hasToolbarAction) {
            ExtensionToolbarAction(
                extensionId = id,
                title = name,
                isEnabled = true,
            )
        } else {
            null
        },
        hasKnownPopup = hasKnownPopup,
    )

    private fun buildXpiBytes(manifestJson: String): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("META-INF/mozilla.sf"))
            zos.write("Signature-Version: 1.0\n".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("META-INF/mozilla.rsa"))
            zos.write(byteArrayOf(0x01, 0x02, 0x03))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    @Test
    fun `1_bundled uBlock Origin with known popup resolves Open to ClickAction and OpenAction`() {
        assertTrue(BundledUBlockOriginSpec.HAS_POPUP)
        assertEquals("popup-fenix.html", BundledUBlockOriginSpec.DEFAULT_POPUP_PATH)

        val ublock = makeExt(
            id = BundledUBlockOriginSpec.EXTENSION_ID,
            name = "uBlock Origin",
            hasKnownPopup = BundledUBlockOriginSpec.HAS_POPUP,
        )
        val openDecision = ExtensionActionPolicy.resolveOpen(
            item = ublock,
            hasLiveAction = true,
            isEngineExtensionEnabled = true,
        )
        assertTrue(openDecision is ExtensionOpenDecision.ClickAction)
        assertEquals(ublock.id, (openDecision as ExtensionOpenDecision.ClickAction).extensionId)

        val primary = ExtensionActionPolicy.resolvePrimaryAction(ublock)
        assertTrue(primary is ExtensionPrimaryAction.OpenAction)
        assertTrue((primary as ExtensionPrimaryAction.OpenAction).enabled)
    }

    @Test
    fun `2_coordinator accepts returned popup session handle and publishes initial active state`() {
        val closed = mutableListOf<String>()
        val coordinator = ExtensionPopupCoordinator<FakePopupSession> { session ->
            session.close()
            closed.add(session.label)
        }
        val session = FakePopupSession("ublock-popup")
        val published = coordinator.open(
            extensionId = BundledUBlockOriginSpec.EXTENSION_ID,
            title = "uBlock Origin",
            session = session,
        )
        assertEquals(BundledUBlockOriginSpec.EXTENSION_ID, published.extensionId)
        assertEquals("uBlock Origin", published.title)
        assertTrue(published.isLoading)
        assertEquals(0, published.progress)
        assertNull(published.loadError)
        assertFalse(published.isCrashed)
        assertEquals(session, coordinator.activePopup?.session)
        assertTrue(closed.isEmpty())
    }

    @Test
    fun `3_active popup state updates on title progress and page stop`() {
        val coordinator = ExtensionPopupCoordinator<FakePopupSession> { it.close() }
        val session = FakePopupSession("popup-a")
        coordinator.open("ext-a", "Ext A", session)

        coordinator.updateIfCurrent(session) { it.copy(progress = 55, title = "uBlock Origin — Stats") }
        assertEquals(55, coordinator.activePopup?.progress)
        assertEquals("uBlock Origin — Stats", coordinator.activePopup?.title)

        coordinator.updateIfCurrent(session) { it.copy(isLoading = false, progress = 100) }
        assertFalse(coordinator.activePopup?.isLoading ?: true)
        assertEquals(100, coordinator.activePopup?.progress)
    }

    @Test
    fun `4_dismiss clears popup state and closes underlying session exactly once`() {
        val coordinator = ExtensionPopupCoordinator<FakePopupSession> { it.close() }
        val session = FakePopupSession("popup-dismiss")
        coordinator.open("ext-a", "Ext A", session)

        assertTrue(coordinator.dismiss())
        assertNull(coordinator.activePopup)
        assertEquals(1, session.closeCount)

        // Repeated dismiss is a safe no-op.
        assertFalse(coordinator.dismiss())
        assertEquals(1, session.closeCount)
    }

    @Test
    fun `5_switching popup A to popup B closes A before publishing B`() {
        val events = mutableListOf<String>()
        val coordinator = ExtensionPopupCoordinator<FakePopupSession> { session ->
            session.close()
            events.add("closed:${session.label}")
        }
        val sessionA = FakePopupSession("A")
        val sessionB = FakePopupSession("B")

        coordinator.open("ext-a", "Extension A", sessionA)
        assertEquals(sessionA, coordinator.activePopup?.session)

        val activeB = coordinator.open("ext-b", "Extension B", sessionB)
        assertEquals(listOf("closed:A"), events)
        assertEquals(1, sessionA.closeCount)
        assertEquals(0, sessionB.closeCount)
        assertEquals("ext-b", activeB.extensionId)
        assertEquals(sessionB, coordinator.activePopup?.session)
    }

    @Test
    fun `6_disabling or uninstalling matching extension closes popup while unrelated extension leaves it open`() {
        val coordinator = ExtensionPopupCoordinator<FakePopupSession> { it.close() }
        val session = FakePopupSession("ublock")
        coordinator.open("ext-a", "Extension A", session)

        assertFalse(coordinator.onExtensionDisabledOrUninstalled("ext-other"))
        assertNotNull(coordinator.activePopup)
        assertEquals(0, session.closeCount)

        assertTrue(coordinator.onExtensionDisabledOrUninstalled("ext-a"))
        assertNull(coordinator.activePopup)
        assertEquals(1, session.closeCount)
    }

    @Test
    fun `7_options-only extension with known no-popup routes directly to OpenSettings never homepage or popup`() {
        val optionsOnly = makeExt(
            id = "options-only@example.org",
            name = "Options Only",
            optionsPageUrl = "moz-extension://opts/settings.html",
            hasToolbarAction = true,
            hasKnownPopup = false,
        )

        val openDecision = ExtensionActionPolicy.resolveOpen(
            item = optionsOnly,
            hasLiveAction = true,
            isEngineExtensionEnabled = true,
        )
        assertTrue(openDecision is ExtensionOpenDecision.OpenSettings)
        assertEquals(optionsOnly.id, (openDecision as ExtensionOpenDecision.OpenSettings).extensionId)

        val primary = ExtensionActionPolicy.resolvePrimaryAction(optionsOnly)
        assertTrue(primary is ExtensionPrimaryAction.OpenSettings)
        assertTrue((primary as ExtensionPrimaryAction.OpenSettings).enabled)
    }

    @Test
    fun `8_extension with neither popup nor options reports Unavailable and blocks Open`() {
        val helperOnly = makeExt(
            id = "helper@example.org",
            name = "Helper Only",
            optionsPageUrl = null,
            hasToolbarAction = false,
            hasKnownPopup = false,
        )
        assertTrue(ExtensionActionPolicy.resolvePrimaryAction(helperOnly) is ExtensionPrimaryAction.Unavailable)

        val openDecision = ExtensionActionPolicy.resolveOpen(
            item = helperOnly,
            hasLiveAction = false,
            isEngineExtensionEnabled = true,
        )
        assertTrue(openDecision is ExtensionOpenDecision.Blocked)
    }

    @Test
    fun `9_load error and crash surface on active popup while stale session callbacks are ignored`() {
        val coordinator = ExtensionPopupCoordinator<FakePopupSession> { it.close() }
        val oldSession = FakePopupSession("old")
        val newSession = FakePopupSession("new")

        coordinator.open("ext-a", "Ext A", oldSession)
        coordinator.open("ext-b", "Ext B", newSession)

        // Callback from replaced/closed session must be ignored.
        val staleUpdate = coordinator.updateIfCurrent(oldSession) {
            it.copy(loadError = "Stale error", isCrashed = true)
        }
        assertNull(staleUpdate)
        assertNull(coordinator.activePopup?.loadError)
        assertFalse(coordinator.activePopup?.isCrashed ?: true)

        // Callback from active session surfaces error visibly.
        coordinator.updateIfCurrent(newSession) {
            it.copy(isLoading = false, loadError = "Failed loading extension popup (code 404).")
        }
        assertEquals("Failed loading extension popup (code 404).", coordinator.activePopup?.loadError)
        assertFalse(coordinator.activePopup?.isLoading ?: true)

        // Crash flag also surfaces on active session.
        coordinator.updateIfCurrent(newSession) {
            it.copy(isCrashed = true, loadError = "The extension popup stopped unexpectedly.")
        }
        assertTrue(coordinator.activePopup?.isCrashed ?: false)
    }

    @Test
    fun `10_popup dialog content renders title loading error close and XpiValidator detects popup manifests`() {
        val withPopupBytes = buildXpiBytes(
            """
            {
              "manifest_version": 2,
              "name": "Popup Ext",
              "version": "1.0",
              "browser_action": { "default_popup": "popup.html", "default_title": "Popup Ext" },
              "applications": { "gecko": { "id": "popup@example.org" } }
            }
            """.trimIndent(),
        )
        val withPopupResult = XpiValidator.validateStream(ByteArrayInputStream(withPopupBytes))
        assertTrue(withPopupResult is XpiValidationResult.Valid)
        assertEquals(true, (withPopupResult as XpiValidationResult.Valid).preview.hasDeclaredPopup)

        val optionsOnlyBytes = buildXpiBytes(
            """
            {
              "manifest_version": 2,
              "name": "Options Ext",
              "version": "1.0",
              "options_ui": { "page": "options.html", "open_in_tab": true },
              "applications": { "gecko": { "id": "options@example.org" } }
            }
            """.trimIndent(),
        )
        val optionsOnlyResult = XpiValidator.validateStream(ByteArrayInputStream(optionsOnlyBytes))
        assertTrue(optionsOnlyResult is XpiValidationResult.Valid)
        assertEquals(false, (optionsOnlyResult as XpiValidationResult.Valid).preview.hasDeclaredPopup)

        var dismissed = 0
        composeTestRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = false) {
                ExtensionPopupDialogContent(
                    extensionId = BundledUBlockOriginSpec.EXTENSION_ID,
                    title = "uBlock Origin",
                    isLoading = true,
                    progress = 45,
                    loadError = "Failed loading extension popup (code 500).",
                    isCrashed = false,
                    onDismiss = { dismissed++ },
                ) { mod ->
                    Box(modifier = mod.fillMaxSize()) {
                        Text("Real GeckoView Surface Slot")
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("extension_popup_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("extension_popup_title").assertIsDisplayed()
        composeTestRule.onNodeWithText("uBlock Origin").assertIsDisplayed()
        composeTestRule.onNodeWithTag("extension_popup_loading").assertIsDisplayed()
        composeTestRule.onNodeWithTag("extension_popup_error").assertIsDisplayed()
        composeTestRule.onNodeWithText("Failed loading extension popup (code 500).").assertIsDisplayed()
        composeTestRule.onNodeWithTag("extension_popup_close").performClick()
        assertEquals(1, dismissed)
    }
}
