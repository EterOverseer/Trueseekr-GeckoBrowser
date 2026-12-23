package com.example

import com.example.browser.BrowserActionId
import com.example.browser.BrowserActionRegistry
import com.example.browser.engine.BrowserEngineSettings
import com.example.browser.engine.GeckoSessionStateCodec
import com.example.data.workspace.WorkspaceDataManager
import com.example.extensions.AmoApiClient
import com.example.extensions.ExtensionCompatibilityStatus
import com.example.extensions.ExtensionPermissionExplainer
import com.example.extensions.PermissionRiskLevel
import com.example.extensions.XpiValidationResult
import com.example.extensions.XpiValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class GeckoViewAndExtensionsUnitTest {

    @Test
    fun workspaceFolderIsIsolatedFromWebViewRelease() {
        assertEquals("2seekr-gecko", WorkspaceDataManager.WORKSPACE_FOLDER_NAME)
        assertFalse(WorkspaceDataManager.WORKSPACE_FOLDER_NAME == "2seekr")
    }

    @Test
    fun browserActionRegistryIncludesExtensionsInDefaultMenu() {
        assertTrue(BrowserActionRegistry.defaultMenuIds.contains(BrowserActionId.EXTENSIONS.id))
        assertTrue(BrowserActionRegistry.allActions.any { it.id == BrowserActionId.EXTENSIONS.id })
    }

    @Test
    fun browserEngineSettingsHasSafeDefaults() {
        val defaults = BrowserEngineSettings()
        assertTrue(defaults.javaScriptEnabled)
        assertTrue(defaults.trackingProtectionEnabled)
        assertFalse(defaults.desktopMode)
        assertFalse(defaults.privateMode)
        assertNull(defaults.userAgentOverride)
    }

    @Test
    fun geckoSessionStateCodecHandlesNullEmptyAndCorruptInputs() {
        assertNull(GeckoSessionStateCodec.encode(null))
        assertNull(GeckoSessionStateCodec.decode(null))
        assertNull(GeckoSessionStateCodec.decode(ByteArray(0)))
        assertNull(GeckoSessionStateCodec.decode("   ".toByteArray(Charsets.UTF_8)))
        assertNull(GeckoSessionStateCodec.decode("not-a-valid-gecko-state".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun permissionExplainerAssignsRiskAndCompatibilityAccurately() {
        val allUrls = ExtensionPermissionExplainer.explainPermission("<all_urls>")
        assertEquals(PermissionRiskLevel.HIGH, allUrls.risk)
        assertTrue(allUrls.isOrigin)

        val storage = ExtensionPermissionExplainer.explainPermission("storage")
        assertEquals(PermissionRiskLevel.LOW, storage.risk)
        assertFalse(storage.isOrigin)

        val tabs = ExtensionPermissionExplainer.explainPermission("tabs")
        assertEquals(PermissionRiskLevel.MEDIUM, tabs.risk)

        assertTrue(ExtensionPermissionExplainer.isOriginPattern("https://*.example.com/*"))
        assertFalse(ExtensionPermissionExplainer.isOriginPattern("webRequest"))

        val (compatOk, _) = ExtensionPermissionExplainer.assessCompatibility(listOf("storage", "tabs"), manifestVersion = 2)
        assertEquals(ExtensionCompatibilityStatus.COMPATIBLE, compatOk)

        val (compatMv3, noteMv3) = ExtensionPermissionExplainer.assessCompatibility(listOf("storage"), manifestVersion = 3)
        assertEquals(ExtensionCompatibilityStatus.COMPATIBLE, compatMv3)
        assertTrue(noteMv3.contains("Manifest V3"))

        val (compatPartial, _) = ExtensionPermissionExplainer.assessCompatibility(listOf("bookmarks"), manifestVersion = 2)
        assertEquals(ExtensionCompatibilityStatus.PARTIALLY_SUPPORTED, compatPartial)

        val (compatUnsupported, _) = ExtensionPermissionExplainer.assessCompatibility(listOf("devtools"), manifestVersion = 2)
        assertEquals(ExtensionCompatibilityStatus.UNSUPPORTED_API, compatUnsupported)
    }

    @Test
    fun xpiValidatorAcceptsSignedXpiArchive() {
        val manifest = """
            {
              "manifest_version": 2,
              "name": "Sample Reader Shield",
              "version": "1.2.3",
              "description": "Blocks trackers",
              "author": "Test Dev",
              "browser_specific_settings": {
                "gecko": { "id": "shield@example.org" }
              },
              "permissions": ["storage", "tabs", "https://*.example.org/*"]
            }
        """.trimIndent()
        val zipBytes = buildZip(
            "manifest.json" to manifest.toByteArray(Charsets.UTF_8),
            "META-INF/mozilla.sf" to "Signature-Version: 1.0".toByteArray(Charsets.UTF_8),
            "META-INF/mozilla.rsa" to byteArrayOf(0x30, 0x03),
        )
        val result = XpiValidator.validateStream(ByteArrayInputStream(zipBytes))
        assertTrue("Expected Valid, got $result", result is XpiValidationResult.Valid)
        val preview = (result as XpiValidationResult.Valid).preview
        assertEquals("shield@example.org", preview.id)
        assertEquals("Sample Reader Shield", preview.name)
        assertEquals("1.2.3", preview.version)
        assertTrue(preview.hasMozillaSignatureFiles)
        assertEquals(listOf("storage", "tabs"), preview.permissions)
        assertEquals(listOf("https://*.example.org/*"), preview.hostPermissions)
    }

    @Test
    fun xpiValidatorFlagsUnsignedXpiWithoutBypass() {
        val manifest = """
            {
              "manifest_version": 3,
              "name": "Unsigned Tool",
              "version": "0.1.0",
              "permissions": ["activeTab"]
            }
        """.trimIndent()
        val zipBytes = buildZip(
            "manifest.json" to manifest.toByteArray(Charsets.UTF_8),
        )
        val result = XpiValidator.validateStream(ByteArrayInputStream(zipBytes))
        assertTrue("Expected Unsigned, got $result", result is XpiValidationResult.Unsigned)
        val unsigned = result as XpiValidationResult.Unsigned
        assertFalse(unsigned.preview.hasMozillaSignatureFiles)
        assertTrue(unsigned.reason.contains("signing"))
    }

    @Test
    fun xpiValidatorRejectsZipSlipMissingManifestAndBadVersion() {
        val zipSlip = buildZip(
            "../evil.txt" to "boom".toByteArray(Charsets.UTF_8),
            "manifest.json" to """{"manifest_version":2,"name":"Bad","version":"1.0"}""".toByteArray(Charsets.UTF_8),
        )
        assertTrue(XpiValidator.validateStream(ByteArrayInputStream(zipSlip)) is XpiValidationResult.Invalid)

        val missingManifest = buildZip(
            "README.md" to "hello".toByteArray(Charsets.UTF_8),
        )
        assertTrue(XpiValidator.validateStream(ByteArrayInputStream(missingManifest)) is XpiValidationResult.Invalid)

        val badVersion = buildZip(
            "manifest.json" to """{"manifest_version":9,"name":"Future","version":"1.0"}""".toByteArray(Charsets.UTF_8),
        )
        assertTrue(XpiValidator.validateStream(ByteArrayInputStream(badVersion)) is XpiValidationResult.Invalid)
    }

    @Test
    fun amoApiClientParsesSearchResponseWithCompatRatingsAndDownloadUrl() {
        val sampleJson = """
            {
              "results": [
                {
                  "id": 607454,
                  "guid": "uBlock0@raymondhill.net",
                  "slug": "ublock-origin",
                  "name": { "en-US": "uBlock Origin" },
                  "summary": { "en-US": "Wide-spectrum content blocker." },
                  "average_daily_users": 8500000,
                  "promoted": { "category": "recommended" },
                  "authors": [{ "name": "Raymond Hill" }],
                  "ratings": { "average": 4.8, "count": 19500 },
                  "icon_url": "https://addons.mozilla.org/user-media/addon_icons/607/607454-64.png",
                  "current_version": {
                    "version": "1.61.0",
                    "compatibility": { "android": { "min": "113.0" } },
                    "file": {
                      "url": "https://addons.mozilla.org/firefox/downloads/file/1234/ublock_origin-1.61.0.xpi",
                      "permissions": ["webRequest", "webRequestBlocking", "<all_urls>"]
                    }
                  }
                },
                {
                  "id": 999999,
                  "guid": "",
                  "slug": "broken-entry"
                }
              ]
            }
        """.trimIndent()
        val client = AmoApiClient()
        val items = client.parseSearchResponse(sampleJson)
        assertEquals(1, items.size)
        val item = items.single()
        assertEquals("uBlock Origin", item.name)
        assertEquals("uBlock0@raymondhill.net", item.guid)
        assertEquals("1.61.0", item.version)
        assertEquals("Raymond Hill", item.developer)
        assertTrue(item.isAndroidCompatible)
        assertTrue(item.isRecommended)
        assertEquals(4.8, item.ratingAverage, 0.001)
        assertEquals(19500, item.ratingCount)
        assertEquals(
            "https://addons.mozilla.org/firefox/downloads/file/1234/ublock_origin-1.61.0.xpi",
            item.xpiDownloadUrl,
        )
        assertTrue(item.reviewUrl.contains("ublock-origin"))
    }

    private fun buildZip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
