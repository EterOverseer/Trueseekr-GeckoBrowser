"use strict";

// Native port connecting GeckoView Android host with the built-in TrueSeekr bridge.
const NATIVE_APP = "trueseekr_bridge";
let nativePort = null;

function ensureNativePort() {
  if (nativePort) return nativePort;
  try {
    nativePort = browser.runtime.connectNative(NATIVE_APP);
    nativePort.onMessage.addListener(handleNativeMessage);
    nativePort.onDisconnect.addListener(() => {
      nativePort = null;
    });
  } catch (e) {
    nativePort = null;
  }
  return nativePort;
}

function sendToNative(payload) {
  const port = ensureNativePort();
  if (!port) return;
  try {
    port.postMessage(payload);
  } catch (e) {
    // Ignore disconnected port during teardown
  }
}

async function handleNativeMessage(message) {
  if (!message || typeof message !== "object") return;
  if (message.type === "eval") {
    const requestId = message.requestId || "";
    const script = message.script || "";
    const tabId = typeof message.tabId === "number" ? message.tabId : undefined;
    try {
      let targetTabId = tabId;
      if (targetTabId === undefined) {
        const tabs = await browser.tabs.query({ active: true });
        if (tabs && tabs.length > 0) targetTabId = tabs[0].id;
      }
      if (targetTabId === undefined) {
        sendToNative({ type: "evalResult", requestId, error: "No active tab" });
        return;
      }
      const results = await browser.tabs.executeScript(targetTabId, {
        code: script,
        runAt: "document_idle",
      });
      const value = results && results.length > 0 ? results[0] : null;
      sendToNative({
        type: "evalResult",
        requestId,
        result: typeof value === "string" ? value : JSON.stringify(value),
      });
    } catch (err) {
      sendToNative({
        type: "evalResult",
        requestId,
        error: String(err && err.message ? err.message : err),
      });
    }
  } else if (message.type === "injectCss") {
    const css = message.css || "";
    const tabId = typeof message.tabId === "number" ? message.tabId : undefined;
    if (!css) return;
    try {
      let targetTabId = tabId;
      if (targetTabId === undefined) {
        const tabs = await browser.tabs.query({ active: true });
        if (tabs && tabs.length > 0) targetTabId = tabs[0].id;
      }
      if (targetTabId !== undefined) {
        await browser.tabs.insertCSS(targetTabId, { code: css });
      }
    } catch (e) {
      // Ignore CSS injection failures on restricted pages
    }
  }
}

// Forward image requests so MangaCaptureCoordinator sees dynamically loaded images
if (browser.webRequest && browser.webRequest.onBeforeRequest) {
  browser.webRequest.onBeforeRequest.addListener(
    (details) => {
      if (details.type === "image" && details.url && /^https?:\/\//i.test(details.url)) {
        sendToNative({
          type: "imageRequest",
          url: details.url,
          documentUrl: details.documentUrl || details.originUrl || "",
          tabId: details.tabId,
        });
      }
    },
    { urls: ["http://*/*", "https://*/*"], types: ["image"] }
  );
}

ensureNativePort();
