"use strict";

// Lightweight content script exposing page visibility keep-alive hook and
// forwarding cosmetic/media bridge commands when requested by the native host.
(function () {
  if (window.__tsGeckoBridgeInstalled) return;
  window.__tsGeckoBridgeInstalled = true;
  window.__tsBgPlaybackKeepAlive = false;

  const hiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, "hidden");
  const visDesc = Object.getOwnPropertyDescriptor(Document.prototype, "visibilityState");

  try {
    Object.defineProperty(document, "hidden", {
      configurable: true,
      get: function () {
        if (window.__tsBgPlaybackKeepAlive) return false;
        return hiddenDesc && hiddenDesc.get ? hiddenDesc.get.call(this) : false;
      },
    });
  } catch (e) {}

  try {
    Object.defineProperty(document, "visibilityState", {
      configurable: true,
      get: function () {
        if (window.__tsBgPlaybackKeepAlive) return "visible";
        return visDesc && visDesc.get ? visDesc.get.call(this) : "visible";
      },
    });
  } catch (e) {}

  document.addEventListener(
    "visibilitychange",
    function (event) {
      if (window.__tsBgPlaybackKeepAlive) {
        event.stopImmediatePropagation();
      }
    },
    true
  );

  document.addEventListener(
    "pagehide",
    function (event) {
      if (window.__tsBgPlaybackKeepAlive) {
        event.stopImmediatePropagation();
      }
    },
    true
  );
})();
