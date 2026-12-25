"use strict";

// TrueSeekr GeckoView bridge content script.
// Injects a reversible Page Visibility & lifecycle keep-alive shim into the
// PAGE MAIN WORLD (not just the isolated WebExtension content-script world)
// so media players such as HTML5 video/audio and YouTube continue playing
// while background playback keep-alive is explicitly enabled for this tab.
(function () {
  if (window.__tsGeckoBridgeInstalled) return;
  window.__tsGeckoBridgeInstalled = true;

  var KEEP_ALIVE_EVENT = "__ts_gecko_bg_keepalive_event";
  var currentKeepAlive = false;
  var mainWorldInjected = false;

  function buildMainWorldShim() {
    return (
      "(function(){" +
      "if(window.__tsPageBgShimInstalled) return;" +
      "window.__tsPageBgShimInstalled=true;" +
      "window.__tsBgPlaybackKeepAlive=false;" +
      "var origHidden=Object.getOwnPropertyDescriptor(Document.prototype,'hidden');" +
      "var origVis=Object.getOwnPropertyDescriptor(Document.prototype,'visibilityState');" +
      "var origWkHidden=Object.getOwnPropertyDescriptor(Document.prototype,'webkitHidden');" +
      "var origWkVis=Object.getOwnPropertyDescriptor(Document.prototype,'webkitVisibilityState');" +
      "function wrapBool(name,orig){" +
      "  try{Object.defineProperty(document,name,{configurable:true,get:function(){" +
      "    if(window.__tsBgPlaybackKeepAlive) return false;" +
      "    return orig&&orig.get?orig.get.call(this):false;" +
      "  }});}catch(e){}" +
      "}" +
      "function wrapVis(name,orig){" +
      "  try{Object.defineProperty(document,name,{configurable:true,get:function(){" +
      "    if(window.__tsBgPlaybackKeepAlive) return 'visible';" +
      "    return orig&&orig.get?orig.get.call(this):'visible';" +
      "  }});}catch(e){}" +
      "}" +
      "wrapBool('hidden',origHidden);" +
      "wrapVis('visibilityState',origVis);" +
      "wrapBool('webkitHidden',origWkHidden);" +
      "wrapVis('webkitVisibilityState',origWkVis);" +
      "function blockWhenActive(ev){" +
      "  if(window.__tsBgPlaybackKeepAlive){" +
      "    ev.stopImmediatePropagation();" +
      "  }" +
      "}" +
      "['visibilitychange','webkitvisibilitychange','pagehide','freeze'].forEach(function(type){" +
      "  document.addEventListener(type,blockWhenActive,true);" +
      "  window.addEventListener(type,blockWhenActive,true);" +
      "});" +
      "window.addEventListener('" + KEEP_ALIVE_EVENT + "',function(ev){" +
      "  var next=!!(ev&&ev.detail&&ev.detail.enabled);" +
      "  window.__tsBgPlaybackKeepAlive=next;" +
      "});" +
      "})();"
    );
  }

  function injectMainWorldShim() {
    if (mainWorldInjected) return;
    mainWorldInjected = true;
    try {
      var script = document.createElement("script");
      script.textContent = buildMainWorldShim();
      var root = document.documentElement || document.head;
      if (root) {
        root.appendChild(script);
        script.remove();
      }
    } catch (e) {
      // Fallback: if DOM isn't ready yet, retry once on DOMContentLoaded.
      mainWorldInjected = false;
    }

    // Also attempt Gecko's privileged Xray wrapper API in case CSP blocks inline <script>.
    try {
      if (typeof window.wrappedJSObject !== "undefined" && window.wrappedJSObject) {
        window.wrappedJSObject.__tsBgPlaybackKeepAlive = currentKeepAlive;
      }
    } catch (e) {}
  }

  function applyKeepAlive(enabled) {
    currentKeepAlive = !!enabled;
    window.__tsBgPlaybackKeepAlive = currentKeepAlive;
    injectMainWorldShim();

    // Sync via CustomEvent into the page main world (works cleanly across worlds on Gecko).
    try {
      var detail = typeof cloneInto === "function"
        ? cloneInto({ enabled: currentKeepAlive }, window)
        : { enabled: currentKeepAlive };
      window.dispatchEvent(new CustomEvent(KEEP_ALIVE_EVENT, { detail: detail }));
    } catch (e) {}

    // Direct wrappedJSObject mirror for pages where CSP prevents inline <script> injection.
    try {
      if (typeof window.wrappedJSObject !== "undefined" && window.wrappedJSObject) {
        window.wrappedJSObject.__tsBgPlaybackKeepAlive = currentKeepAlive;
      }
    } catch (e) {}
  }

  // Fallback isolated-world listener in case a content-script consumer checks document directly.
  try {
    var hiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, "hidden");
    var visDesc = Object.getOwnPropertyDescriptor(Document.prototype, "visibilityState");
    Object.defineProperty(document, "hidden", {
      configurable: true,
      get: function () {
        if (currentKeepAlive) return false;
        return hiddenDesc && hiddenDesc.get ? hiddenDesc.get.call(this) : false;
      },
    });
    Object.defineProperty(document, "visibilityState", {
      configurable: true,
      get: function () {
        if (currentKeepAlive) return "visible";
        return visDesc && visDesc.get ? visDesc.get.call(this) : "visible";
      },
    });
  } catch (e) {}

  injectMainWorldShim();
  if (!mainWorldInjected) {
    document.addEventListener("DOMContentLoaded", function () {
      injectMainWorldShim();
      applyKeepAlive(currentKeepAlive);
    }, { once: true });
  }

  var COMPACT_STYLE_ID = "__ts_compact_video_style";
  var COMPACT_CLASS = "__ts-compact-video";
  var compactVideoEnabled = false;
  var compactObserver = null;

  function isYouTubeHost() {
    var h = (location.hostname || "").toLowerCase();
    return h === "youtube.com" || h.endsWith(".youtube.com") || h === "youtu.be";
  }

  function findPrimaryYouTubePlayer() {
    return (
      document.getElementById("movie_player") ||
      document.querySelector(".html5-video-player") ||
      document.getElementById("player-container-id") ||
      document.querySelector("video")
    );
  }

  function ensureCompactStyle() {
    if (document.getElementById(COMPACT_STYLE_ID)) return;
    var css =
      "html." + COMPACT_CLASS + ", html." + COMPACT_CLASS + " body {" +
      "  margin: 0 !important; padding: 0 !important; overflow: hidden !important; background: #000 !important;" +
      "}" +
      "html." + COMPACT_CLASS + " ytd-masthead," +
      "html." + COMPACT_CLASS + " #secondary," +
      "html." + COMPACT_CLASS + " #below," +
      "html." + COMPACT_CLASS + " #related," +
      "html." + COMPACT_CLASS + " #comments," +
      "html." + COMPACT_CLASS + " ytm-mobile-topbar-renderer," +
      "html." + COMPACT_CLASS + " ytm-single-column-watch-next-results-renderer > :not(:first-child)," +
      "html." + COMPACT_CLASS + " ytm-watch-metadata," +
      "html." + COMPACT_CLASS + " ytm-item-section-renderer," +
      "html." + COMPACT_CLASS + " ytm-pivot-bar-renderer {" +
      "  display: none !important;" +
      "}" +
      "html." + COMPACT_CLASS + " #movie_player," +
      "html." + COMPACT_CLASS + " .html5-video-player," +
      "html." + COMPACT_CLASS + " #player-container-id {" +
      "  position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important;" +
      "  width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important;" +
      "  z-index: 2147483640 !important; background: #000 !important; margin: 0 !important; padding: 0 !important;" +
      "}" +
      "html." + COMPACT_CLASS + " #movie_player video," +
      "html." + COMPACT_CLASS + " .html5-video-player video," +
      "html." + COMPACT_CLASS + " #player-container-id video {" +
      "  width: 100% !important; height: 100% !important; top: 0 !important; left: 0 !important; object-fit: contain !important;" +
      "}" +
      "html." + COMPACT_CLASS + ".__ts-compact-video-fallback video {" +
      "  position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important;" +
      "  z-index: 2147483640 !important; background: #000 !important; object-fit: contain !important;" +
      "}";
    var style = document.createElement("style");
    style.id = COMPACT_STYLE_ID;
    style.textContent = css;
    (document.head || document.documentElement).appendChild(style);
  }

  function syncCompactVideoDom() {
    var root = document.documentElement;
    if (!root) return;
    if (!compactVideoEnabled || !isYouTubeHost()) {
      root.classList.remove(COMPACT_CLASS);
      root.classList.remove("__ts-compact-video-fallback");
      var existing = document.getElementById(COMPACT_STYLE_ID);
      if (existing) existing.remove();
      return;
    }
    var player = findPrimaryYouTubePlayer();
    // If no player element is found, leave the normal page visible rather than showing a blank screen.
    if (!player) {
      root.classList.remove(COMPACT_CLASS);
      root.classList.remove("__ts-compact-video-fallback");
      return;
    }
    ensureCompactStyle();
    root.classList.add(COMPACT_CLASS);
    var isVideoOnly = player.tagName && player.tagName.toLowerCase() === "video";
    if (isVideoOnly) {
      root.classList.add("__ts-compact-video-fallback");
    } else {
      root.classList.remove("__ts-compact-video-fallback");
    }
  }

  function applyCompactVideoMode(enabled) {
    compactVideoEnabled = !!enabled;
    syncCompactVideoDom();
    if (compactVideoEnabled && isYouTubeHost()) {
      if (!compactObserver && typeof MutationObserver !== "undefined") {
        compactObserver = new MutationObserver(function () {
          if (compactVideoEnabled) syncCompactVideoDom();
        });
        try {
          compactObserver.observe(document.documentElement || document, {
            childList: true,
            subtree: true,
          });
        } catch (e) {}
      }
    } else if (compactObserver) {
      try {
        compactObserver.disconnect();
      } catch (e) {}
      compactObserver = null;
    }
  }

  if (typeof browser !== "undefined" && browser.runtime && browser.runtime.onMessage) {
    browser.runtime.onMessage.addListener(function (msg) {
      if (msg && msg.type === "setBgKeepAlive") {
        applyKeepAlive(msg.enabled);
        return Promise.resolve({ ok: true, enabled: currentKeepAlive });
      }
      if (msg && msg.type === "setCompactVideoMode") {
        applyCompactVideoMode(msg.enabled);
        return Promise.resolve({ ok: true, enabled: compactVideoEnabled });
      }
      if (msg && msg.type === "evalInMainWorld" && typeof msg.script === "string") {
        // Only used for explicit app media commands when requested by native host.
        try {
          var res = window.eval(msg.script);
          return Promise.resolve({ ok: true, result: res });
        } catch (err) {
          return Promise.resolve({ ok: false, error: String(err) });
        }
      }
      return undefined;
    });

    // Ask background.js immediately at document_start whether this tab has keep-alive or compact video active.
    try {
      browser.runtime.sendMessage({
        type: "queryBgKeepAlive",
        url: String(location.href || ""),
      }).then(function (resp) {
        if (resp && resp.enabled) {
          applyKeepAlive(true);
        }
        if (resp && resp.compactVideo) {
          applyCompactVideoMode(true);
        }
      }).catch(function () {});
    } catch (e) {}
  }
})();
