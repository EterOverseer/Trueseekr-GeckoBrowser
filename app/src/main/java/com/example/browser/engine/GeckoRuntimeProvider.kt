package com.example.browser.engine

import android.content.Context
import android.util.Log
import com.example.manga.InterceptedImageRegistry
import org.json.JSONObject
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure-Kotlin queue & desired-state tracker so bridge messages and background
 * playback keep-alive commands sent before the built-in bridge extension connects
 * are queued and replayed deterministically instead of silently dropped.
 */
internal class BridgeDispatchBuffer(
    private val maxQueuedMessages: Int = 64,
) {
    data class KeepAliveEntry(
        val appTabId: Long,
        val pageUrl: String,
        val enabled: Boolean,
    )

    private val desiredKeepAlive = ConcurrentHashMap<Long, KeepAliveEntry>()
    private val pendingMessages = ConcurrentLinkedQueue<Pair<String, JSONObject>>()

    fun recordKeepAlive(appTabId: Long, pageUrl: String, enabled: Boolean) {
        if (enabled) {
            desiredKeepAlive[appTabId] = KeepAliveEntry(appTabId, pageUrl, true)
        } else {
            desiredKeepAlive.remove(appTabId)
        }
    }

    fun desiredKeepAliveEntries(): List<KeepAliveEntry> = desiredKeepAlive.values.toList()

    fun isKeepAliveDesired(appTabId: Long): Boolean = desiredKeepAlive[appTabId]?.enabled == true

    fun enqueue(kind: String, payload: JSONObject) {
        while (pendingMessages.size >= maxQueuedMessages) {
            pendingMessages.poll()
        }
        pendingMessages.offer(kind to payload)
    }

    fun drainPending(): List<Pair<String, JSONObject>> {
        val out = ArrayList<Pair<String, JSONObject>>()
        while (true) {
            val next = pendingMessages.poll() ?: break
            out.add(next)
        }
        return out
    }

    fun pendingCount(): Int = pendingMessages.size

    fun clear() {
        desiredKeepAlive.clear()
        pendingMessages.clear()
    }
}

/**
 * Singleton owner of the Mozilla [GeckoRuntime] process for TrueSeekr GeckoBrowser.
 * Also manages the internal built-in bridge WebExtension (`trueseekr_bridge`)
 * used strictly for manga page scanning, cosmetic hide rules, and background media keep-alive.
 */
object GeckoRuntimeProvider {
    private const val TAG = "GeckoRuntimeProvider"
    const val GECKOVIEW_VERSION = "162.0.20261218144139"
    const val GECKOVIEW_CHANNEL = "Release (Stable)"
    private const val BRIDGE_EXTENSION_URI = "resource://android/assets/trueseekr_bridge/"
    private const val BRIDGE_EXTENSION_ID = "trueseekr-bridge@eteroverseer.internal"
    private const val BRIDGE_NATIVE_APP = "trueseekr_bridge"

    @Volatile
    private var runtime: GeckoRuntime? = null

    @Volatile
    private var bridgeExtension: WebExtension? = null

    @Volatile
    private var bridgePort: WebExtension.Port? = null

    private val bridgeInstalled = AtomicBoolean(false)
    private val pendingEvalCallbacks = ConcurrentHashMap<String, (String?) -> Unit>()
    private val dispatchBuffer = BridgeDispatchBuffer()

    @Volatile
    private var activeTabSessionRef: WeakReference<GeckoSession>? = null

    fun getOrCreate(context: Context): GeckoRuntime {
        runtime?.let { return it }
        return synchronized(this) {
            runtime?.let { return@synchronized it }
            val appContext = context.applicationContext
            val blockingSettings = ContentBlocking.Settings.Builder()
                .antiTracking(
                    ContentBlocking.AntiTracking.DEFAULT or
                        ContentBlocking.AntiTracking.STP,
                )
                .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
                .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                .build()

            val settings = GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(true)
                .webFontsEnabled(true)
                .automaticFontSizeAdjustment(true)
                .aboutConfigEnabled(false)
                .consoleOutput(false)
                .debugLogging(false)
                .contentBlocking(blockingSettings)
                .build()

            val created = GeckoRuntime.create(appContext, settings)
            runtime = created
            installBuiltInBridge(created)
            created
        }
    }

    fun getIfCreated(): GeckoRuntime? = runtime

    private fun installBuiltInBridge(geckoRuntime: GeckoRuntime) {
        if (!bridgeInstalled.compareAndSet(false, true)) return
        try {
            geckoRuntime.webExtensionController
                .installBuiltIn(BRIDGE_EXTENSION_URI)
                .accept(
                    { ext ->
                        if (ext != null) {
                            bridgeExtension = ext
                            attachBridgePortDelegate(ext)
                            Log.i(TAG, "Built-in TrueSeekr Gecko bridge installed: ${ext.id}")
                        }
                    },
                    { err ->
                        bridgeInstalled.set(false)
                        Log.w(TAG, "Failed to install built-in bridge extension", err)
                    },
                )
        } catch (t: Throwable) {
            bridgeInstalled.set(false)
            Log.w(TAG, "installBuiltIn unavailable in this runtime environment", t)
        }
    }

    private fun attachBridgePortDelegate(extension: WebExtension) {
        val portDelegate = object : WebExtension.PortDelegate {
            override fun onPortMessage(message: Any, port: WebExtension.Port) {
                val json = when (message) {
                    is JSONObject -> message
                    is String -> runCatching { JSONObject(message) }.getOrNull()
                    else -> null
                } ?: return

                when (json.optString("type")) {
                    "evalResult" -> {
                        val reqId = json.optString("requestId")
                        val callback = pendingEvalCallbacks.remove(reqId) ?: return
                        if (json.has("error") && !json.isNull("error")) {
                            callback(null)
                        } else {
                            callback(if (json.isNull("result")) null else json.optString("result"))
                        }
                    }

                    "imageRequest" -> {
                        val imageUrl = json.optString("url")
                        val docUrl = json.optString("documentUrl")
                        if (imageUrl.isNotBlank()) {
                            InterceptedImageRegistry.recordServiceWorkerRequest(imageUrl, docUrl)
                        }
                    }
                }
            }

            override fun onDisconnect(port: WebExtension.Port) {
                if (bridgePort === port) {
                    bridgePort = null
                }
            }
        }

        val messageDelegate = object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                bridgePort = port
                port.setDelegate(portDelegate)
                flushBridgeQueue(port)
            }
        }

        extension.setMessageDelegate(messageDelegate, BRIDGE_NATIVE_APP)
    }

    private fun flushBridgeQueue(port: WebExtension.Port) {
        // Replay active background keep-alive states first so playing pages are protected immediately.
        dispatchBuffer.desiredKeepAliveEntries().forEach { entry ->
            runCatching {
                port.postMessage(
                    JSONObject()
                        .put("type", "setKeepAlive")
                        .put("appTabId", entry.appTabId)
                        .put("pageUrl", entry.pageUrl)
                        .put("enabled", entry.enabled),
                )
            }
        }
        dispatchBuffer.drainPending().forEach { (_, payload) ->
            runCatching {
                port.postMessage(payload)
            }.onFailure {
                val reqId = payload.optString("requestId")
                if (reqId.isNotBlank()) {
                    pendingEvalCallbacks.remove(reqId)?.invoke(null)
                }
            }
        }
    }

    fun setBackgroundKeepAliveForTab(
        appTabId: Long,
        pageUrl: String,
        enabled: Boolean,
    ) {
        dispatchBuffer.recordKeepAlive(appTabId, pageUrl, enabled)
        val payload = JSONObject()
            .put("type", "setKeepAlive")
            .put("appTabId", appTabId)
            .put("pageUrl", pageUrl)
            .put("enabled", enabled)
        val port = bridgePort
        if (port == null) {
            dispatchBuffer.enqueue("keepAlive", payload)
            return
        }
        try {
            port.postMessage(payload)
        } catch (t: Throwable) {
            dispatchBuffer.enqueue("keepAlive", payload)
            Log.w(TAG, "Queued keep-alive message after bridge post failure", t)
        }
    }

    fun setCompactVideoModeForTab(
        appTabId: Long,
        pageUrl: String,
        enabled: Boolean,
    ) {
        val payload = JSONObject()
            .put("type", "setCompactVideo")
            .put("appTabId", appTabId)
            .put("pageUrl", pageUrl)
            .put("enabled", enabled)
        val port = bridgePort
        if (port == null) {
            dispatchBuffer.enqueue("compactVideo", payload)
            return
        }
        try {
            port.postMessage(payload)
        } catch (t: Throwable) {
            dispatchBuffer.enqueue("compactVideo", payload)
            Log.w(TAG, "Queued compactVideo message after bridge post failure", t)
        }
    }

    fun evaluateScriptViaBridge(
        script: String,
        callback: ((String?) -> Unit)? = null,
        appTabId: Long? = null,
        pageUrl: String? = null,
    ) {
        val requestId = UUID.randomUUID().toString()
        val payload = JSONObject()
            .put("type", "eval")
            .put("requestId", requestId)
            .put("script", script)
        if (appTabId != null) {
            payload.put("appTabId", appTabId)
        }
        if (!pageUrl.isNullOrBlank()) {
            payload.put("pageUrl", pageUrl)
        }
        if (callback != null) {
            pendingEvalCallbacks[requestId] = callback
        }
        val port = bridgePort
        if (port == null) {
            // Queue instead of silently discarding when bridge finishes initializing.
            dispatchBuffer.enqueue("eval", payload)
            return
        }
        try {
            port.postMessage(payload)
        } catch (t: Throwable) {
            dispatchBuffer.enqueue("eval", payload)
            Log.w(TAG, "Queued eval message after bridge post failure", t)
        }
    }

    fun injectCssViaBridge(
        css: String,
        appTabId: Long? = null,
        pageUrl: String? = null,
    ) {
        val payload = JSONObject()
            .put("type", "injectCss")
            .put("css", css)
        if (appTabId != null) {
            payload.put("appTabId", appTabId)
        }
        if (!pageUrl.isNullOrBlank()) {
            payload.put("pageUrl", pageUrl)
        }
        val port = bridgePort
        if (port == null) {
            dispatchBuffer.enqueue("css", payload)
            return
        }
        try {
            port.postMessage(payload)
        } catch (_: Throwable) {
            dispatchBuffer.enqueue("css", payload)
        }
    }

    fun clearData(
        clearCookies: Boolean = true,
        clearCache: Boolean = true,
        clearSiteData: Boolean = true,
        onComplete: ((Boolean) -> Unit)? = null,
    ) {
        val rt = runtime
        if (rt == null) {
            onComplete?.invoke(true)
            return
        }
        var flags = 0L
        if (clearCookies) flags = flags or StorageController.ClearFlags.COOKIES
        if (clearCache) flags = flags or StorageController.ClearFlags.ALL_CACHES
        if (clearSiteData) {
            flags = flags or
                StorageController.ClearFlags.SITE_DATA or
                StorageController.ClearFlags.DOM_STORAGES
        }
        if (flags == 0L) {
            onComplete?.invoke(true)
            return
        }
        rt.storageController.clearData(flags).accept(
            { onComplete?.invoke(true) },
            { err ->
                Log.w(TAG, "Failed clearing GeckoView storage data", err)
                onComplete?.invoke(false)
            },
        )
    }

    fun setActiveTabSession(session: GeckoSession?) {
        val rt = runtime
        val previous = activeTabSessionRef?.get()
        if (previous === session) {
            if (session != null && rt != null) {
                runCatching { rt.webExtensionController.setTabActive(session, true) }
                    .onFailure { Log.w(TAG, "Failed marking active tab session", it) }
            }
            return
        }
        if (previous != null && rt != null) {
            runCatching { rt.webExtensionController.setTabActive(previous, false) }
                .onFailure { Log.w(TAG, "Failed clearing previous active tab session", it) }
        }
        activeTabSessionRef = session?.let { WeakReference(it) }
        if (session != null && rt != null) {
            runCatching { rt.webExtensionController.setTabActive(session, true) }
                .onFailure { Log.w(TAG, "Failed marking new active tab session active", it) }
        }
    }

    fun clearActiveTabSessionIfMatches(session: GeckoSession) {
        val current = activeTabSessionRef?.get() ?: return
        if (current === session) {
            runtime?.let { rt ->
                runCatching { rt.webExtensionController.setTabActive(session, false) }
                    .onFailure { Log.w(TAG, "Failed clearing closed active tab session", it) }
            }
            activeTabSessionRef = null
        }
    }

    fun setJavaScriptEnabled(enabled: Boolean) {
        runtime?.settings?.javaScriptEnabled = enabled
    }

    fun isBuiltInBridgeId(extensionId: String): Boolean = extensionId == BRIDGE_EXTENSION_ID
}
