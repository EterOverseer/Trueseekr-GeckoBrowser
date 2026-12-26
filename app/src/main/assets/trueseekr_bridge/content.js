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

  // Ensure no page stays stuck in the removed compact video mode.
  function cleanupLegacyCompactVideoDom() {
    try {
      var root = document.documentElement;
      if (root) {
        root.classList.remove("__ts-compact-video");
        root.classList.remove("__ts-compact-video-fallback");
      }
      var existing = document.getElementById("__ts_compact_video_style");
      if (existing) existing.remove();
    } catch (e) {}
  }
  cleanupLegacyCompactVideoDom();

  if (typeof browser !== "undefined" && browser.runtime && browser.runtime.onMessage) {
    browser.runtime.onMessage.addListener(function (msg) {
      if (msg && msg.type === "setBgKeepAlive") {
        applyKeepAlive(msg.enabled);
        return Promise.resolve({ ok: true, enabled: currentKeepAlive });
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

    // Ask background.js immediately at document_start whether this tab has keep-alive active.
    try {
      browser.runtime.sendMessage({
        type: "queryBgKeepAlive",
        url: String(location.href || ""),
      }).then(function (resp) {
        if (resp && resp.enabled) {
          applyKeepAlive(true);
        }
      }).catch(function () {});
    } catch (e) {}
  }
})();
