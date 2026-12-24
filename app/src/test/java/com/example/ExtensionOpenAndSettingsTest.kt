package com.example

import com.example.extensions.ExtensionActionPolicy
import com.example.extensions.ExtensionInstallSource
import com.example.extensions.ExtensionOpenDecision
import com.example.extensions.ExtensionSettingsDecision
import com.example.extensions.ExtensionToolbarAction
import com.example.extensions.InstalledExtensionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionOpenAndSettingsTest {

    private fun sampleExtension(
        id: String = "ext@example.org",
        name: String = "Sample Ext",
        enabled: Boolean = true,
        optionsPageUrl: String? = "moz-extension://abc123/options.html",
        optionsPageOpenInTab: Boolean = true,
        toolbarAction: ExtensionToolbarAction? = ExtensionToolbarAction(
            extensionId = id,
            title = name,
            isEnabled = true,
        ),
    ) = InstalledExtensionItem(
        id = id,
        name = name,
        description = "Test extension",
        version = "1.0.0",
        developer = "Test Dev",
        source = ExtensionInstallSource.AMO,
        enabled = enabled,
        optionsPageUrl = optionsPageUrl,
        optionsPageOpenInTab = optionsPageOpenInTab,
        toolbarAction = toolbarAction,
    )

    @Test
    fun `extension with popup resolves Open to ClickAction`() {
        val ext = sampleExtension(optionsPageUrl = "moz-extension://popup/options.html")
        val decision = ExtensionActionPolicy.resolveOpen(
            item = ext,
            hasLiveAction = true,
            isEngineExtensionEnabled = true,
        )
        assertTrue(decision is ExtensionOpenDecision.ClickAction)
        assertEquals(ext.id, (decision as ExtensionOpenDecision.ClickAction).extensionId)
    }

    @Test
    fun `extension with toolbar action and no options page still resolves Open to ClickAction`() {
        val ext = sampleExtension(optionsPageUrl = null)
        val decision = ExtensionActionPolicy.resolveOpen(
            item = ext,
            hasLiveAction = true,
            isEngineExtensionEnabled = true,
        )
        assertTrue(decision is ExtensionOpenDecision.ClickAction)
        assertEquals(ext.id, (decision as ExtensionOpenDecision.ClickAction).extensionId)
    }

    @Test
    fun `extension with options page resolves Settings to OpenOptionsUrl preserving openInTab`() {
        val extInTab = sampleExtension(
            optionsPageUrl = "moz-extension://opt/settings.html",
            optionsPageOpenInTab = true,
        )
        val tabDecision = ExtensionActionPolicy.resolveSettings(extInTab)
        assertEquals(
            ExtensionSettingsDecision.OpenOptionsUrl(
                url = "moz-extension://opt/settings.html",
                openInTab = true,
            ),
            tabDecision,
        )

        val extInline = sampleExtension(
            optionsPageUrl = "  moz-extension://opt/inline.html  ",
            optionsPageOpenInTab = false,
        )
        val inlineDecision = ExtensionActionPolicy.resolveSettings(extInline)
        assertEquals(
            ExtensionSettingsDecision.OpenOptionsUrl(
                url = "moz-extension://opt/inline.html",
                openInTab = false,
            ),
            inlineDecision,
        )
    }

    @Test
    fun `extension without options page reports hasOptionsPage false and Unavailable Settings`() {
        val extNull = sampleExtension(optionsPageUrl = null)
        val extBlank = sampleExtension(optionsPageUrl = "   ")
        assertFalse(extNull.hasOptionsPage)
        assertFalse(extBlank.hasOptionsPage)
        assertTrue(ExtensionActionPolicy.resolveSettings(extNull) is ExtensionSettingsDecision.Unavailable)
        assertTrue(ExtensionActionPolicy.resolveSettings(extBlank) is ExtensionSettingsDecision.Unavailable)
        assertTrue(ExtensionActionPolicy.resolveSettings(null) is ExtensionSettingsDecision.Unavailable)
    }

    @Test
    fun `extension with no toolbar action blocks Open instead of opening Settings`() {
        val ext = sampleExtension(
            optionsPageUrl = "moz-extension://no-action/options.html",
            toolbarAction = null,
        )
        val decision = ExtensionActionPolicy.resolveOpen(
            item = ext,
            hasLiveAction = false,
            isEngineExtensionEnabled = true,
        )
        assertTrue(decision is ExtensionOpenDecision.Blocked)
        assertTrue((decision as ExtensionOpenDecision.Blocked).message.contains("does not provide a toolbar action"))
    }

    @Test
    fun `disabled extension blocks Open even if live action exists`() {
        val extDisabledUi = sampleExtension(enabled = false)
        val decisionUi = ExtensionActionPolicy.resolveOpen(
            item = extDisabledUi,
            hasLiveAction = true,
            isEngineExtensionEnabled = true,
        )
        assertTrue(decisionUi is ExtensionOpenDecision.Blocked)
        assertTrue((decisionUi as ExtensionOpenDecision.Blocked).message.contains("Enable"))

        val extEnabledUiEngineDisabled = sampleExtension(enabled = true)
        val decisionEngine = ExtensionActionPolicy.resolveOpen(
            item = extEnabledUiEngineDisabled,
            hasLiveAction = true,
            isEngineExtensionEnabled = false,
        )
        assertTrue(decisionEngine is ExtensionOpenDecision.Blocked)
        assertTrue((decisionEngine as ExtensionOpenDecision.Blocked).message.contains("Enable"))
    }

    @Test
    fun `missing live action does NOT redirect Open to Settings even when optionsPageUrl exists`() {
        val ext = sampleExtension(
            optionsPageUrl = "moz-extension://has-options/options.html",
            toolbarAction = ExtensionToolbarAction(
                extensionId = "ext@example.org",
                title = "Has Options",
                isEnabled = true,
            ),
        )
        val decision = ExtensionActionPolicy.resolveOpen(
            item = ext,
            hasLiveAction = false,
            isEngineExtensionEnabled = true,
        )
        assertTrue("Expected Blocked, never redirect to Settings", decision is ExtensionOpenDecision.Blocked)
        assertTrue((decision as ExtensionOpenDecision.Blocked).message.contains("unavailable"))
    }

    @Test
    fun `shouldClosePopup closes active popup only for matching disabled or uninstalled extension`() {
        assertTrue(
            ExtensionActionPolicy.shouldClosePopup(
                activePopupExtensionId = "ext-a",
                changedExtensionId = "ext-a",
                removedOrDisabled = true,
            ),
        )
        assertFalse(
            ExtensionActionPolicy.shouldClosePopup(
                activePopupExtensionId = "ext-a",
                changedExtensionId = "ext-b",
                removedOrDisabled = true,
            ),
        )
        assertFalse(
            ExtensionActionPolicy.shouldClosePopup(
                activePopupExtensionId = "ext-a",
                changedExtensionId = "ext-a",
                removedOrDisabled = false,
            ),
        )
        assertFalse(
            ExtensionActionPolicy.shouldClosePopup(
                activePopupExtensionId = null,
                changedExtensionId = "ext-a",
                removedOrDisabled = true,
            ),
        )
    }
}
