# TrueSeekr GeckoBrowser — GeckoView Migration Matrix

## Baseline & Identity

| Item | Value |
|---|---|
| Source repository | `https://github.com/EterOverseer/TrueSeekr-MangaBrowser` |
| Source branch | `main` |
| Verified baseline commit | `1576004953fbd499a3b5275eeb81cb1a674c6ee5` (`v1.0_WebViewFullRelease`) |
| Target repository | `EterOverseer/TrueSeekr-GeckoBrowser` (separate repo; never push to original) |
| App name | `TrueSeekr GeckoBrowser` |
| Application ID | `com.eteroverseer.trueseekr.gecko` (installs side-by-side with `com.eteroverseer.trueseekr.browser`) |
| Gradle namespace | `com.example` (kept unchanged to preserve generated `R` class and baseline package layout) |
| Isolated Workspace folder | `2seekr-gecko` (original WebView app uses `2seekr`) |
| GeckoView artifact | `org.mozilla.geckoview:geckoview:162.0.20261218144139` |
| GeckoView channel | Release (Stable) from `https://maven.mozilla.org/maven2/` |
| Minimum Android SDK | **API 26 (Android 8.0)** — bumped from API 24 because modern GeckoView (Firefox 144+ / 162.x) requires API 26+. |

## Architecture Abstraction

Package: `com.example.browser.engine`

- `BrowserEngine` — factory/runtime interface (`GeckoBrowserEngine`)
- `BrowserEngineSession` — per-tab session contract (`GeckoBrowserSession`)
- `BrowserEngineSettings` — immutable settings snapshot (JS, tracking protection, desktop mode, UA override, private mode)
- `BrowserEngineNavigationDelegate` — load start/stop, progress, title, location/history, popup guard, SSL/page errors, long-press, fullscreen, session state
- `BrowserEngineDownloadDelegate` — external response/download routing
- `BrowserEngineMediaDelegate` — native `MediaSession` callbacks (activated, deactivated, metadata, play/pause/stop, position, features)
- `BrowserEnginePermissionDelegate` — Android runtime permissions, content permissions, file chooser requests
- `BrowserEngineExtensionDelegate` — WebExtension hook interface

No inactive Android `WebView` fallback is retained anywhere in the app. The only remaining `android.webkit` import is the stateless filename helper `android.webkit.URLUtil` inside `DownloadController.kt`.

## Complete Feature Migration Matrix

| Feature | Existing implementation (WebView) | GeckoView replacement | Status | Test |
|---|---|---|---|---|
| 1. Runtime lifecycle | Implicit WebView process init | `GeckoRuntimeProvider` singleton `GeckoRuntime` with tracking protection & built-in bridge | Implemented | Automated compile + unit (`GeckoViewAndExtensionsUnitTest`) |
| 2. Session lifecycle | `WebView` instance per tab | `GeckoBrowserSession` wrapping `GeckoSession`, opened on `GeckoRuntime`, closed on tab close | Implemented | Automated compile; device runtime NOT VERIFIED |
| 3. Session creation & destruction | `BrowserWebViewHost` | `GeckoBrowserEngine.createSession(...)` & `close()` | Implemented | Automated compile; device runtime NOT VERIFIED |
| 4. Tab-to-session mapping | `Map<Long, WebView>` in `BrowserViewModel` | `Map<Long, BrowserEngineSession>` in `BrowserViewModel` | Implemented | Automated compile |
| 5. Navigation & history | `WebViewClient` + `WebBackForwardList` | `GeckoSession.NavigationDelegate` + `onCanGoBack`/`onCanGoForward`/`onLocationChange` | Implemented | Automated compile; device runtime NOT VERIFIED |
| 6. Back & forward navigation | `WebView.goBack()` / `goForward()` | `GeckoSession.goBack()` / `goForward()` | Implemented | Automated compile |
| 7. Reload & stop loading | `WebView.reload()` / `stopLoading()` | `GeckoSession.reload(flags)` / `stop()` | Implemented | Automated compile |
| 8. URL loading & search | `WebView.loadUrl()` | `GeckoSession.loadUri()` | Implemented | Automated compile |
| 9. JavaScript configuration | `WebSettings.javaScriptEnabled` | `GeckoSessionSettings.allowJavascript` + global `runtime.settings.javaScriptEnabled` | Implemented | Automated compile |
| 10. Cookie & storage management | `CookieManager` / `WebStorage` | `GeckoRuntime.storageController.clearData(...)` (`COOKIES`, `ALL_SITE_DATA`) | Implemented | Automated compile; device runtime NOT VERIFIED |
| 11. Cache handling | `WebView.clearCache(true)` | `GeckoRuntime.storageController.clearData(ALL_CACHES)` | Implemented | Automated compile |
| 12. Site permissions | `WebChromeClient.onPermissionRequest` / `onGeolocationPermissionsShowPrompt` | `GeckoSession.PermissionDelegate` (`onAndroidPermissionsRequest`, `onContentPermissionRequest`) | Implemented | Automated compile; device runtime NOT VERIFIED |
| 13. Downloads | `WebView.setDownloadListener` | `GeckoSession.ContentDelegate.onExternalResponse` -> `DownloadController` | Implemented | Automated compile; device runtime NOT VERIFIED |
| 14. File upload | `WebChromeClient.onShowFileChooser` + `ValueCallback` | `GeckoPromptHandler.onFilePrompt` -> `EngineFileChooserRequest` in `MainActivity` | Implemented | Automated compile; device runtime NOT VERIFIED |
| 15. Fullscreen | `WebChromeClient.onShowCustomView` | `GeckoSession.ContentDelegate.onFullScreen` + `exitFullScreen()` | Implemented | Automated compile; device runtime NOT VERIFIED |
| 16. JavaScript dialogs | `WebChromeClient.onJsAlert/Confirm/Prompt` | `GeckoPromptHandler` (`AlertPrompt`, `ButtonPrompt`, `TextPrompt`, `ChoicePrompt`) | Implemented | Automated compile; device runtime NOT VERIFIED |
| 17. Authentication prompts | `WebViewClient.onReceivedHttpAuthRequest` | `GeckoPromptHandler.onAuthPrompt` | Implemented | Automated compile; device runtime NOT VERIFIED |
| 18. Certificate & security errors | `WebViewClient.onReceivedSslError` | `GeckoSession.NavigationDelegate.onLoadError` (`ERROR_CATEGORY_SECURITY`) -> `SslFailureInfo` | Implemented | Automated compile |
| 19. Popup windows | `WebChromeClient.onCreateWindow` | `GeckoSession.NavigationDelegate.onNewSession` + `PopupRedirectGuard` | Implemented | Unit (`AdMediaWidgetDuplicateUnitTest`) |
| 20. Context menus & long press | `WebView.HitTestResult` | `GeckoSession.ContentDelegate.onContextMenu` (`ContextElement.linkUri`, `srcUri`, `altText`) | Implemented | Automated compile |
| 21. Long press & text selection | WebView native selection | GeckoView native selection + `ContentDelegate.onContextMenu` | Implemented | Device runtime NOT VERIFIED |
| 22. Desktop mode / user agent | `WebSettings.userAgentString` | `GeckoSessionSettings.USER_AGENT_MODE_DESKTOP/MOBILE` + `VIEWPORT_MODE_DESKTOP/MOBILE` + `userAgentOverride` | Implemented | Automated compile |
| 23. Private browsing | Not fully isolated in WebView | `GeckoSessionSettings.usePrivateMode(true)` | Implemented | Automated compile; device runtime NOT VERIFIED |
| 24. Browser data clearing | `CookieManager` + `WebView.clearCache` + `WebStorage` | `GeckoRuntime.storageController.clearData(...)` with `ClearFlags` | Implemented | Automated compile |
| 25. Web content rendering & scaling | `android.webkit.WebView` view | `org.mozilla.geckoview.GeckoView` in `WebContentViewport` | Implemented | Automated compile |
| 26. Session state persistence | `WebView.saveState` / `restoreState` (`WebViewStateCodec`) | `GeckoSession.SessionState` (`GeckoSessionStateCodec`) | Implemented | Unit (`GeckoViewAndExtensionsUnitTest`) |
| 27. JS evaluation & CSS injection | `WebView.evaluateJavascript` | Built-in WebExtension bridge `resource://android/assets/trueseekr_bridge/` via native messaging (`eval`, `injectCss`) | Implemented | Automated compile; device runtime NOT VERIFIED |
| 28. AdBlock & tracking protection | `AdFilter.setupWebView` + `shouldInterceptRequest` | GeckoView `ContentBlocking` (`EtpLevel.DEFAULT`, `AntiTracking.STP`, `CookieBehavior.ACCEPT_NON_TRACKERS`) + `AdFilterController` URL rules (`shouldBlockUrl`, `isRequestBlockedForScan`) + popup guard | Implemented (behavior difference noted below) | Unit (`AdMediaWidgetDuplicateUnitTest`, `BrowserCoreUnitTest`) |
| 29. Manga Web Scanner & Capture | `ServiceWorkerController` + `WebView` JS eval | `webRequest` image URL forwarding from `trueseekr_bridge` + `BrowserEngineSession` JS eval + Firefox 162 mobile UA | Implemented | Automated compile; live site scan NOT VERIFIED |
| 30. Media player & background audio | JS DOM probes + `WebView` keep-alive | `GeckoSession.mediaSessionDelegate` (`MediaSession.Delegate`) + `setKeepAwakeForBackgroundMedia` + `BrowserMediaService` foreground wake locks | Implemented | Unit (`AdMediaWidgetDuplicateUnitTest`); physical screen-off YouTube 60s NOT VERIFIED |
| 31. Workspace isolation | `2seekr` folder | `2seekr-gecko` folder (`WorkspaceDataManager.WORKSPACE_FOLDER_NAME`) | Implemented | Unit (`GeckoViewAndExtensionsUnitTest`) |
| 32. Manga Library, ComicInfo, CAS, Re-Fix, Re-Formatted, Process Center, Backup/Restore, Smart Navigation | Engine-independent | Preserved unchanged; `BrowserActionId.EXTENSIONS` added to default menu | Preserved | Existing unit test suite |
| 33. Firefox WebExtensions Manager | Not present in baseline | `com.example.extensions.*` (`GeckoExtensionManager`, `AmoApiClient`, `XpiValidator`, `ExtensionPermissionExplainer`, `ExtensionManagerScreen`) | Implemented | Unit (`GeckoViewAndExtensionsUnitTest`); live AMO/XPI install NOT VERIFIED |

## Documented Differences from WebView

1. **AdBlock subresource interception**: GeckoView does not expose a synchronous `shouldInterceptRequest` hook returning `WebResourceResponse`. Network-level tracking/ad protection is enforced natively by GeckoView `ContentBlocking` (Enhanced Tracking Protection) plus URL-level `AdFilterController` checks on navigation/redirects and manga scanning, and users can also install full Firefox WebExtensions such as uBlock Origin.
2. **`evaluateJavascript` replacement**: `GeckoSession` intentionally has no direct `evaluateJavascript` method. All internal script evaluation and CSS injection route through the single built-in WebExtension `resource://android/assets/trueseekr_bridge/` using GeckoView's official native messaging API (`MessageDelegate` / `Port`).
3. **Cookies for downloads**: `android.webkit.CookieManager` does not read GeckoView's cookie jar; `DownloadController` accepts an optional `cookieHeader` parameter and `MangaImageDownloader` runs without reading WebView's cookies.
4. **Minimum SDK**: Updated from API 24 to API 26 as required by Mozilla GeckoView 162.
5. **Background playback verification**: Screen-off 60-second YouTube audio playback and lock-screen controls require verification on a physical Android device and are explicitly marked **NOT VERIFIED** in automated CI.
