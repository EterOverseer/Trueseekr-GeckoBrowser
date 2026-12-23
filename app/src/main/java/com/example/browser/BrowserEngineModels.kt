package com.example.browser

import android.os.SystemClock
import java.util.concurrent.atomic.AtomicInteger

enum class SslErrorKind {
    EXPIRED,
    UNTRUSTED,
    ID_MISMATCH,
    INVALID,
}

data class SslFailureInfo(
    val host: String,
    val url: String,
    val kind: SslErrorKind,
)

data class PageErrorInfo(
    val url: String,
    val description: String,
)

class TabRuntime(
    val tabId: Long,
    initialUrl: String,
) {
    @Volatile
    var currentPageUrl: String = initialUrl

    @Volatile
    var lastUserTouchElapsedMs: Long = 0L

    @Volatile
    var explicitNavigationUntilMs: Long = 0L

    val blockedAdCount = AtomicInteger(0)

    var defaultMobileUserAgent: String = ""

    fun markExplicitNavigation() {
        explicitNavigationUntilMs = SystemClock.uptimeMillis() + 2500L
    }

    fun isExplicitNavigationActive(nowElapsedMs: Long): Boolean =
        explicitNavigationUntilMs > 0L && nowElapsedMs <= explicitNavigationUntilMs

    fun clearInteractionSignals() {
        explicitNavigationUntilMs = 0L
        lastUserTouchElapsedMs = 0L
    }
}

object BackgroundPlaybackScripts {
    const val FLAG_NAME = "__tsBgPlaybackKeepAlive"
    private const val PATCH_GUARD = "__tsBgVisibilityPatched"

    /**
     * Keeps Page Visibility API reporting "visible" and suppresses visibilitychange/pagehide/freeze
     * events ONLY while [FLAG_NAME] is true on the active background-playback tab.
     * On GeckoView, this logic is also built into `assets/trueseekr_bridge/content.js`.
     */
    fun buildVisibilityKeepAliveScript(enabled: Boolean): String = """
        (function(){
            try {
                window.$FLAG_NAME = $enabled;
                if (window.$PATCH_GUARD) return;
                window.$PATCH_GUARD = true;
                var hiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden');
                var visDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState');
                var wkHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'webkitHidden');
                var wkVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'webkitVisibilityState');
                try {
                    Object.defineProperty(document, 'hidden', {
                        configurable: true,
                        get: function(){
                            if (window.$FLAG_NAME) return false;
                            return hiddenDesc && hiddenDesc.get ? hiddenDesc.get.call(this) : false;
                        }
                    });
                } catch(e) {}
                try {
                    Object.defineProperty(document, 'visibilityState', {
                        configurable: true,
                        get: function(){
                            if (window.$FLAG_NAME) return 'visible';
                            return visDesc && visDesc.get ? visDesc.get.call(this) : 'visible';
                        }
                    });
                } catch(e) {}
                try {
                    Object.defineProperty(document, 'webkitHidden', {
                        configurable: true,
                        get: function(){
                            if (window.$FLAG_NAME) return false;
                            return wkHiddenDesc && wkHiddenDesc.get ? wkHiddenDesc.get.call(this) : false;
                        }
                    });
                } catch(e) {}
                try {
                    Object.defineProperty(document, 'webkitVisibilityState', {
                        configurable: true,
                        get: function(){
                            if (window.$FLAG_NAME) return 'visible';
                            return wkVisDesc && wkVisDesc.get ? wkVisDesc.get.call(this) : 'visible';
                        }
                    });
                } catch(e) {}
                var blockEvent = function(ev){
                    if (window.$FLAG_NAME) {
                        try { ev.stopImmediatePropagation(); } catch(e) {}
                        try { ev.stopPropagation(); } catch(e) {}
                    }
                };
                var events = ['visibilitychange', 'webkitvisibilitychange', 'mozvisibilitychange', 'pagehide', 'freeze'];
                for (var i = 0; i < events.length; i++) {
                    document.addEventListener(events[i], blockEvent, true);
                    window.addEventListener(events[i], blockEvent, true);
                }
            } catch(e) {}
        })();
    """.trimIndent()
}
