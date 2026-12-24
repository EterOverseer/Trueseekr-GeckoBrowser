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
    BUNDLED("Bundled with App"),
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
    val hasKnownPopup: Boolean? = null,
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
    val hasDeclaredPopup: Boolean? = null,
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
    val isLoading: Boolean = true,
    val progress: Int = 0,
    val currentUrl: String = "",
    val loadError: String? = null,
    val isCrashed: Boolean = false,
)

sealed interface ExtensionOpenDecision {
    data class ClickAction(val extensionId: String) : ExtensionOpenDecision
    data class OpenSettings(val extensionId: String) : ExtensionOpenDecision
    data class Blocked(val message: String) : ExtensionOpenDecision
}

sealed interface ExtensionSettingsDecision {
    data class OpenOptionsUrl(
        val url: String,
        val openInTab: Boolean,
    ) : ExtensionSettingsDecision
    data class Unavailable(val message: String) : ExtensionSettingsDecision
}

/**
 * Single primary action displayed on an Extension Manager card.
 * Guarantees an extension NEVER shows both Settings and Open simultaneously.
 */
sealed interface ExtensionPrimaryAction {
    data class OpenAction(val enabled: Boolean, val label: String = "Open") : ExtensionPrimaryAction
    data class OpenSettings(val enabled: Boolean, val label: String = "Settings") : ExtensionPrimaryAction
    data class Unavailable(val message: String) : ExtensionPrimaryAction
}

/**
 * Pure-Kotlin action routing rules guaranteeing that:
 * - Disabled extensions are always blocked with a clear status message.
 * - Extensions known to have no popup but declaring an options page route directly to Settings.
 * - Extensions with a live toolbar action invoke WebExtension.Action.click() so GeckoView opens the real popup.
 * - Extensions with unknown popup state and no live action remain Blocked rather than redirecting blindly to Settings.
 */
object ExtensionActionPolicy {
    fun resolveOpen(
        item: InstalledExtensionItem?,
        hasLiveAction: Boolean,
        isEngineExtensionEnabled: Boolean = item?.enabled ?: false,
    ): ExtensionOpenDecision {
        if (item != null && (!item.enabled || !isEngineExtensionEnabled)) {
            return ExtensionOpenDecision.Blocked("Enable ${item.name} first to use its action.")
        }
        if (!isEngineExtensionEnabled) {
            return ExtensionOpenDecision.Blocked("Enable this extension first to use its action.")
        }
        if (item != null && item.hasKnownPopup == false && item.hasOptionsPage) {
            return ExtensionOpenDecision.OpenSettings(item.id)
        }
        if (!hasLiveAction) {
            val message = if (item != null && item.toolbarAction == null) {
                "This extension does not provide a toolbar action."
            } else {
                "This extension's toolbar action is currently unavailable. Refreshing extension state."
            }
            return ExtensionOpenDecision.Blocked(message)
        }
        return ExtensionOpenDecision.ClickAction(item?.id.orEmpty())
    }

    fun resolveSettings(item: InstalledExtensionItem?): ExtensionSettingsDecision {
        val url = item?.optionsPageUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (url == null) {
            return ExtensionSettingsDecision.Unavailable(
                "This extension does not provide a settings/options page.",
            )
        }
        return ExtensionSettingsDecision.OpenOptionsUrl(
            url = url,
            openInTab = item.optionsPageOpenInTab,
        )
    }

    fun shouldClosePopup(
        activePopupExtensionId: String?,
        changedExtensionId: String,
        removedOrDisabled: Boolean,
    ): Boolean = removedOrDisabled && activePopupExtensionId != null && activePopupExtensionId == changedExtensionId

    fun resolvePrimaryAction(item: InstalledExtensionItem): ExtensionPrimaryAction = when {
        item.hasKnownPopup == true -> ExtensionPrimaryAction.OpenAction(
            enabled = item.enabled && (item.toolbarAction?.isEnabled != false),
        )
        item.hasKnownPopup == false && item.hasOptionsPage -> ExtensionPrimaryAction.OpenSettings(
            enabled = item.enabled,
        )
        item.toolbarAction != null -> ExtensionPrimaryAction.OpenAction(
            enabled = item.enabled && item.toolbarAction.isEnabled,
        )
        item.hasOptionsPage -> ExtensionPrimaryAction.OpenSettings(
            enabled = item.enabled,
        )
        else -> ExtensionPrimaryAction.Unavailable(
            message = "No popup or settings",
        )
    }
}

/**
 * Pure-Kotlin coordinator encapsulating popup session replacement, dismissal,
 * disable/uninstall cleanup, and stale-callback guarding.
 */
internal class ExtensionPopupCoordinator<S : Any>(
    private val closeSession: (S) -> Unit,
) {
    data class ActivePopup<S : Any>(
        val extensionId: String,
        val title: String,
        val session: S,
        val isLoading: Boolean = true,
        val progress: Int = 0,
        val currentUrl: String = "",
        val loadError: String? = null,
        val isCrashed: Boolean = false,
    )

    var activePopup: ActivePopup<S>? = null
        private set

    fun open(extensionId: String, title: String, session: S): ActivePopup<S> {
        val previous = activePopup
        activePopup = null
        if (previous != null && previous.session !== session) {
            closeSession(previous.session)
        }
        val next = ActivePopup(
            extensionId = extensionId,
            title = title,
            session = session,
            isLoading = true,
            progress = 0,
        )
        activePopup = next
        return next
    }

    fun dismiss(onlyIfSession: S? = null): Boolean {
        val current = activePopup ?: return false
        if (onlyIfSession != null && current.session !== onlyIfSession) {
            return false
        }
        activePopup = null
        closeSession(current.session)
        return true
    }

    fun onExtensionDisabledOrUninstalled(extensionId: String): Boolean {
        if (!ExtensionActionPolicy.shouldClosePopup(activePopup?.extensionId, extensionId, removedOrDisabled = true)) {
            return false
        }
        return dismiss()
    }

    fun updateIfCurrent(
        session: S,
        transform: (ActivePopup<S>) -> ActivePopup<S>,
    ): ActivePopup<S>? {
        val current = activePopup ?: return null
        if (current.session !== session) return null
        val updated = transform(current)
        activePopup = updated
        return updated
    }
}

