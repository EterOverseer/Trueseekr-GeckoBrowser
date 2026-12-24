package com.example.extensions

import android.content.Context
import java.io.InputStream
import java.security.MessageDigest

/**
 * Metadata and reviewed provisioning rules for the unmodified, Mozilla-signed
 * official uBlock Origin XPI bundled in `app/src/main/assets/extensions/ublock-origin.xpi`.
 */
object BundledUBlockOriginSpec {
    const val EXTENSION_ID = "uBlock0@raymondhill.net"
    const val DISPLAY_NAME = "uBlock Origin"
    const val BUNDLED_VERSION = "1.78.2"
    const val ASSET_PATH = "extensions/ublock-origin.xpi"
    const val ASSET_RESOURCE_URI = "resource://android/assets/$ASSET_PATH"
    const val EXPECTED_SIZE_BYTES = 4_650_809L
    const val EXPECTED_SHA256 = "8e2ab7a53250b3543318fe5bf98c5017333296b5d24d6070add67142818d10fe"
    const val OFFICIAL_AMO_URL = "https://addons.mozilla.org/en-US/firefox/addon/ublock-origin/"
    const val OFFICIAL_XPI_URL = "https://addons.mozilla.org/firefox/downloads/file/5456990/ublock_origin-1.78.2.xpi"
    const val SOURCE_REPO_URL = "https://github.com/gorhill/uBlock"
    const val LICENSE_SPDX = "GPL-3.0-only"
    const val HAS_POPUP = true
    const val DEFAULT_POPUP_PATH = "popup-fenix.html"

    val REVIEWED_PERMISSIONS: Set<String> = setOf(
        "alarms",
        "dns",
        "menus",
        "privacy",
        "publicSuffix",
        "storage",
        "tabs",
        "unlimitedStorage",
        "webNavigation",
        "webRequest",
        "webRequestBlocking",
    )

    val REVIEWED_ORIGINS: Set<String> = setOf(
        "<all_urls>",
        "http://*/*",
        "https://*/*",
        "file://*/*",
        "https://easylist.to/*",
        "https://*.fanboy.co.nz/*",
        "https://filterlists.com/*",
        "https://forums.lanik.us/*",
        "https://github.com/*",
        "https://*.github.io/*",
        "https://github.com/uBlockOrigin/*",
        "https://ublockorigin.github.io/*",
        "https://*.reddit.com/r/uBlockOrigin/*",
    )

    val REVIEWED_DATA_COLLECTION_PERMISSIONS: Set<String> = setOf(
        "none",
    )

    fun shouldProvisionOnStartup(
        installedIds: Set<String>,
        alreadyProvisioned: Boolean,
        removedByUser: Boolean,
    ): Boolean {
        if (EXTENSION_ID in installedIds) return false
        if (removedByUser) return false
        if (alreadyProvisioned) return false
        return true
    }

    fun isReviewedInstallPrompt(
        extensionId: String,
        isProvisioningBundledUBlock: Boolean,
        permissions: Collection<String>,
        origins: Collection<String>,
        dataCollectionPermissions: Collection<String>,
    ): Boolean {
        if (!isProvisioningBundledUBlock) return false
        if (extensionId != EXTENSION_ID) return false
        return permissions.all { it in REVIEWED_PERMISSIONS } &&
            origins.all { it in REVIEWED_ORIGINS } &&
            dataCollectionPermissions.all { it in REVIEWED_DATA_COLLECTION_PERMISSIONS }
    }

    fun computeSha256Hex(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    sealed interface AssetVerificationResult {
        data class Verified(val sha256: String) : AssetVerificationResult
        data class Failed(val reason: String) : AssetVerificationResult
    }

    fun verifyBundledAsset(context: Context): AssetVerificationResult {
        return try {
            val actualHash = context.assets.open(ASSET_PATH).use { stream ->
                computeSha256Hex(stream)
            }
            if (actualHash.equals(EXPECTED_SHA256, ignoreCase = true)) {
                AssetVerificationResult.Verified(actualHash)
            } else {
                AssetVerificationResult.Failed(
                    "Bundled uBlock Origin checksum mismatch (expected $EXPECTED_SHA256, got $actualHash).",
                )
            }
        } catch (t: Throwable) {
            AssetVerificationResult.Failed(
                "Bundled uBlock Origin package unavailable at $ASSET_PATH: ${t.message ?: "missing asset"}",
            )
        }
    }
}
