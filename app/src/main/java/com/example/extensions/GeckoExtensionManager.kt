package com.example.extensions

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.browser.engine.GeckoRuntimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebRequestError
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Production Firefox WebExtensions Manager powered directly by Mozilla GeckoView's
 * [WebExtensionController]. Handles AMO installation, SAF `.xpi` import, permission
 * confirmation prompts, enable/disable, uninstall, updates, toolbar actions,
 * options pages, decoded icons, and [GeckoSession]-backed extension popups.
 */
class GeckoExtensionManager private constructor(
    private val context: Context,
) {
    companion object {
        private const val TAG = "GeckoExtensionManager"
        private const val PREFS_NAME = "trueseekr_gecko_extensions"
        private const val KEY_SOURCES = "extension_sources_json"
        private const val KEY_APPROVED_PERMS = "approved_permissions_json"
        private const val KEY_POPUP_CAPABILITY = "popup_capability_json"
        private const val KEY_FAILED_EXTS = "failed_installs_json"
        private const val KEY_BUNDLED_UBLOCK_PROVISIONED = "bundled_ublock_provisioned_v1"
        private const val KEY_BUNDLED_UBLOCK_USER_REMOVED = "bundled_ublock_user_removed_v1"
        private const val ICON_SIZE_PX = 96

        @Volatile
        private var instance: GeckoExtensionManager? = null

        fun getInstance(context: Context): GeckoExtensionManager {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: GeckoExtensionManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val amoClient = AmoApiClient()

    private val controller: WebExtensionController
        get() = GeckoRuntimeProvider.getOrCreate(context).webExtensionController

    private val liveExtensions = ConcurrentHashMap<String, WebExtension>()
    private val registeredExtensionRefs = ConcurrentHashMap<String, WebExtension>()
    private val actionDelegateAttachedIds = ConcurrentHashMap.newKeySet<String>()
    private val liveActionOwnerRefs = ConcurrentHashMap<String, WebExtension>()
    private val liveActions = ConcurrentHashMap<String, WebExtension.Action>()
    private val livePageActionFlags = ConcurrentHashMap<String, Boolean>()
    private val popupCapabilityMap = ConcurrentHashMap<String, Boolean>()
    private val extensionIcons = ConcurrentHashMap<String, Bitmap>()
    private val actionIcons = ConcurrentHashMap<String, Bitmap>()
    private val pendingInstallPromptResults =
        ConcurrentHashMap<String, GeckoResult<WebExtension.PermissionPromptResponse>>()
    private val pendingAllowOrDenyResults =
        ConcurrentHashMap<String, GeckoResult<AllowOrDeny>>()
    private val sourceMap = ConcurrentHashMap<String, ExtensionInstallSource>()
    private val approvedPermsMap = ConcurrentHashMap<String, Pair<List<String>, List<String>>>()
    private val lastErrors = ConcurrentHashMap<String, String>()
    private val popupCoordinator = ExtensionPopupCoordinator<GeckoSession> { session ->
        runCatching { session.close() }
            .onFailure { Log.w(TAG, "popup_session_close_failed", it) }
    }

    private val _installedExtensions = MutableStateFlow<List<InstalledExtensionItem>>(emptyList())
    val installedExtensions: StateFlow<List<InstalledExtensionItem>> = _installedExtensions.asStateFlow()

    private val _toolbarActions = MutableStateFlow<List<ExtensionToolbarAction>>(emptyList())
    val toolbarActions: StateFlow<List<ExtensionToolbarAction>> = _toolbarActions.asStateFlow()

    private val _pendingPrompt = MutableStateFlow<PendingExtensionPermissionPrompt?>(null)
    val pendingPrompt: StateFlow<PendingExtensionPermissionPrompt?> = _pendingPrompt.asStateFlow()

    private val _amoResults = MutableStateFlow<List<AmoAddonItem>>(emptyList())
    val amoResults: StateFlow<List<AmoAddonItem>> = _amoResults.asStateFlow()

    private val _amoLoading = MutableStateFlow(false)
    val amoLoading: StateFlow<Boolean> = _amoLoading.asStateFlow()

    private val _amoError = MutableStateFlow<String?>(null)
    val amoError: StateFlow<String?> = _amoError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _lastUpdateSummary = MutableStateFlow<ExtensionUpdateSummary?>(null)
    val lastUpdateSummary: StateFlow<ExtensionUpdateSummary?> = _lastUpdateSummary.asStateFlow()

    private val _activePopup = MutableStateFlow<ExtensionPopupState?>(null)
    val activePopup: StateFlow<ExtensionPopupState?> = _activePopup.asStateFlow()

    private val _pendingOpenUrl = MutableStateFlow<String?>(null)
    val pendingOpenUrl: StateFlow<String?> = _pendingOpenUrl.asStateFlow()

    @Volatile
    private var delegatesAttached = false

    @Volatile
    private var pendingInstallSource: ExtensionInstallSource = ExtensionInstallSource.AMO

    @Volatile
    private var provisioningBundledUBlock = false

    @Volatile
    private var bundledProvisionAttemptedThisSession = false

    init {
        loadPersistedMetadata()
    }

    fun initializeDelegatesAndRefresh() {
        if (!delegatesAttached) {
            delegatesAttached = true
            try {
                attachControllerDelegates()
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to attach WebExtensionController delegates", t)
            }
        }
        refreshInstalledExtensions()
    }

    private fun attachControllerDelegates() {
        controller.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<WebExtension.PermissionPromptResponse>? {
                // Only auto-approve the exact reviewed permissions for our bundled signed uBlock Origin XPI.
                if (BundledUBlockOriginSpec.isReviewedInstallPrompt(
                        extensionId = extension.id,
                        isProvisioningBundledUBlock = provisioningBundledUBlock,
                        permissions = permissions.toList(),
                        origins = origins.toList(),
                        dataCollectionPermissions = dataCollectionPermissions.toList(),
                    )
                ) {
                    val approvedPerms = permissions.toList().distinct()
                    val approvedOrigins = origins.toList().distinct()
                    approvedPermsMap[extension.id] = approvedPerms to approvedOrigins
                    sourceMap[extension.id] = ExtensionInstallSource.BUNDLED
                    persistMetadata()
                    return GeckoResult.fromValue(
                        WebExtension.PermissionPromptResponse(
                            true,
                            false,
                            false,
                        ),
                    )
                }

                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                val requestId = UUID.randomUUID().toString()
                pendingInstallPromptResults[requestId] = result
                val allPerms = (permissions.toList() + dataCollectionPermissions.toList()).distinct()
                _pendingPrompt.value = PendingExtensionPermissionPrompt(
                    requestId = requestId,
                    extensionId = extension.id,
                    extensionName = extension.metaData.name ?: extension.id,
                    version = extension.metaData.version ?: "?",
                    source = sourceMap[extension.id] ?: pendingInstallSource,
                    isUpdate = false,
                    isOptionalPermissionRequest = false,
                    requestedPermissions = allPerms.map { ExtensionPermissionExplainer.explainPermission(it) },
                    requestedOrigins = origins.map { ExtensionPermissionExplainer.explainOrigin(it) },
                )
                return result
            }

            override fun onUpdatePrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<AllowOrDeny>? {
                val result = GeckoResult<AllowOrDeny>()
                val requestId = UUID.randomUUID().toString()
                pendingAllowOrDenyResults[requestId] = result
                val allNew = (permissions.toList() + dataCollectionPermissions.toList()).distinct()
                _pendingPrompt.value = PendingExtensionPermissionPrompt(
                    requestId = requestId,
                    extensionId = extension.id,
                    extensionName = extension.metaData.name ?: extension.id,
                    version = extension.metaData.version ?: "?",
                    source = sourceMap[extension.id] ?: ExtensionInstallSource.AMO,
                    isUpdate = true,
                    isOptionalPermissionRequest = false,
                    requestedPermissions = allNew.map { ExtensionPermissionExplainer.explainPermission(it) },
                    requestedOrigins = origins.map { ExtensionPermissionExplainer.explainOrigin(it) },
                )
                return result
            }

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<AllowOrDeny>? {
                val result = GeckoResult<AllowOrDeny>()
                val requestId = UUID.randomUUID().toString()
                pendingAllowOrDenyResults[requestId] = result
                val allNew = (permissions.toList() + dataCollectionPermissions.toList()).distinct()
                _pendingPrompt.value = PendingExtensionPermissionPrompt(
                    requestId = requestId,
                    extensionId = extension.id,
                    extensionName = extension.metaData.name ?: extension.id,
                    version = extension.metaData.version ?: "?",
                    source = sourceMap[extension.id] ?: ExtensionInstallSource.UNKNOWN,
                    isUpdate = false,
                    isOptionalPermissionRequest = true,
                    requestedPermissions = allNew.map { ExtensionPermissionExplainer.explainPermission(it) },
                    requestedOrigins = origins.map { ExtensionPermissionExplainer.explainOrigin(it) },
                )
                return result
            }
        }

        controller.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
            override fun onInstalled(extension: WebExtension) {
                Log.d(TAG, "onInstalled: ${extension.id}")
                registerExtension(extension)
                refreshInstalledExtensions()
            }

            override fun onUninstalled(extension: WebExtension) {
                Log.d(TAG, "onUninstalled: ${extension.id}")
                if (ExtensionActionPolicy.shouldClosePopup(_activePopup.value?.extensionId, extension.id, removedOrDisabled = true)) {
                    closePopup()
                }
                cleanupExtensionState(extension.id)
                persistMetadata()
                refreshInstalledExtensions()
            }

            override fun onEnabled(extension: WebExtension) {
                Log.d(TAG, "onEnabled: ${extension.id}")
                registerExtension(extension)
                refreshInstalledExtensions()
            }

            override fun onDisabled(extension: WebExtension) {
                Log.d(TAG, "onDisabled: ${extension.id}")
                if (ExtensionActionPolicy.shouldClosePopup(_activePopup.value?.extensionId, extension.id, removedOrDisabled = true)) {
                    closePopup()
                }
                registerExtension(extension)
                refreshInstalledExtensions()
            }

            override fun onReady(extension: WebExtension) {
                Log.d(TAG, "onReady: ${extension.id}")
                registerExtension(extension)
                refreshInstalledExtensions()
            }

            override fun onInstalling(extension: WebExtension) {
                _statusMessage.value = "Installing ${extension.metaData.name ?: extension.id}..."
            }

            override fun onInstallationFailed(extension: WebExtension?, e: WebExtension.InstallException) {
                val reason = mapInstallException(e)
                Log.e(TAG, "onInstallationFailed (${extension?.id}): $reason", e)
                if (extension != null) {
                    lastErrors[extension.id] = reason
                }
                _statusMessage.value = "Install failed: $reason"
                _isBusy.value = false
                refreshInstalledExtensions()
            }
        })
    }

    private fun cleanupExtensionState(extensionId: String) {
        liveExtensions.remove(extensionId)
        registeredExtensionRefs.remove(extensionId)
        actionDelegateAttachedIds.remove(extensionId)
        liveActionOwnerRefs.remove(extensionId)
        liveActions.remove(extensionId)
        livePageActionFlags.remove(extensionId)
        popupCapabilityMap.remove(extensionId)
        extensionIcons.remove(extensionId)
        actionIcons.remove(extensionId)
        sourceMap.remove(extensionId)
        approvedPermsMap.remove(extensionId)
        lastErrors.remove(extensionId)
    }

    fun resolvePermissionPrompt(approved: Boolean) {
        val prompt = _pendingPrompt.value ?: return
        _pendingPrompt.value = null
        val installResult = pendingInstallPromptResults.remove(prompt.requestId)
        val allowOrDenyResult = pendingAllowOrDenyResults.remove(prompt.requestId)
        if (installResult == null && allowOrDenyResult == null) return
        if (approved) {
            val prev = approvedPermsMap[prompt.extensionId] ?: (emptyList<String>() to emptyList())
            val mergedPerms = (prev.first + prompt.requestedPermissions.map { it.rawName }).distinct()
            val mergedOrigins = (prev.second + prompt.requestedOrigins.map { it.rawName }).distinct()
            approvedPermsMap[prompt.extensionId] = mergedPerms to mergedOrigins
            persistMetadata()
        }
        installResult?.complete(
            WebExtension.PermissionPromptResponse(
                approved,
                false,
                false,
            ),
        )
        allowOrDenyResult?.complete(if (approved) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
    }

    fun refreshInstalledExtensions() {
        try {
            controller.list().accept(
                { extensions ->
                    val list = extensions.orEmpty()
                        .filterNot { GeckoRuntimeProvider.isBuiltInBridgeId(it.id) }
                    val presentIds = list.mapTo(HashSet()) { it.id }
                    // Prune stale IDs without wiping active entries mid-click
                    liveExtensions.keys.filter { it !in presentIds }.forEach { staleId ->
                        if (ExtensionActionPolicy.shouldClosePopup(_activePopup.value?.extensionId, staleId, removedOrDisabled = true)) {
                            closePopup()
                        }
                        liveExtensions.remove(staleId)
                        registeredExtensionRefs.remove(staleId)
                        actionDelegateAttachedIds.remove(staleId)
                        liveActionOwnerRefs.remove(staleId)
                        liveActions.remove(staleId)
                        livePageActionFlags.remove(staleId)
                        extensionIcons.remove(staleId)
                        actionIcons.remove(staleId)
                    }
                    list.forEach { ext ->
                        if (!ext.metaData.enabled &&
                            ExtensionActionPolicy.shouldClosePopup(_activePopup.value?.extensionId, ext.id, removedOrDisabled = true)
                        ) {
                            closePopup()
                        }
                        if (ext.id == BundledUBlockOriginSpec.EXTENSION_ID) {
                            var changed = false
                            if (!sourceMap.containsKey(ext.id)) {
                                sourceMap[ext.id] = ExtensionInstallSource.BUNDLED
                                changed = true
                            }
                            if (popupCapabilityMap[ext.id] != BundledUBlockOriginSpec.HAS_POPUP) {
                                popupCapabilityMap[ext.id] = BundledUBlockOriginSpec.HAS_POPUP
                                changed = true
                            }
                            if (changed) {
                                persistMetadata()
                            }
                        }
                        registerExtension(ext)
                    }
                    publishSnapshot()
                    maybeProvisionBundledUBlock(presentIds)
                },
                { err ->
                    Log.w(TAG, "Failed listing installed GeckoView extensions", err)
                },
            )
        } catch (t: Throwable) {
            Log.w(TAG, "WebExtensionController.list() unavailable", t)
        }
    }

    private fun maybeProvisionBundledUBlock(presentIds: Set<String>) {
        if (BundledUBlockOriginSpec.EXTENSION_ID in presentIds) {
            // Already installed: respect existing version, settings, and user enabled/disabled state.
            if (!prefs.getBoolean(KEY_BUNDLED_UBLOCK_PROVISIONED, false)) {
                prefs.edit().putBoolean(KEY_BUNDLED_UBLOCK_PROVISIONED, true).apply()
            }
            return
        }
        val alreadyProvisioned = prefs.getBoolean(KEY_BUNDLED_UBLOCK_PROVISIONED, false)
        val removedByUser = prefs.getBoolean(KEY_BUNDLED_UBLOCK_USER_REMOVED, false)
        if (!BundledUBlockOriginSpec.shouldProvisionOnStartup(presentIds, alreadyProvisioned, removedByUser)) {
            return
        }
        if (bundledProvisionAttemptedThisSession || provisioningBundledUBlock) return
        bundledProvisionAttemptedThisSession = true
        provisioningBundledUBlock = true
        pendingInstallSource = ExtensionInstallSource.BUNDLED

        scope.launch(Dispatchers.IO) {
            val verification = BundledUBlockOriginSpec.verifyBundledAsset(context)
            scope.launch(Dispatchers.Main.immediate) {
                when (verification) {
                    is BundledUBlockOriginSpec.AssetVerificationResult.Failed -> {
                        provisioningBundledUBlock = false
                        Log.e(TAG, verification.reason)
                        _statusMessage.value = verification.reason
                    }
                    is BundledUBlockOriginSpec.AssetVerificationResult.Verified -> {
                        installBundledUBlockFromAssets()
                    }
                }
            }
        }
    }

    private fun installBundledUBlockFromAssets() {
        try {
            // Always use normal signed WebExtensionController.install(...), NEVER installBuiltIn().
            controller.install(BundledUBlockOriginSpec.ASSET_RESOURCE_URI).accept(
                { ext ->
                    if (ext == null) {
                        provisioningBundledUBlock = false
                        _statusMessage.value = "Failed to install bundled uBlock Origin: GeckoView returned null."
                        return@accept
                    }
                    sourceMap[ext.id] = ExtensionInstallSource.BUNDLED
                    popupCapabilityMap[ext.id] = BundledUBlockOriginSpec.HAS_POPUP
                    lastErrors.remove(ext.id)
                    persistMetadata()
                    registerExtension(ext)

                    val finalizeSuccess = {
                        provisioningBundledUBlock = false
                        prefs.edit()
                            .putBoolean(KEY_BUNDLED_UBLOCK_PROVISIONED, true)
                            .putBoolean(KEY_BUNDLED_UBLOCK_USER_REMOVED, false)
                            .apply()
                        Log.i(TAG, "Bundled uBlock Origin installed & enabled: ${ext.metaData.version}")
                        refreshInstalledExtensions()
                    }

                    if (ext.metaData.enabled) {
                        finalizeSuccess()
                    } else {
                        controller.enable(ext, WebExtensionController.EnableSource.USER).accept(
                            { finalizeSuccess() },
                            { err ->
                                provisioningBundledUBlock = false
                                val reason = mapThrowable(err)
                                Log.e(TAG, "Bundled uBlock Origin enable failed: $reason", err)
                                _statusMessage.value = "Bundled uBlock Origin could not be enabled: $reason"
                            },
                        )
                    }
                },
                { err ->
                    provisioningBundledUBlock = false
                    val reason = mapThrowable(err)
                    Log.e(TAG, "Bundled uBlock Origin install failed: $reason", err)
                    _statusMessage.value = "Bundled uBlock Origin install failed: $reason"
                },
            )
        } catch (t: Throwable) {
            provisioningBundledUBlock = false
            Log.e(TAG, "Bundled uBlock Origin install threw error", t)
            _statusMessage.value = "Bundled uBlock Origin install failed: ${t.message ?: "GeckoView error"}"
        }
    }

    private fun publishSnapshot() {
        val mapped = liveExtensions.values
            .map { mapToInstalledItem(it) }
            .sortedBy { it.name.lowercase() }
        _installedExtensions.value = mapped
        _toolbarActions.value = mapped
            .filter { it.enabled }
            .mapNotNull { it.toolbarAction }
    }

    private fun decodeExtensionIconIfNeeded(ext: WebExtension) {
        val icon = ext.metaData.icon ?: return
        if (extensionIcons.containsKey(ext.id)) return
        runCatching {
            icon.getBitmap(ICON_SIZE_PX).accept(
                { bitmap ->
                    if (bitmap != null) {
                        extensionIcons[ext.id] = bitmap
                        publishSnapshot()
                    }
                },
                { err ->
                    Log.d(TAG, "Could not decode extension icon for ${ext.id}: ${err?.message}")
                },
            )
        }
    }

    private fun decodeActionIcon(extId: String, action: WebExtension.Action) {
        val icon = action.icon ?: return
        runCatching {
            icon.getBitmap(ICON_SIZE_PX).accept(
                { bitmap ->
                    if (bitmap != null) {
                        actionIcons[extId] = bitmap
                        publishSnapshot()
                    }
                },
                { err ->
                    Log.d(TAG, "Could not decode action icon for $extId: ${err?.message}")
                },
            )
        }
    }

    private fun registerExtension(extension: WebExtension) {
        if (GeckoRuntimeProvider.isBuiltInBridgeId(extension.id)) return
        liveExtensions[extension.id] = extension
        if (!sourceMap.containsKey(extension.id)) {
            sourceMap[extension.id] = if (extension.isBuiltIn) {
                ExtensionInstallSource.BUILT_IN
            } else {
                pendingInstallSource
            }
            persistMetadata()
        }
        decodeExtensionIconIfNeeded(extension)

        if (registeredExtensionRefs[extension.id] === extension && extension.id in actionDelegateAttachedIds) {
            return
        }
        registeredExtensionRefs[extension.id] = extension

        val actionDelegate = object : WebExtension.ActionDelegate {
            override fun onBrowserAction(
                ext: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action,
            ) {
                Log.d(TAG, "onBrowserAction extId=${ext.id} hasTitle=${!action.title.isNullOrBlank()} hasBadge=${!action.badgeText.isNullOrBlank()} enabled=${action.enabled}")
                val prev = if (liveActionOwnerRefs[ext.id] === ext) liveActions[ext.id] else null
                val merged = if (prev != null) action.withDefault(prev) else action
                liveActionOwnerRefs[ext.id] = ext
                liveActions[ext.id] = merged
                livePageActionFlags[ext.id] = false
                decodeActionIcon(ext.id, merged)
                publishSnapshot()
            }

            override fun onPageAction(
                ext: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action,
            ) {
                Log.d(TAG, "onPageAction extId=${ext.id} hasTitle=${!action.title.isNullOrBlank()} hasBadge=${!action.badgeText.isNullOrBlank()} enabled=${action.enabled}")
                val prev = if (liveActionOwnerRefs[ext.id] === ext) liveActions[ext.id] else null
                val merged = if (prev != null) action.withDefault(prev) else action
                liveActionOwnerRefs[ext.id] = ext
                liveActions[ext.id] = merged
                livePageActionFlags[ext.id] = true
                decodeActionIcon(ext.id, merged)
                publishSnapshot()
            }

            override fun onTogglePopup(
                ext: WebExtension,
                action: WebExtension.Action,
            ): GeckoResult<GeckoSession>? {
                Log.d(TAG, "onTogglePopup extId=${ext.id} enabled=${ext.metaData.enabled}")
                recordPopupCapability(ext.id, true)
                if (!ext.metaData.enabled) {
                    if (ExtensionActionPolicy.shouldClosePopup(_activePopup.value?.extensionId, ext.id, removedOrDisabled = true)) {
                        closePopup()
                    }
                    _statusMessage.value = "Enable ${ext.metaData.name ?: ext.id} first to open its popup."
                    return null
                }
                if (_activePopup.value?.extensionId == ext.id) {
                    Log.d(TAG, "popup_toggle_close extId=${ext.id}")
                    closePopup()
                    return null
                }
                return openExtensionPopupSession(ext, action)
            }

            override fun onOpenPopup(
                ext: WebExtension,
                action: WebExtension.Action,
            ): GeckoResult<GeckoSession>? {
                Log.d(TAG, "onOpenPopup extId=${ext.id} enabled=${ext.metaData.enabled}")
                recordPopupCapability(ext.id, true)
                if (!ext.metaData.enabled) {
                    if (ExtensionActionPolicy.shouldClosePopup(_activePopup.value?.extensionId, ext.id, removedOrDisabled = true)) {
                        closePopup()
                    }
                    _statusMessage.value = "Enable ${ext.metaData.name ?: ext.id} first to open its popup."
                    return null
                }
                return openExtensionPopupSession(ext, action)
            }
        }
        extension.setActionDelegate(actionDelegate)
        actionDelegateAttachedIds.add(extension.id)
        Log.d(TAG, "action_delegate_attached extId=${extension.id}")

        extension.tabDelegate = object : WebExtension.TabDelegate {
            override fun onNewTab(
                source: WebExtension,
                createDetails: WebExtension.CreateTabDetails,
            ): GeckoResult<GeckoSession>? {
                val url = createDetails.url
                Log.d(TAG, "TabDelegate.onNewTab extId=${source.id} hasUrl=${!url.isNullOrBlank()}")
                if (!url.isNullOrBlank()) {
                    _pendingOpenUrl.value = url
                }
                return null
            }

            override fun onOpenOptionsPage(source: WebExtension) {
                Log.d(TAG, "TabDelegate.onOpenOptionsPage extId=${source.id}")
                navigateToOptionsPage(
                    url = source.metaData.optionsPageUrl,
                    openInTab = source.metaData.openOptionsPageInTab,
                )
            }
        }
    }

    private fun recordPopupCapability(extensionId: String, hasPopup: Boolean) {
        if (popupCapabilityMap.put(extensionId, hasPopup) != hasPopup) {
            persistMetadata()
            publishSnapshot()
        }
    }

    private fun syncActivePopupFlow() {
        _activePopup.value = popupCoordinator.activePopup?.let { state ->
            ExtensionPopupState(
                extensionId = state.extensionId,
                title = state.title,
                session = state.session,
                isLoading = state.isLoading,
                progress = state.progress,
                currentUrl = state.currentUrl,
                loadError = state.loadError,
                isCrashed = state.isCrashed,
            )
        }
    }

    private fun safeLoggableUriTag(uri: String?): String {
        if (uri.isNullOrBlank()) return "empty"
        return runCatching {
            val parsed = Uri.parse(uri)
            val scheme = parsed.scheme.orEmpty()
            if (scheme == "moz-extension") {
                "moz-extension:${parsed.path.orEmpty()}"
            } else {
                "$scheme://<redacted>"
            }
        }.getOrDefault("invalid")
    }

    private fun openExtensionPopupSession(
        ext: WebExtension,
        action: WebExtension.Action,
    ): GeckoResult<GeckoSession> {
        val extId = ext.id
        if (popupCoordinator.dismiss()) {
            syncActivePopupFlow()
            Log.d(TAG, "popup_previous_closed extId=$extId")
        }

        val popupSession = GeckoSession(
            GeckoSessionSettings.Builder()
                .allowJavascript(true)
                .usePrivateMode(false)
                .build(),
        )
        Log.d(TAG, "popup_session_created extId=$extId")

        popupSession.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: return
                if (popupCoordinator.updateIfCurrent(session) { it.copy(title = cleanTitle) } != null) {
                    syncActivePopupFlow()
                }
            }

            override fun onCloseRequest(session: GeckoSession) {
                Log.d(TAG, "popup_close_requested extId=$extId")
                if (popupCoordinator.dismiss(onlyIfSession = session)) {
                    syncActivePopupFlow()
                }
            }

            override fun onCrash(session: GeckoSession) {
                Log.e(TAG, "popup_session_crashed extId=$extId")
                if (popupCoordinator.updateIfCurrent(session) {
                        it.copy(
                            isLoading = false,
                            isCrashed = true,
                            loadError = "The extension popup stopped unexpectedly. Close and try again.",
                        )
                    } != null
                ) {
                    syncActivePopupFlow()
                }
                _statusMessage.value = "Extension popup crashed for ${ext.metaData.name ?: extId}."
            }

            override fun onKill(session: GeckoSession) {
                Log.e(TAG, "popup_session_killed extId=$extId")
                if (popupCoordinator.updateIfCurrent(session) {
                        it.copy(
                            isLoading = false,
                            isCrashed = true,
                            loadError = "The extension popup process ended. Close and reopen it.",
                        )
                    } != null
                ) {
                    syncActivePopupFlow()
                }
            }
        }

        popupSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean,
            ) {
                val safeTag = safeLoggableUriTag(url)
                Log.d(TAG, "popup_location_change extId=$extId target=$safeTag")
                if (popupCoordinator.updateIfCurrent(session) { it.copy(currentUrl = url.orEmpty()) } != null) {
                    syncActivePopupFlow()
                }
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError,
            ): GeckoResult<String>? {
                val message = "Failed loading extension popup (code ${error.code})."
                Log.e(TAG, "popup_load_error extId=$extId target=${safeLoggableUriTag(uri)} code=${error.code}")
                if (popupCoordinator.updateIfCurrent(session) {
                        it.copy(
                            isLoading = false,
                            loadError = message,
                        )
                    } != null
                ) {
                    syncActivePopupFlow()
                }
                _statusMessage.value = message
                return null
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String,
            ): GeckoResult<GeckoSession>? {
                Log.d(TAG, "popup_new_session extId=$extId target=${safeLoggableUriTag(uri)}")
                if (uri.isNotBlank()) {
                    _pendingOpenUrl.value = uri
                }
                if (popupCoordinator.dismiss(onlyIfSession = session)) {
                    syncActivePopupFlow()
                }
                return null
            }
        }

        popupSession.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                Log.d(TAG, "popup_page_start extId=$extId target=${safeLoggableUriTag(url)}")
                if (popupCoordinator.updateIfCurrent(session) {
                        it.copy(
                            isLoading = true,
                            progress = 10,
                            loadError = null,
                            isCrashed = false,
                            currentUrl = url,
                        )
                    } != null
                ) {
                    syncActivePopupFlow()
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                if (popupCoordinator.updateIfCurrent(session) {
                        it.copy(progress = progress.coerceIn(0, 100))
                    } != null
                ) {
                    syncActivePopupFlow()
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                Log.d(TAG, "popup_page_stop extId=$extId success=$success")
                if (popupCoordinator.updateIfCurrent(session) { current ->
                        current.copy(
                            isLoading = false,
                            progress = if (success) 100 else current.progress,
                            loadError = if (!success && current.loadError == null) {
                                "Could not finish loading the extension popup."
                            } else {
                                current.loadError
                            },
                        )
                    } != null
                ) {
                    syncActivePopupFlow()
                }
            }
        }

        try {
            val runtime = GeckoRuntimeProvider.getOrCreate(context)
            popupSession.open(runtime)
            popupSession.setActive(true)
            popupSession.setFocused(true)
            Log.d(TAG, "popup_session_opened extId=$extId")
        } catch (t: Throwable) {
            Log.e(TAG, "popup_session_open_failed extId=$extId", t)
            runCatching { popupSession.close() }
            _statusMessage.value = "Could not start extension popup: ${t.message ?: "GeckoView error"}"
            return GeckoResult.fromException(t)
        }

        val popupTitle = action.title?.takeIf { it.isNotBlank() } ?: ext.metaData.name ?: extId
        popupCoordinator.open(extId, popupTitle, popupSession)
        syncActivePopupFlow()
        Log.d(TAG, "popup_state_published extId=$extId title=$popupTitle")
        return GeckoResult.fromValue(popupSession)
    }

    private fun mapToInstalledItem(ext: WebExtension): InstalledExtensionItem {
        val meta = ext.metaData
        val perms = meta.requiredPermissions?.toList().orEmpty()
        val origins = meta.requiredOrigins?.toList().orEmpty()
        val optionalPerms = meta.optionalPermissions?.toList().orEmpty()
        val (compat, compatNote) = ExtensionPermissionExplainer.assessCompatibility(perms)
        val approved = approvedPermsMap[ext.id] ?: (perms to origins)
        val action = liveActions[ext.id]
        val status = when {
            lastErrors.containsKey(ext.id) -> ExtensionCompatibilityStatus.INSTALL_FAILED
            !meta.enabled -> ExtensionCompatibilityStatus.DISABLED
            else -> compat
        }
        val extIcon = extensionIcons[ext.id]
        val actIcon = actionIcons[ext.id] ?: extIcon
        return InstalledExtensionItem(
            id = ext.id,
            name = meta.name?.takeIf { it.isNotBlank() } ?: ext.id,
            description = meta.description.orEmpty(),
            version = meta.version?.takeIf { it.isNotBlank() } ?: "1.0",
            developer = meta.creatorName?.takeIf { it.isNotBlank() } ?: "Unknown Developer",
            source = sourceMap[ext.id] ?: if (ext.isBuiltIn) {
                ExtensionInstallSource.BUILT_IN
            } else {
                ExtensionInstallSource.UNKNOWN
            },
            enabled = meta.enabled,
            iconBitmap = extIcon,
            optionsPageUrl = meta.optionsPageUrl?.takeIf { it.isNotBlank() },
            optionsPageOpenInTab = meta.openOptionsPageInTab,
            permissions = perms,
            origins = origins,
            optionalPermissions = optionalPerms,
            approvedPermissions = approved.first,
            approvedOrigins = approved.second,
            compatibility = status,
            compatibilityNote = compatNote,
            lastError = lastErrors[ext.id],
            homepageUrl = meta.homepageUrl,
            toolbarAction = if (action != null) {
                ExtensionToolbarAction(
                    extensionId = ext.id,
                    title = action.title?.takeIf { it.isNotBlank() } ?: meta.name ?: ext.id,
                    badgeText = action.badgeText.orEmpty(),
                    badgeBackgroundColor = action.badgeBackgroundColor,
                    badgeTextColor = action.badgeTextColor,
                    isPageAction = livePageActionFlags[ext.id] == true,
                    isEnabled = action.enabled != false,
                    iconBitmap = actIcon,
                )
            } else {
                null
            },
            hasKnownPopup = popupCapabilityMap[ext.id],
        )
    }

    fun installFromAmo(addon: AmoAddonItem) {
        val xpiUrl = addon.xpiDownloadUrl
        if (xpiUrl.isNullOrBlank()) {
            _statusMessage.value = "No downloadable XPI URL provided by AMO for ${addon.name}."
            return
        }
        pendingInstallSource = ExtensionInstallSource.AMO
        _isBusy.value = true
        _statusMessage.value = "Downloading & verifying ${addon.name}..."
        try {
            controller.install(xpiUrl).accept(
                { ext ->
                    _isBusy.value = false
                    if (ext != null) {
                        sourceMap[ext.id] = ExtensionInstallSource.AMO
                        lastErrors.remove(ext.id)
                        persistMetadata()
                        _statusMessage.value = "Installed ${ext.metaData.name ?: addon.name}"
                        refreshInstalledExtensions()
                    }
                },
                { err ->
                    _isBusy.value = false
                    val reason = mapThrowable(err)
                    _statusMessage.value = "Install failed: $reason"
                },
            )
        } catch (t: Throwable) {
            _isBusy.value = false
            _statusMessage.value = "Install failed: ${t.message ?: "GeckoView error"}"
        }
    }

    fun validateImportedXpi(uri: Uri): XpiValidationResult {
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return XpiValidationResult.Invalid("Unable to open selected file.")
            stream.use { XpiValidator.validateStream(it) }
        } catch (e: Exception) {
            XpiValidationResult.Invalid("Failed reading XPI: ${e.message ?: "unknown error"}")
        }
    }

    fun installFromSafXpi(uri: Uri, preview: XpiManifestPreview) {
        pendingInstallSource = ExtensionInstallSource.LOCAL_XPI
        _isBusy.value = true
        _statusMessage.value = "Installing ${preview.name}..."
        scope.launch(Dispatchers.IO) {
            val cacheDir = File(context.cacheDir, "xpi_imports").apply { mkdirs() }
            val tempFile = File(cacheDir, "${UUID.randomUUID()}.xpi")
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open SAF URI stream")
                input.use { inp ->
                    FileOutputStream(tempFile).use { out -> inp.copyTo(out) }
                }
                val fileUri = Uri.fromFile(tempFile).toString()
                scope.launch(Dispatchers.Main.immediate) {
                    try {
                        controller.install(fileUri).accept(
                            { ext ->
                                _isBusy.value = false
                                tempFile.delete()
                                if (ext != null) {
                                    sourceMap[ext.id] = ExtensionInstallSource.LOCAL_XPI
                                    preview.hasDeclaredPopup?.let { declared ->
                                        popupCapabilityMap[ext.id] = declared
                                    }
                                    lastErrors.remove(ext.id)
                                    persistMetadata()
                                    _statusMessage.value = "Installed ${ext.metaData.name ?: preview.name}"
                                    refreshInstalledExtensions()
                                }
                            },
                            { err ->
                                _isBusy.value = false
                                tempFile.delete()
                                _statusMessage.value = "Installation rejected: ${mapThrowable(err)}"
                            },
                        )
                    } catch (t: Throwable) {
                        _isBusy.value = false
                        tempFile.delete()
                        _statusMessage.value = "Installation rejected: ${t.message}"
                    }
                }
            } catch (e: Exception) {
                tempFile.delete()
                _isBusy.value = false
                _statusMessage.value = "Failed copying XPI file: ${e.message}"
            }
        }
    }

    fun setExtensionEnabled(extensionId: String, enabled: Boolean) {
        val ext = liveExtensions[extensionId] ?: return
        try {
            val call = if (enabled) {
                controller.enable(ext, WebExtensionController.EnableSource.USER)
            } else {
                controller.disable(ext, WebExtensionController.EnableSource.USER)
            }
            call.accept(
                {
                    _statusMessage.value = if (enabled) "Extension enabled" else "Extension disabled"
                    refreshInstalledExtensions()
                },
                { err ->
                    _statusMessage.value = "Failed updating extension state: ${mapThrowable(err)}"
                },
            )
        } catch (t: Throwable) {
            _statusMessage.value = "Failed updating extension state: ${t.message}"
        }
    }

    fun uninstallExtension(extensionId: String) {
        val ext = liveExtensions[extensionId] ?: return
        try {
            controller.uninstall(ext).accept(
                {
                    if (_activePopup.value?.extensionId == extensionId) {
                        closePopup()
                    }
                    cleanupExtensionState(extensionId)
                    if (extensionId == BundledUBlockOriginSpec.EXTENSION_ID) {
                        prefs.edit()
                            .putBoolean(KEY_BUNDLED_UBLOCK_USER_REMOVED, true)
                            .apply()
                    }
                    persistMetadata()
                    _statusMessage.value = "Uninstalled extension"
                    refreshInstalledExtensions()
                },
                { err ->
                    _statusMessage.value = "Uninstall failed: ${mapThrowable(err)}"
                },
            )
        } catch (t: Throwable) {
            _statusMessage.value = "Uninstall failed: ${t.message}"
        }
    }

    fun updateExtension(extensionId: String) {
        val ext = liveExtensions[extensionId] ?: return
        _isBusy.value = true
        _statusMessage.value = "Checking update for ${ext.metaData.name ?: extensionId}..."
        try {
            controller.update(ext).accept(
                { updated ->
                    _isBusy.value = false
                    if (updated != null) {
                        _statusMessage.value = "Updated ${updated.metaData.name ?: extensionId} to ${updated.metaData.version}"
                    } else {
                        _statusMessage.value = "${ext.metaData.name ?: extensionId} is already up to date"
                    }
                    refreshInstalledExtensions()
                },
                { err ->
                    _isBusy.value = false
                    _statusMessage.value = "Update failed: ${mapThrowable(err)}"
                },
            )
        } catch (t: Throwable) {
            _isBusy.value = false
            _statusMessage.value = "Update failed: ${t.message}"
        }
    }

    fun checkAllUpdates() {
        val all = liveExtensions.values.toList()
        if (all.isEmpty()) {
            _statusMessage.value = "No installed extensions to check"
            return
        }
        _isBusy.value = true
        var remaining = all.size
        var updatedCount = 0
        val failures = mutableListOf<String>()
        all.forEach { ext ->
            try {
                controller.update(ext).accept(
                    { updated ->
                        if (updated != null) updatedCount++
                        remaining--
                        if (remaining == 0) finishUpdateAll(all.size, updatedCount, failures)
                    },
                    { err ->
                        failures.add("${ext.metaData.name ?: ext.id}: ${mapThrowable(err)}")
                        remaining--
                        if (remaining == 0) finishUpdateAll(all.size, updatedCount, failures)
                    },
                )
            } catch (t: Throwable) {
                failures.add("${ext.metaData.name ?: ext.id}: ${t.message}")
                remaining--
                if (remaining == 0) finishUpdateAll(all.size, updatedCount, failures)
            }
        }
    }

    private fun finishUpdateAll(total: Int, updated: Int, failures: List<String>) {
        _isBusy.value = false
        _lastUpdateSummary.value = ExtensionUpdateSummary(
            checkedCount = total,
            updatedCount = updated,
            failedCount = failures.size,
            failures = failures,
            checkedAtMs = System.currentTimeMillis(),
        )
        _statusMessage.value = "Checked $total extension(s): $updated updated, ${failures.size} failed"
        refreshInstalledExtensions()
    }

    fun triggerToolbarAction(extensionId: String) {
        val item = _installedExtensions.value.firstOrNull { it.id == extensionId }
        val ext = liveExtensions[extensionId]
        val action = liveActions[extensionId]
        val isEnabled = ext?.metaData?.enabled ?: item?.enabled ?: false

        Log.d(
            TAG,
            "open_pressed extId=$extensionId enabled=$isEnabled hasLiveAction=${action != null} " +
                "hasKnownPopup=${item?.hasKnownPopup} hasOptionsPage=${item?.hasOptionsPage}",
        )

        when (val decision = ExtensionActionPolicy.resolveOpen(item, hasLiveAction = action != null, isEngineExtensionEnabled = isEnabled)) {
            is ExtensionOpenDecision.Blocked -> {
                Log.w(TAG, "open_blocked extId=$extensionId reason=${decision.message}")
                _statusMessage.value = decision.message
                refreshInstalledExtensions()
                return
            }

            is ExtensionOpenDecision.OpenSettings -> {
                Log.d(TAG, "open_routed_to_settings extId=$extensionId")
                openOptionsPage(extensionId)
                return
            }

            is ExtensionOpenDecision.ClickAction -> {
                val targetAction = action ?: return
                Log.d(TAG, "action_click_invoked extId=$extensionId")
                runCatching {
                    targetAction.click()
                }.onFailure { err ->
                    Log.e(TAG, "action_click_failed extId=$extensionId", err)
                    _statusMessage.value = "Could not open extension action: ${err.message ?: "unknown error"}"
                }
            }
        }
    }

    fun closePopup() {
        val extId = popupCoordinator.activePopup?.extensionId
        if (popupCoordinator.dismiss()) {
            Log.d(TAG, "popup_dismissed extId=$extId")
        }
        syncActivePopupFlow()
    }

    fun consumePendingOpenUrl(): String? {
        val url = _pendingOpenUrl.value
        _pendingOpenUrl.value = null
        return url
    }

    fun openOptionsPage(extensionId: String) {
        val item = _installedExtensions.value.firstOrNull { it.id == extensionId }
        when (val decision = ExtensionActionPolicy.resolveSettings(item)) {
            is ExtensionSettingsDecision.OpenOptionsUrl -> {
                Log.d(TAG, "openOptionsPage: opening ${decision.url} for $extensionId (openInTab=${decision.openInTab})")
                navigateToOptionsPage(decision.url, decision.openInTab)
            }

            is ExtensionSettingsDecision.Unavailable -> {
                Log.d(TAG, "openOptionsPage: extension $extensionId has no options page")
                _statusMessage.value = decision.message
            }
        }
    }

    private fun navigateToOptionsPage(url: String?, openInTab: Boolean) {
        val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanUrl == null) {
            _statusMessage.value = "This extension does not provide a settings/options page."
            return
        }
        Log.d(TAG, "navigateToOptionsPage: $cleanUrl (openInTab=$openInTab)")
        _pendingOpenUrl.value = cleanUrl
    }

    fun searchAmo(query: String, category: AmoCategory, androidOnly: Boolean = true) {
        scope.launch {
            _amoLoading.value = true
            _amoError.value = null
            when (val res = amoClient.searchExtensions(query, category, androidOnly)) {
                is AmoApiClient.AmoResult.Success -> {
                    _amoResults.value = res.data
                }
                is AmoApiClient.AmoResult.Error -> {
                    _amoError.value = res.message
                }
            }
            _amoLoading.value = false
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun mapThrowable(err: Throwable?): String = when (err) {
        is WebExtension.InstallException -> mapInstallException(err)
        else -> err?.message ?: "Unknown GeckoView error"
    }

    private fun mapInstallException(e: WebExtension.InstallException): String = when (e.code) {
        WebExtension.InstallException.ErrorCodes.ERROR_CORRUPT_FILE ->
            "Corrupted XPI archive"
        WebExtension.InstallException.ErrorCodes.ERROR_NETWORK_FAILURE ->
            "Network failure while downloading extension"
        WebExtension.InstallException.ErrorCodes.ERROR_INCORRECT_HASH ->
            "Checksum mismatch during verification"
        WebExtension.InstallException.ErrorCodes.ERROR_SIGNEDSTATE_REQUIRED ->
            "Extension is not signed by Mozilla. Standard GeckoView builds require Mozilla-signed extensions."
        WebExtension.InstallException.ErrorCodes.ERROR_USER_CANCELED ->
            "Installation cancelled by user"
        WebExtension.InstallException.ErrorCodes.ERROR_ADMIN_INSTALL_ONLY ->
            "Blocked by enterprise policy"
        WebExtension.InstallException.ErrorCodes.ERROR_SOFT_BLOCKED,
        WebExtension.InstallException.ErrorCodes.ERROR_BLOCKLISTED ->
            "Extension is blocked by Mozilla for security reasons"
        else -> "GeckoView install error code ${e.code}"
    }

    private fun loadPersistedMetadata() {
        runCatching {
            val rawSources = prefs.getString(KEY_SOURCES, null) ?: return@runCatching
            val json = JSONObject(rawSources)
            val keys = json.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val srcName = json.optString(id)
                val parsed = ExtensionInstallSource.entries.firstOrNull { it.name == srcName }
                if (parsed != null) sourceMap[id] = parsed
            }
        }
        runCatching {
            val rawPerms = prefs.getString(KEY_APPROVED_PERMS, null) ?: return@runCatching
            val json = JSONObject(rawPerms)
            val keys = json.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val entry = json.optJSONObject(id) ?: continue
                val perms = jsonArrayToList(entry.optJSONArray("permissions"))
                val origins = jsonArrayToList(entry.optJSONArray("origins"))
                approvedPermsMap[id] = perms to origins
            }
        }
        runCatching {
            val rawPopupCaps = prefs.getString(KEY_POPUP_CAPABILITY, null) ?: return@runCatching
            val json = JSONObject(rawPopupCaps)
            val keys = json.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                popupCapabilityMap[id] = json.optBoolean(id)
            }
        }
    }

    private fun persistMetadata() {
        val sourcesJson = JSONObject()
        sourceMap.forEach { (id, src) -> sourcesJson.put(id, src.name) }
        val permsJson = JSONObject()
        approvedPermsMap.forEach { (id, pair) ->
            val obj = JSONObject()
            obj.put("permissions", JSONArray(pair.first))
            obj.put("origins", JSONArray(pair.second))
            permsJson.put(id, obj)
        }
        val popupCapsJson = JSONObject()
        popupCapabilityMap.forEach { (id, hasPopup) -> popupCapsJson.put(id, hasPopup) }
        prefs.edit()
            .putString(KEY_SOURCES, sourcesJson.toString())
            .putString(KEY_APPROVED_PERMS, permsJson.toString())
            .putString(KEY_POPUP_CAPABILITY, popupCapsJson.toString())
            .apply()
    }

    private fun jsonArrayToList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i -> array.optString(i)?.takeIf { it.isNotBlank() } }
    }
}
