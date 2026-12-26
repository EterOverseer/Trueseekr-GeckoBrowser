package com.example.browser.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import android.view.View
import com.example.browser.AdBlockEngine
import com.example.browser.AdFilterController
import com.example.browser.NavigationDecision
import com.example.browser.PageErrorInfo
import com.example.browser.PopupRedirectGuard
import com.example.browser.SslErrorKind
import com.example.browser.SslFailureInfo
import com.example.browser.UrlUtils
import com.example.browser.WebLongPressTarget
import com.example.manga.InterceptedImageRegistry
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.util.concurrent.atomic.AtomicInteger

/**
 * Production Mozilla GeckoView implementation of [BrowserEngine].
 */
class GeckoBrowserEngine(
    private val context: Context,
    private val adBlockEngine: AdBlockEngine,
    private val adFilterController: AdFilterController,
    private val popupRedirectGuard: PopupRedirectGuard,
) : BrowserEngine {

    override val engineName: String = "Mozilla GeckoView"
    override val engineVersion: String = GeckoRuntimeProvider.GECKOVIEW_VERSION

    val runtime: GeckoRuntime
        get() = GeckoRuntimeProvider.getOrCreate(context)

    override fun createSession(
        tabId: Long,
        settings: BrowserEngineSettings,
        navigationDelegate: BrowserEngineNavigationDelegate,
        downloadDelegate: BrowserEngineDownloadDelegate,
        mediaDelegate: BrowserEngineMediaDelegate,
        permissionDelegate: BrowserEnginePermissionDelegate,
        extensionDelegate: BrowserEngineExtensionDelegate?,
    ): BrowserEngineSession {
        return GeckoBrowserSession(
            tabId = tabId,
            context = context,
            runtime = runtime,
            initialSettings = settings,
            adBlockEngine = adBlockEngine,
            adFilterController = adFilterController,
            popupRedirectGuard = popupRedirectGuard,
            navigationDelegate = navigationDelegate,
            downloadDelegate = downloadDelegate,
            mediaDelegate = mediaDelegate,
            permissionDelegate = permissionDelegate,
        )
    }

    override fun clearBrowsingData(
        clearCookies: Boolean,
        clearCache: Boolean,
        clearSiteData: Boolean,
        onComplete: ((Boolean) -> Unit)?,
    ) {
        GeckoRuntimeProvider.clearData(clearCookies, clearCache, clearSiteData, onComplete)
    }

    override fun setJavaScriptEnabledGlobal(enabled: Boolean) {
        GeckoRuntimeProvider.setJavaScriptEnabled(enabled)
    }
}

/**
 * Production Mozilla [GeckoSession] implementation backing a browser tab.
 */
class GeckoBrowserSession(
    override val tabId: Long,
    private val context: Context,
    private val runtime: GeckoRuntime,
    initialSettings: BrowserEngineSettings,
    private val adBlockEngine: AdBlockEngine,
    private val adFilterController: AdFilterController,
    private val popupRedirectGuard: PopupRedirectGuard,
    private val navigationDelegate: BrowserEngineNavigationDelegate,
    private val downloadDelegate: BrowserEngineDownloadDelegate,
    private val mediaDelegate: BrowserEngineMediaDelegate,
    private val permissionDelegate: BrowserEnginePermissionDelegate,
) : BrowserEngineSession {

    val geckoSession: GeckoSession = GeckoSession(
        GeckoSessionSettings.Builder()
            .usePrivateMode(initialSettings.privateMode)
            .useTrackingProtection(initialSettings.trackingProtectionEnabled)
            .userAgentMode(
                if (initialSettings.desktopMode) {
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                },
            )
            .viewportMode(
                if (initialSettings.desktopMode) {
                    GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                },
            )
            .allowJavascript(initialSettings.javaScriptEnabled)
            .suspendMediaWhenInactive(!initialSettings.allowBackgroundMedia)
            .apply {
                val ua = initialSettings.userAgentOverride
                if (!ua.isNullOrBlank()) {
                    userAgentOverride(ua)
                }
            }
            .build(),
    )

    @Volatile
    private var _currentUrl: String = ""
    override val currentUrl: String get() = _currentUrl

    @Volatile
    private var _currentTitle: String = ""
    override val currentTitle: String get() = _currentTitle

    @Volatile
    private var _canGoBack: Boolean = false
    override val canGoBack: Boolean get() = _canGoBack

    @Volatile
    private var _canGoForward: Boolean = false
    override val canGoForward: Boolean get() = _canGoForward

    override val isPrivate: Boolean = initialSettings.privateMode

    @Volatile
    private var latestSessionState: GeckoSession.SessionState? = null

    @Volatile
    private var activeMediaSession: MediaSession? = null

    @Volatile
    private var activeMediaSupportsNext: Boolean = false

    @Volatile
    private var activeMediaSupportsPrev: Boolean = false

    @Volatile
    private var attachedView: GeckoView? = null

    @Volatile
    private var lastUserTouchElapsedMs: Long = 0L

    @Volatile
    private var explicitNavigationUntilMs: Long = 0L

    @Volatile
    private var isClosed: Boolean = false

    @Volatile
    private var keepAwakeForBackgroundMedia: Boolean = false

    private val blockedAdCount = AtomicInteger(0)

    init {
        configureDelegates()
        geckoSession.open(runtime)
    }

    private fun configureDelegates() {
        geckoSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest,
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri
                if (uri.startsWith("about:") || uri.startsWith("data:") || uri.startsWith("blob:")) {
                    return GeckoResult.allow()
                }
                if (!UrlUtils.isHttpOrHttps(uri)) {
                    val isSiteEnabled = adBlockEngine.isEnabledForSite(_currentUrl)
                    val decision = popupRedirectGuard.evaluateMainFrameNavigation(
                        currentPageUrl = _currentUrl,
                        targetUrl = uri,
                        hasUserGesture = !request.isDirectNavigation,
                        lastUserTouchElapsedMs = lastUserTouchElapsedMs,
                        nowElapsedMs = SystemClock.uptimeMillis(),
                        isExplicitAppNavigation = isExplicitNavigationActive(),
                        isSiteEnabled = isSiteEnabled,
                    )
                    if (decision is NavigationDecision.Block) {
                        adFilterController.blockingLog.record(
                            rawUrl = uri,
                            category = "External",
                            reason = "Blocked non-HTTP scheme",
                            mode = popupRedirectGuard.protectionMode,
                        )
                        navigationDelegate.onPopupOrRedirectBlocked(tabId, decision)
                    }
                    return GeckoResult.deny()
                }

                // Ad & tracker check for main-frame or redirect navigation
                val isSiteEnabled = adBlockEngine.isEnabledForSite(_currentUrl)
                if (isSiteEnabled && !request.isDirectNavigation &&
                    adFilterController.isRequestBlockedForScan(uri, _currentUrl, adBlockEngine)
                ) {
                    val total = blockedAdCount.incrementAndGet()
                    navigationDelegate.onAdBlocked(tabId, total)
                    return GeckoResult.deny()
                }

                val decision = popupRedirectGuard.evaluateMainFrameNavigation(
                    currentPageUrl = _currentUrl,
                    targetUrl = uri,
                    hasUserGesture = !request.isRedirect,
                    lastUserTouchElapsedMs = lastUserTouchElapsedMs,
                    nowElapsedMs = SystemClock.uptimeMillis(),
                    isExplicitAppNavigation = isExplicitNavigationActive(),
                    isSiteEnabled = isSiteEnabled,
                )
                if (decision is NavigationDecision.Block) {
                    adFilterController.blockingLog.record(
                        rawUrl = uri,
                        category = "Redirect",
                        reason = "Blocked suspicious redirect",
                        mode = popupRedirectGuard.protectionMode,
                    )
                    navigationDelegate.onPopupOrRedirectBlocked(tabId, decision)
                    return GeckoResult.deny()
                }
                return GeckoResult.allow()
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                _canGoBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                _canGoForward = canGoForward
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean,
            ) {
                val safeUrl = url.orEmpty()
                if (safeUrl.isNotBlank() && safeUrl != "about:blank") {
                    _currentUrl = safeUrl
                    navigationDelegate.onVisitedHistoryUpdated(
                        tabId = tabId,
                        url = safeUrl,
                        canGoBack = _canGoBack,
                        canGoForward = _canGoForward,
                    )
                }
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String,
            ): GeckoResult<GeckoSession>? {
                val isSiteEnabled = adBlockEngine.isEnabledForSite(_currentUrl)
                val decision = popupRedirectGuard.evaluateNewWindow(
                    targetUrl = uri,
                    isUserGesture = true,
                    currentPageUrl = _currentUrl,
                    isSiteEnabled = isSiteEnabled,
                    lastUserTouchElapsedMs = lastUserTouchElapsedMs,
                    nowElapsedMs = SystemClock.uptimeMillis(),
                )
                if (decision is NavigationDecision.Block) {
                    adFilterController.blockingLog.record(
                        rawUrl = uri,
                        category = "Popup",
                        reason = "Blocked new window",
                        mode = popupRedirectGuard.protectionMode,
                    )
                    navigationDelegate.onPopupOrRedirectBlocked(tabId, decision)
                    return null
                }
                val newSession = navigationDelegate.onOpenNewTabRequested(
                    sourceTabId = tabId,
                    url = uri,
                    selectTab = true,
                ) as? GeckoBrowserSession
                return if (newSession != null) {
                    GeckoResult.fromValue(newSession.geckoSession)
                } else {
                    loadUrl(uri)
                    null
                }
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError,
            ): GeckoResult<String>? {
                val targetUri = uri ?: _currentUrl
                if (error.category == WebRequestError.ERROR_CATEGORY_SECURITY) {
                    val kind = when (error.code) {
                        WebRequestError.ERROR_SECURITY_BAD_CERT -> SslErrorKind.UNTRUSTED
                        else -> SslErrorKind.INVALID
                    }
                    navigationDelegate.onSslErrorBlocked(
                        tabId = tabId,
                        info = SslFailureInfo(
                            host = UrlUtils.displayHostOrUrl(targetUri),
                            url = targetUri,
                            kind = kind,
                        ),
                    )
                } else {
                    navigationDelegate.onPageError(
                        tabId = tabId,
                        info = PageErrorInfo(
                            url = targetUri,
                            description = describeWebError(error),
                        ),
                    )
                }
                return null
            }
        }

        geckoSession.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (url.isNotBlank() && url != "about:blank") {
                    _currentUrl = url
                    blockedAdCount.set(0)
                    InterceptedImageRegistry.clearTab(tabId)
                    if (keepAwakeForBackgroundMedia) {
                        geckoSession.settings.suspendMediaWhenInactive = false
                        geckoSession.setActive(true)
                        GeckoRuntimeProvider.setBackgroundKeepAliveForTab(tabId, url, true)
                    }
                    navigationDelegate.onNavigationStarted(
                        tabId = tabId,
                        url = url,
                        canGoBack = _canGoBack,
                        canGoForward = _canGoForward,
                    )
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                if (keepAwakeForBackgroundMedia) {
                    geckoSession.settings.suspendMediaWhenInactive = false
                    geckoSession.setActive(true)
                    GeckoRuntimeProvider.setBackgroundKeepAliveForTab(tabId, _currentUrl, true)
                }
                val blob = GeckoSessionStateCodec.encode(latestSessionState)
                navigationDelegate.onNavigationFinished(
                    tabId = tabId,
                    url = _currentUrl,
                    title = _currentTitle,
                    canGoBack = _canGoBack,
                    canGoForward = _canGoForward,
                    savedStateBlob = blob,
                )
                navigationDelegate.onApplyPageCustomHideRules(
                    tabId = tabId,
                    session = this@GeckoBrowserSession,
                    pageUrl = _currentUrl,
                )
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                navigationDelegate.onNavigationProgress(tabId, progress)
            }

            override fun onSessionStateChange(
                session: GeckoSession,
                sessionState: GeckoSession.SessionState,
            ) {
                latestSessionState = sessionState
                navigationDelegate.onSessionStateUpdated(
                    tabId = tabId,
                    savedStateBlob = GeckoSessionStateCodec.encode(sessionState),
                )
            }
        }

        geckoSession.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                val safeTitle = title.orEmpty()
                if (safeTitle.isNotBlank()) {
                    _currentTitle = safeTitle
                    navigationDelegate.onTitleChanged(tabId, safeTitle)
                }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                navigationDelegate.onFullscreenChanged(tabId, fullScreen)
            }

            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement,
            ) {
                val linkUrl = element.linkUri?.takeIf { it.isNotBlank() }
                val imageUrl = element.srcUri?.takeIf { it.isNotBlank() }
                if (linkUrl != null || imageUrl != null) {
                    val target = WebLongPressTarget(
                        linkUrl = linkUrl,
                        imageUrl = imageUrl,
                        pageUrl = _currentUrl,
                        linkTitle = element.altText.orEmpty().ifBlank { null },
                    )
                    navigationDelegate.onLongPress(tabId, target)
                }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val contentDisposition = response.headers["Content-Disposition"]
                    ?: response.headers["content-disposition"]
                val contentType = response.headers["Content-Type"]
                    ?: response.headers["content-type"]
                downloadDelegate.onDownloadRequested(
                    tabId = tabId,
                    request = EngineDownloadRequest(
                        url = response.uri,
                        userAgent = geckoSession.settings.userAgentOverride.orEmpty(),
                        contentDisposition = contentDisposition,
                        mimeType = contentType?.substringBefore(';')?.trim(),
                    ),
                )
            }

            override fun onFirstComposite(session: GeckoSession) {
                navigationDelegate.onFirstComposite(tabId)
            }
        }

        geckoSession.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
                if (activeMediaSession !== mediaSession) {
                    activeMediaSupportsNext = false
                    activeMediaSupportsPrev = false
                }
                activeMediaSession = mediaSession
                mediaDelegate.onMediaActivated(tabId, _currentUrl, _currentTitle)
            }

            override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
                if (activeMediaSession === mediaSession) {
                    activeMediaSession = null
                    activeMediaSupportsNext = false
                    activeMediaSupportsPrev = false
                }
                mediaDelegate.onMediaDeactivated(tabId)
            }

            override fun onMetadata(
                session: GeckoSession,
                mediaSession: MediaSession,
                meta: MediaSession.Metadata,
            ) {
                activeMediaSession = mediaSession
                val title = meta.title.orEmpty()
                val artist = meta.artist.orEmpty()
                val album = meta.album.orEmpty()
                mediaDelegate.onMediaMetadata(
                    tabId = tabId,
                    metadata = EngineMediaMetadata(
                        title = title,
                        artist = artist,
                        album = album,
                        artworkUrl = null,
                    ),
                )
                meta.artwork?.let { img ->
                    runCatching {
                        img.getBitmap(256).accept(
                            { bmp ->
                                if (bmp != null && !isClosed) {
                                    mediaDelegate.onMediaMetadata(
                                        tabId = tabId,
                                        metadata = EngineMediaMetadata(
                                            title = title,
                                            artist = artist,
                                            album = album,
                                            artworkBitmap = bmp,
                                        ),
                                    )
                                }
                            },
                            { err ->
                                Log.d("GeckoBrowserSession", "Artwork decode skipped for tab $tabId: ${err?.message}")
                            },
                        )
                    }
                }
            }

            override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
                activeMediaSession = mediaSession
                mediaDelegate.onMediaPlay(tabId)
            }

            override fun onPause(session: GeckoSession, mediaSession: MediaSession) {
                activeMediaSession = mediaSession
                mediaDelegate.onMediaPause(tabId)
            }

            override fun onStop(session: GeckoSession, mediaSession: MediaSession) {
                mediaDelegate.onMediaStop(tabId)
            }

            override fun onPositionState(
                session: GeckoSession,
                mediaSession: MediaSession,
                state: MediaSession.PositionState,
            ) {
                mediaDelegate.onMediaPositionState(
                    tabId = tabId,
                    state = EngineMediaPositionState(
                        durationMs = (state.duration * 1000.0).toLong().coerceAtLeast(0L),
                        positionMs = (state.position * 1000.0).toLong().coerceAtLeast(0L),
                        playbackRate = state.playbackRate,
                    ),
                )
            }

            override fun onFeatures(
                session: GeckoSession,
                mediaSession: MediaSession,
                features: Long,
            ) {
                val supportsNext = (features and MediaSession.Feature.NEXT_TRACK) != 0L
                val supportsPrev = (features and MediaSession.Feature.PREVIOUS_TRACK) != 0L
                val supportsSeek = (features and MediaSession.Feature.SEEK_TO) != 0L
                activeMediaSession = mediaSession
                activeMediaSupportsNext = supportsNext
                activeMediaSupportsPrev = supportsPrev
                mediaDelegate.onMediaFeaturesChanged(
                    tabId = tabId,
                    supportsNext = supportsNext,
                    supportsPrev = supportsPrev,
                    supportsSeek = supportsSeek,
                )
            }
        }

        geckoSession.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback,
            ) {
                if (permissions.isNullOrEmpty()) {
                    callback.grant()
                    return
                }
                permissionDelegate.onRequestAndroidPermissions(
                    permissions = permissions.map { it }.toTypedArray(),
                    onResult = { granted ->
                        if (granted) callback.grant() else callback.reject()
                    },
                )
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission,
            ): GeckoResult<Int> {
                val result = GeckoResult<Int>()
                val name = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "Location"
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Notifications"
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> "Autoplay Media"
                    GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> "Protected Media (DRM)"
                    GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> "Storage Access"
                    else -> "Site Permission"
                }
                // Allow audible autoplay only on user-initiated media sites when requested
                if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE) {
                    result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                    return result
                }
                permissionDelegate.onRequestContentPermission(
                    uri = perm.uri,
                    permissionName = name,
                    onResult = { allowed ->
                        result.complete(
                            if (allowed) {
                                GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                            } else {
                                GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                            },
                        )
                    },
                )
                return result
            }
        }

        geckoSession.promptDelegate = GeckoPromptHandler(
            contextProvider = { attachedView?.context ?: context },
            permissionDelegate = permissionDelegate,
        )
    }

    override fun attachToView(view: View) {
        if (isClosed) return
        val geckoView = view as? GeckoView ?: return
        if (attachedView === geckoView && geckoView.session === geckoSession) {
            GeckoRuntimeProvider.setActiveTabSession(geckoSession)
            return
        }
        geckoView.setOnTouchListener { _, _ ->
            lastUserTouchElapsedMs = SystemClock.uptimeMillis()
            navigationDelegate.onSessionTouched()
            false
        }
        val previous = attachedView
        if (previous != null && previous !== geckoView && previous.session === geckoSession) {
            runCatching { previous.releaseSession() }
        }
        if (geckoView.session !== geckoSession) {
            if (geckoView.session != null) {
                runCatching { geckoView.releaseSession() }
            }
            geckoView.setSession(geckoSession)
        }
        attachedView = geckoView
        GeckoRuntimeProvider.setActiveTabSession(geckoSession)
    }

    override fun detachFromView() {
        val gv = attachedView
        if (gv != null && gv.session === geckoSession) {
            runCatching { gv.releaseSession() }
            com.example.media.MediaEventLog.record(
                "VIEW",
                "detachFromView tab=$tabId view=${System.identityHashCode(gv)}",
            )
        }
        attachedView = null
    }

    override fun detachFromView(view: View) {
        val geckoView = view as? GeckoView ?: return
        if (attachedView === geckoView) {
            if (geckoView.session === geckoSession) {
                runCatching { geckoView.releaseSession() }
                com.example.media.MediaEventLog.record(
                    "VIEW",
                    "detachFromView(owned) tab=$tabId view=${System.identityHashCode(geckoView)}",
                )
            }
            attachedView = null
        } else if (geckoView.session === geckoSession) {
            // Defensive: if the view still holds our session despite attachedView moving,
            // release it only on that stale view without clearing attachedView.
            runCatching { geckoView.releaseSession() }
            com.example.media.MediaEventLog.record(
                "VIEW",
                "detachFromView(stale) tab=$tabId view=${System.identityHashCode(geckoView)}",
            )
        }
    }

    override fun captureSnapshotBitmap(callback: (Bitmap?) -> Unit) {
        val gv = attachedView
        if (isClosed || gv == null || gv.session !== geckoSession) {
            callback(null)
            return
        }
        runCatching {
            gv.capturePixels().accept(
                { bitmap -> callback(bitmap) },
                { _ -> callback(null) },
            )
        }.onFailure {
            callback(null)
        }
    }

    override fun loadUrl(url: String, headers: Map<String, String>) {
        if (isClosed) return
        explicitNavigationUntilMs = SystemClock.uptimeMillis() + 2500L
        _currentUrl = url
        geckoSession.loadUri(url)
    }

    override fun goBack() {
        if (!isClosed) geckoSession.goBack()
    }

    override fun goForward() {
        if (!isClosed) geckoSession.goForward()
    }

    override fun reload(bypassCache: Boolean) {
        if (!isClosed) {
            if (bypassCache) {
                geckoSession.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
            } else {
                geckoSession.reload()
            }
        }
    }

    override fun stop() {
        if (!isClosed) geckoSession.stop()
    }

    override fun applySettings(settings: BrowserEngineSettings) {
        if (isClosed) return
        geckoSession.settings.allowJavascript = settings.javaScriptEnabled
        geckoSession.settings.useTrackingProtection = settings.trackingProtectionEnabled
        geckoSession.settings.userAgentMode = if (settings.desktopMode) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        geckoSession.settings.viewportMode = if (settings.desktopMode) {
            GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        }
        geckoSession.settings.userAgentOverride = settings.userAgentOverride
        geckoSession.settings.suspendMediaWhenInactive = !settings.allowBackgroundMedia
    }

    override fun setActive(active: Boolean) {
        if (!isClosed) geckoSession.setActive(active)
    }

    override fun setFocused(focused: Boolean) {
        if (!isClosed) geckoSession.setFocused(focused)
    }

    override fun setKeepAwakeForBackgroundMedia(enabled: Boolean) {
        if (isClosed) return
        keepAwakeForBackgroundMedia = enabled
        geckoSession.settings.suspendMediaWhenInactive = !enabled
        // Keep GeckoSession active so background audio continues seamlessly
        if (enabled) {
            geckoSession.setActive(true)
        }
        GeckoRuntimeProvider.setBackgroundKeepAliveForTab(
            appTabId = tabId,
            pageUrl = _currentUrl,
            enabled = enabled,
        )
    }

    override fun saveSessionStateBytes(): ByteArray? =
        GeckoSessionStateCodec.encode(latestSessionState)

    override fun restoreSessionStateBytes(bytes: ByteArray?): Boolean {
        if (isClosed) return false
        val state = GeckoSessionStateCodec.decode(bytes) ?: return false
        latestSessionState = state
        return runCatching {
            geckoSession.restoreState(state)
            true
        }.getOrDefault(false)
    }

    override fun evaluateScript(script: String, callback: ((String?) -> Unit)?) {
        if (isClosed) {
            callback?.invoke(null)
            return
        }
        GeckoRuntimeProvider.evaluateScriptViaBridge(
            script = script,
            callback = callback,
            appTabId = tabId,
            pageUrl = _currentUrl,
        )
    }

    override fun injectCss(css: String) {
        if (!isClosed && css.isNotBlank()) {
            GeckoRuntimeProvider.injectCssViaBridge(
                css = css,
                appTabId = tabId,
                pageUrl = _currentUrl,
            )
        }
    }

    override fun playMedia() {
        playMedia(onNoMediaFound = null)
    }

    override fun playMedia(onNoMediaFound: (() -> Unit)?) {
        val ms = activeMediaSession
        if (ms != null) {
            ms.play()
        } else {
            evaluateScript(
                "var v=document.querySelector('video,audio'); if(v){v.play();'ok';}else{'none';}",
                callback = if (onNoMediaFound != null) {
                    { raw ->
                        val trimmed = raw?.trim()?.trim('"', '\'')
                        if (trimmed == "none") {
                            onNoMediaFound()
                        }
                    }
                } else {
                    null
                },
            )
        }
    }

    override fun pauseMedia() {
        val ms = activeMediaSession
        if (ms != null) {
            ms.pause()
        } else {
            evaluateScript("var v=document.querySelector('video,audio'); if(v){v.pause();'ok';}else{'none';}")
        }
    }

    override fun stopMedia() {
        val ms = activeMediaSession
        if (ms != null) {
            ms.stop()
        } else {
            evaluateScript("var v=document.querySelector('video,audio'); if(v){v.pause();v.currentTime=0;'ok';}else{'none';}")
        }
    }

    override fun seekMediaTo(positionMs: Long) {
        val seconds = positionMs.coerceAtLeast(0L) / 1000.0
        val ms = activeMediaSession
        if (ms != null) {
            ms.seekTo(seconds, true)
        } else {
            evaluateScript("var v=document.querySelector('video,audio'); if(v){v.currentTime=$seconds;'ok';}")
        }
    }

    override fun nextTrackMedia() {
        val ms = activeMediaSession
        if (com.example.media.BrowserMediaController.shouldUseMediaSessionSkip(ms != null, activeMediaSupportsNext)) {
            com.example.media.MediaEventLog.record("SKIP", "next via MediaSession tab=$tabId")
            ms!!.nextTrack()
        } else {
            com.example.media.MediaEventLog.record(
                "SKIP",
                "next via pageScript tab=$tabId hasMs=${ms != null} feat=$activeMediaSupportsNext",
            )
            evaluateScript(
                script = com.example.media.BrowserMediaController.buildPageTrackNavigationScript(next = true),
                callback = { raw ->
                    if (!com.example.media.BrowserMediaController.didPageTrackNavigationSucceed(raw)) {
                        com.example.media.MediaEventLog.record("SKIP", "next no_control tab=$tabId")
                    }
                },
            )
        }
    }

    override fun previousTrackMedia() {
        val ms = activeMediaSession
        if (com.example.media.BrowserMediaController.shouldUseMediaSessionSkip(ms != null, activeMediaSupportsPrev)) {
            com.example.media.MediaEventLog.record("SKIP", "prev via MediaSession tab=$tabId")
            ms!!.previousTrack()
        } else {
            com.example.media.MediaEventLog.record(
                "SKIP",
                "prev via pageScript tab=$tabId hasMs=${ms != null} feat=$activeMediaSupportsPrev",
            )
            evaluateScript(
                script = com.example.media.BrowserMediaController.buildPageTrackNavigationScript(next = false),
                callback = { raw ->
                    if (!com.example.media.BrowserMediaController.didPageTrackNavigationSucceed(raw)) {
                        com.example.media.MediaEventLog.record("SKIP", "prev no_control tab=$tabId")
                    }
                },
            )
        }
    }

    override fun setMediaMuted(muted: Boolean) {
        activeMediaSession?.muteAudio(muted)
    }

    override fun notifyAudioFocusChange(focusChange: Int) {
        val ms = activeMediaSession ?: return
        val geckoFocus = when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> MediaSession.SYSTEM_AUDIO_FOCUS_GAIN
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> MediaSession.SYSTEM_AUDIO_FOCUS_TRANSIENT_LOSS
            AudioManager.AUDIOFOCUS_LOSS -> MediaSession.SYSTEM_AUDIO_FOCUS_PERMANENT_LOSS
            else -> return
        }
        runCatching {
            ms.notifySystemAudioFocusChange(geckoFocus)
        }.onFailure { err ->
            Log.w("GeckoBrowserSession", "Failed notifying GeckoView audio focus change", err)
        }
    }

    override fun exitFullscreen() {
        if (!isClosed) geckoSession.exitFullScreen()
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        keepAwakeForBackgroundMedia = false
        GeckoRuntimeProvider.setBackgroundKeepAliveForTab(
            appTabId = tabId,
            pageUrl = _currentUrl,
            enabled = false,
        )
        detachFromView()
        GeckoRuntimeProvider.clearActiveTabSessionIfMatches(geckoSession)
        activeMediaSession = null
        activeMediaSupportsNext = false
        activeMediaSupportsPrev = false
        try {
            geckoSession.close()
        } catch (t: Throwable) {
            Log.w("GeckoBrowserSession", "Error closing GeckoSession for tab $tabId", t)
        }
    }

    private fun isExplicitNavigationActive(): Boolean {
        val now = SystemClock.uptimeMillis()
        return explicitNavigationUntilMs > 0L && now <= explicitNavigationUntilMs
    }

    private fun describeWebError(error: WebRequestError): String = when (error.code) {
        WebRequestError.ERROR_CONNECTION_REFUSED -> "Connection refused"
        WebRequestError.ERROR_NET_RESET -> "Connection reset"
        WebRequestError.ERROR_NET_TIMEOUT -> "Connection timed out"
        WebRequestError.ERROR_UNKNOWN_HOST -> "Server not found"
        WebRequestError.ERROR_OFFLINE -> "Device is offline"
        WebRequestError.ERROR_UNKNOWN_PROTOCOL -> "Unsupported protocol"
        WebRequestError.ERROR_PROXY_CONNECTION_REFUSED -> "Proxy connection refused"
        else -> "Unable to load page (${error.code})"
    }
}
