package com.example.browser.engine

import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import com.example.browser.NavigationDecision
import com.example.browser.PageErrorInfo
import com.example.browser.SslFailureInfo
import com.example.browser.WebLongPressTarget

/**
 * Engine-agnostic browser abstraction separating TrueSeekr business logic
 * from the underlying rendering engine (implemented by Mozilla GeckoView).
 */
interface BrowserEngine {
    val engineName: String
    val engineVersion: String

    fun createSession(
        tabId: Long,
        settings: BrowserEngineSettings,
        navigationDelegate: BrowserEngineNavigationDelegate,
        downloadDelegate: BrowserEngineDownloadDelegate,
        mediaDelegate: BrowserEngineMediaDelegate,
        permissionDelegate: BrowserEnginePermissionDelegate,
        extensionDelegate: BrowserEngineExtensionDelegate? = null,
    ): BrowserEngineSession

    fun clearBrowsingData(
        clearCookies: Boolean = true,
        clearCache: Boolean = true,
        clearSiteData: Boolean = true,
        onComplete: ((Boolean) -> Unit)? = null,
    )

    fun setJavaScriptEnabledGlobal(enabled: Boolean)
}

data class BrowserEngineSettings(
    val javaScriptEnabled: Boolean = true,
    val desktopMode: Boolean = false,
    val privateMode: Boolean = false,
    val trackingProtectionEnabled: Boolean = true,
    val textScalePercent: Int = 100,
    val allowAutoplayMedia: Boolean = false,
    val allowBackgroundMedia: Boolean = true,
    val userAgentOverride: String? = null,
)

data class EngineMediaMetadata(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUrl: String? = null,
    val artworkBitmap: Bitmap? = null,
)

data class EngineMediaPositionState(
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val playbackRate: Double = 1.0,
)

data class EngineDownloadRequest(
    val url: String,
    val userAgent: String,
    val contentDisposition: String?,
    val mimeType: String?,
)

data class EngineFileChooserRequest(
    val mimeTypes: Array<String>,
    val allowMultiple: Boolean,
    val onResult: (Array<Uri>?) -> Unit,
)

interface BrowserEngineSession {
    val tabId: Long
    val currentUrl: String
    val currentTitle: String
    val canGoBack: Boolean
    val canGoForward: Boolean
    val isPrivate: Boolean

    fun attachToView(view: View)
    fun attachToPlayerView(view: View) { attachToView(view) }
    fun detachFromView()
    fun detachFromView(view: View) { detachFromView() }
    fun captureSnapshotBitmap(callback: (Bitmap?) -> Unit) { callback(null) }
    fun setCompactVideoMode(enabled: Boolean) {}
    fun loadUrl(url: String, headers: Map<String, String> = emptyMap())
    fun goBack()
    fun goForward()
    fun reload(bypassCache: Boolean = false)
    fun stop()
    fun applySettings(settings: BrowserEngineSettings)
    fun setActive(active: Boolean)
    fun setFocused(focused: Boolean)
    fun setKeepAwakeForBackgroundMedia(enabled: Boolean)
    fun saveSessionStateBytes(): ByteArray?
    fun restoreSessionStateBytes(bytes: ByteArray?): Boolean
    fun evaluateScript(script: String, callback: ((String?) -> Unit)? = null)
    fun injectCss(css: String)
    fun playMedia()
    fun pauseMedia()
    fun stopMedia()
    fun seekMediaTo(positionMs: Long)
    fun nextTrackMedia()
    fun previousTrackMedia()
    fun setMediaMuted(muted: Boolean)
    fun notifyAudioFocusChange(focusChange: Int) {}
    fun exitFullscreen()
    fun close()
}

interface BrowserEngineNavigationDelegate {
    fun onNavigationStarted(tabId: Long, url: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onNavigationProgress(tabId: Long, progress: Int)
    fun onNavigationFinished(
        tabId: Long,
        url: String,
        title: String,
        canGoBack: Boolean,
        canGoForward: Boolean,
        savedStateBlob: ByteArray?,
    )
    fun onTitleChanged(tabId: Long, title: String)
    fun onVisitedHistoryUpdated(tabId: Long, url: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onAdBlocked(tabId: Long, totalBlockedOnPage: Int)
    fun onPopupOrRedirectBlocked(tabId: Long, decision: NavigationDecision.Block)
    fun onOpenNewTabRequested(sourceTabId: Long, url: String, selectTab: Boolean): BrowserEngineSession?
    fun onSslErrorBlocked(tabId: Long, info: SslFailureInfo)
    fun onPageError(tabId: Long, info: PageErrorInfo)
    fun onFullscreenChanged(tabId: Long, isFullscreen: Boolean)
    fun onLongPress(tabId: Long, target: WebLongPressTarget)
    fun onApplyPageCustomHideRules(tabId: Long, session: BrowserEngineSession, pageUrl: String)
    fun onSessionTouched()
    fun onSessionStateUpdated(tabId: Long, savedStateBlob: ByteArray?)
    fun onFirstComposite(tabId: Long) {}
}

interface BrowserEngineDownloadDelegate {
    fun onDownloadRequested(tabId: Long, request: EngineDownloadRequest)
}

interface BrowserEngineMediaDelegate {
    fun onMediaActivated(tabId: Long, pageUrl: String, pageTitle: String)
    fun onMediaDeactivated(tabId: Long)
    fun onMediaMetadata(tabId: Long, metadata: EngineMediaMetadata)
    fun onMediaPlay(tabId: Long)
    fun onMediaPause(tabId: Long)
    fun onMediaStop(tabId: Long)
    fun onMediaPositionState(tabId: Long, state: EngineMediaPositionState)
    fun onMediaFeaturesChanged(tabId: Long, supportsNext: Boolean, supportsPrev: Boolean, supportsSeek: Boolean)
}

interface BrowserEnginePermissionDelegate {
    fun onRequestFileChooser(request: EngineFileChooserRequest)
    fun onRequestAndroidPermissions(
        permissions: Array<String>,
        onResult: (Boolean) -> Unit,
    )
    fun onRequestContentPermission(
        uri: String,
        permissionName: String,
        onResult: (Boolean) -> Unit,
    )
}

interface BrowserEngineExtensionDelegate {
    fun onExtensionPopupRequested(extensionId: String, title: String, session: BrowserEngineSession)
    fun onExtensionActionUpdated(extensionId: String)
}
