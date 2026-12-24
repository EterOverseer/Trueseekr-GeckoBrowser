package com.example.extensions

import android.graphics.Bitmap
import org.mozilla.geckoview.GeckoSession

enum class ExtensionManagerTab {
    INSTALLED,
    BROWSE_AMO,
    IMPORT_XPI,
}

enum class ExtensionInstallSource(val label: String) {
    AMO("Mozilla Add-ons (AMO)"),
    LOCAL_XPI("Imported .xpi"),
    BUILT_IN("Built-in System"),
    UNKNOWN("Unknown Source"),
}

enum class ExtensionCompatibilityStatus(val label: String) {
    COMPATIBLE("Compatible"),
    PARTIALLY_SUPPORTED("Partially Supported"),
    UNSUPPORTED_API("Unsupported API"),
    INSTALL_FAILED("Install Failed"),
    NEEDS_UPDATE("Needs Update"),
    DISABLED("Disabled"),
}

enum class PermissionRiskLevel {
    LOW,
    MEDIUM,
    HIGH,
}

data class ExtensionPermissionInfo(
    val rawName: String,
    val title: String,
    val explanation: String,
    val risk: PermissionRiskLevel,
    val isOrigin: Boolean = false,
)

data class ExtensionToolbarAction(
    val extensionId: String,
    val title: String,
    val badgeText: String = "",
    val badgeBackgroundColor: Int? = null,
    val badgeTextColor: Int? = null,
    val isPageAction: Boolean = false,
    val isEnabled: Boolean = true,
    val iconBitmap: Bitmap? = null,
)

data class InstalledExtensionItem(
    val id: String,
    val name: String,
    val description: String,
    val version: String,
    val developer: String,
    val source: ExtensionInstallSource,
    val enabled: Boolean,
    val iconUrl: String? = null,
    val iconBitmap: Bitmap? = null,
    val optionsPageUrl: String? = null,
    val optionsPageOpenInTab: Boolean = true,
    val permissions: List<String> = emptyList(),
    val origins: List<String> = emptyList(),
    val optionalPermissions: List<String> = emptyList(),
    val approvedPermissions: List<String> = emptyList(),
    val approvedOrigins: List<String> = emptyList(),
    val compatibility: ExtensionCompatibilityStatus = ExtensionCompatibilityStatus.COMPATIBLE,
    val compatibilityNote: String = "",
    val updateAvailable: Boolean = false,
    val latestVersion: String? = null,
    val lastError: String? = null,
    val homepageUrl: String? = null,
    val toolbarAction: ExtensionToolbarAction? = null,
) {
    val hasOptionsPage: Boolean
        get() = !optionsPageUrl.isNullOrBlank()
}

enum class AmoCategory(val id: String, val label: String, val querySlug: String?) {
    RECOMMENDED("recommended", "Recommended", null),
    POPULAR("popular", "Popular", null),
    PRIVACY("privacy-security", "Privacy", "privacy-security"),
    APPEARANCE("appearance", "Appearance", "appearance"),
    SEARCH_TOOLS("search-tools", "Search", "search-tools"),
    TABS("tabs", "Tabs", "tabs"),
    DOWNLOADS("download-management", "Downloads", "download-management"),
}

data class AmoAddonItem(
    val id: Long,
    val guid: String,
    val slug: String,
    val name: String,
    val summary: String,
    val description: String,
    val version: String,
    val developer: String,
    val iconUrl: String?,
    val xpiDownloadUrl: String?,
    val ratingAverage: Double,
    val ratingCount: Int,
    val reviewUrl: String,
    val homepageUrl: String?,
    val isAndroidCompatible: Boolean,
    val isRecommended: Boolean,
    val weeklyUsers: Int,
    val permissions: List<String>,
)

data class XpiManifestPreview(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val manifestVersion: Int,
    val developer: String,
    val permissions: List<String>,
    val hostPermissions: List<String>,
    val optionalPermissions: List<String>,
    val hasMozillaSignatureFiles: Boolean,
    val compatibility: ExtensionCompatibilityStatus,
    val compatibilityNote: String,
    val entryCount: Int,
    val totalBytes: Long,
)

sealed interface XpiValidationResult {
    data class Valid(val preview: XpiManifestPreview) : XpiValidationResult
    data class Unsigned(val preview: XpiManifestPreview, val reason: String) : XpiValidationResult
    data class Invalid(val reason: String) : XpiValidationResult
}

data class PendingExtensionPermissionPrompt(
    val requestId: String,
    val extensionId: String,
    val extensionName: String,
    val version: String,
    val source: ExtensionInstallSource,
    val isUpdate: Boolean,
    val isOptionalPermissionRequest: Boolean,
    val requestedPermissions: List<ExtensionPermissionInfo>,
    val requestedOrigins: List<ExtensionPermissionInfo>,
)

data class ExtensionUpdateSummary(
    val checkedCount: Int,
    val updatedCount: Int,
    val failedCount: Int,
    val failures: List<String>,
    val checkedAtMs: Long,
)

data class ExtensionPopupState(
    val extensionId: String,
    val title: String,
    val session: GeckoSession,
)
