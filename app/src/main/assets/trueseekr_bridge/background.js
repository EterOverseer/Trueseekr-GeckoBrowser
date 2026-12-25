"use strict";

// Native port connecting GeckoView Android host with the built-in TrueSeekr bridge.
const NATIVE_APP = "trueseekr_bridge";
let nativePort = null;

// Tracks desired background playback keep-alive state keyed by host appTabId
// and normalized page URL fallback so Gecko tabIds stay synced across navigations.
const keepAliveByAppTab = new Map(); // appTabId -> { url, enabled, geckoTabId }
const keepAliveByGeckoTab = new Map(); // geckoTabId -> boolean
const compactVideoByAppTab = new Map(); // appTabId -> { urlKey, enabled, geckoTabId }
const compactVideoByGeckoTab = new Map(); // geckoTabId -> boolean

function normalizeUrlKey(raw) {
  if (!raw || typeof raw !== "string") return "";
  try {
    const u = new URL(raw);
    return u.origin + u.pathname;
  } catch (e) {
    return raw.trim();
  }
}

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

async function resolveGeckoTabId(message) {
  if (typeof message.geckoTabId === "number") {
    return message.geckoTabId;
  }
  if (message.appTabId !== undefined && keepAliveByAppTab.has(message.appTabId)) {
    const entry = keepAliveByAppTab.get(message.appTabId);
    if (entry && typeof entry.geckoTabId === "number") {
      return entry.geckoTabId;
    }
  }
  const urlHint = typeof message.pageUrl === "string" ? message.pageUrl.trim() : "";
  if (urlHint) {
    try {
      const targetKey = normalizeUrlKey(urlHint);
      const allTabs = await browser.tabs.query({});
      const exact = allTabs.find((t) => t.url === urlHint);
      if (exact) return exact.id;
      const byPath = allTabs.find((t) => t.url && normalizeUrlKey(t.url) === targetKey);
      if (byPath) return byPath.id;
    } catch (e) {}
  }
  if (typeof message.tabId === "number") {
    try {
      const tab = await browser.tabs.get(message.tabId);
      if (tab && typeof tab.id === "number") return tab.id;
    } catch (e) {}
  }
  const tabs = await browser.tabs.query({ active: true });
  return tabs && tabs.length > 0 ? tabs[0].id : undefined;
}

async function pushKeepAliveToGeckoTab(geckoTabId, enabled) {
  if (geckoTabId === undefined) return false;
  keepAliveByGeckoTab.set(geckoTabId, !!enabled);
  try {
    await browser.tabs.sendMessage(geckoTabId, {
      type: "setBgKeepAlive",
      enabled: !!enabled,
    });
    return true;
  } catch (e) {
    // Fallback if content script message listener isn't ready yet.
    try {
      const flag = enabled ? "true" : "false";
      await browser.tabs.executeScript(geckoTabId, {
        code:
          "(function(){" +
          "window.__tsBgPlaybackKeepAlive=" + flag + ";" +
          "try{var d=typeof cloneInto==='function'?cloneInto({enabled:" + flag + "},window):{enabled:" + flag + "};" +
          "window.dispatchEvent(new CustomEvent('__ts_gecko_bg_keepalive_event',{detail:d}));}catch(e){}" +
          "try{if(window.wrappedJSObject){window.wrappedJSObject.__tsBgPlaybackKeepAlive=" + flag + ";}}catch(e){}" +
          "'ok';})();",
        runAt: "document_start",
      });
      return true;
    } catch (err) {
      return false;
    }
  }
}

async function pushCompactVideoToGeckoTab(geckoTabId, enabled) {
  if (geckoTabId === undefined) return false;
  if (enabled) {
    compactVideoByGeckoTab.set(geckoTabId, true);
  } else {
    compactVideoByGeckoTab.delete(geckoTabId);
  }
  try {
    await browser.tabs.sendMessage(geckoTabId, {
      type: "setCompactVideoMode",
      enabled: !!enabled,
    });
    return true;
  } catch (e) {
    return false;
  }
}

async function handleNativeMessage(message) {
  if (!message || typeof message !== "object") return;

  if (message.type === "setCompactVideo") {
    const appTabId = message.appTabId;
    const pageUrl = typeof message.pageUrl === "string" ? message.pageUrl : "";
    const enabled = !!message.enabled;
    const resolvedId = await resolveGeckoTabId(message);

    if (enabled) {
      if (appTabId !== undefined) {
        compactVideoByAppTab.set(appTabId, {
          urlKey: normalizeUrlKey(pageUrl),
          enabled: true,
          geckoTabId: resolvedId,
        });
      }
      if (resolvedId !== undefined) {
        await pushCompactVideoToGeckoTab(resolvedId, true);
      }
    } else {
      const prev = appTabId !== undefined ? compactVideoByAppTab.get(appTabId) : null;
      if (appTabId !== undefined) {
        compactVideoByAppTab.delete(appTabId);
      }
      const targetId = prev && typeof prev.geckoTabId === "number" ? prev.geckoTabId : resolvedId;
      if (targetId !== undefined) {
        compactVideoByGeckoTab.delete(targetId);
        await pushCompactVideoToGeckoTab(targetId, false);
      }
    }
    return;
  }

  if (message.type === "setKeepAlive") {
    const appTabId = message.appTabId;
    const pageUrl = typeof message.pageUrl === "string" ? message.pageUrl : "";
    const enabled = !!message.enabled;
    const resolvedId = await resolveGeckoTabId(message);

    if (enabled) {
      if (appTabId !== undefined) {
        keepAliveByAppTab.set(appTabId, {
          url: pageUrl,
          urlKey: normalizeUrlKey(pageUrl),
          enabled: true,
          geckoTabId: resolvedId,
        });
      }
      if (resolvedId !== undefined) {
        await pushKeepAliveToGeckoTab(resolvedId, true);
      }
    } else {
      const prev = appTabId !== undefined ? keepAliveByAppTab.get(appTabId) : null;
      if (appTabId !== undefined) {
        keepAliveByAppTab.delete(appTabId);
      }
      const targetId = prev && typeof prev.geckoTabId === "number" ? prev.geckoTabId : resolvedId;
      if (targetId !== undefined) {
        keepAliveByGeckoTab.delete(targetId);
        await pushKeepAliveToGeckoTab(targetId, false);
      }
    }
    return;
  }

  if (message.type === "eval") {
    const requestId = message.requestId || "";
    const script = message.script || "";
    try {
      const targetTabId = await resolveGeckoTabId(message);
      if (targetTabId === undefined) {
        sendToNative({ type: "evalResult", requestId, error: "No matching tab" });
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
    if (!css) return;
    try {
      const targetTabId = await resolveGeckoTabId(message);
      if (targetTabId !== undefined) {
        await browser.tabs.insertCSS(targetTabId, { code: css });
      }
    } catch (e) {
      // Ignore CSS injection failures on restricted pages
    }
  }
}

// Respond to document_start queries from content.js so newly loaded pages get
// their exact keep-alive state without waiting for the next native message.
if (browser.runtime && browser.runtime.onMessage) {
  browser.runtime.onMessage.addListener((msg, sender) => {
    if (!msg || msg.type !== "queryBgKeepAlive") return undefined;
    const senderTabId = sender && sender.tab ? sender.tab.id : undefined;
    const senderUrlKey = normalizeUrlKey(msg.url || (sender && sender.tab ? sender.tab.url : ""));
    let keepAlive = false;
    let compactVideo = false;
    if (senderTabId !== undefined && keepAliveByGeckoTab.get(senderTabId) === true) {
      keepAlive = true;
    } else {
      for (const entry of keepAliveByAppTab.values()) {
        if (!entry.enabled) continue;
        if (senderTabId !== undefined && entry.geckoTabId === senderTabId) {
          keepAlive = true;
          break;
        }
        if (senderUrlKey && entry.urlKey && senderUrlKey === entry.urlKey) {
          if (senderTabId !== undefined) entry.geckoTabId = senderTabId;
          keepAliveByGeckoTab.set(senderTabId, true);
          keepAlive = true;
          break;
        }
      }
    }
    if (senderTabId !== undefined && compactVideoByGeckoTab.get(senderTabId) === true) {
      compactVideo = true;
    } else {
      for (const entry of compactVideoByAppTab.values()) {
        if (!entry.enabled) continue;
        if (senderTabId !== undefined && entry.geckoTabId === senderTabId) {
          compactVideo = true;
          break;
        }
        if (senderUrlKey && entry.urlKey && senderUrlKey === entry.urlKey) {
          if (senderTabId !== undefined) entry.geckoTabId = senderTabId;
          compactVideoByGeckoTab.set(senderTabId, true);
          compactVideo = true;
          break;
        }
      }
    }
    return Promise.resolve({ enabled: keepAlive, compactVideo: compactVideo });
  });
}

if (browser.tabs && browser.tabs.onRemoved) {
  browser.tabs.onRemoved.addListener((removedTabId) => {
    keepAliveByGeckoTab.delete(removedTabId);
    compactVideoByGeckoTab.delete(removedTabId);
    for (const [appTabId, entry] of keepAliveByAppTab.entries()) {
      if (entry.geckoTabId === removedTabId) {
        keepAliveByAppTab.delete(appTabId);
      }
    }
    for (const [appTabId, entry] of compactVideoByAppTab.entries()) {
      if (entry.geckoTabId === removedTabId) {
        compactVideoByAppTab.delete(appTabId);
      }
    }
  });
}

if (browser.tabs && browser.tabs.onUpdated) {
  browser.tabs.onUpdated.addListener((tabId, changeInfo) => {
    if (changeInfo.status === "loading" || changeInfo.status === "complete") {
      if (keepAliveByGeckoTab.get(tabId) === true) {
        pushKeepAliveToGeckoTab(tabId, true);
      }
      if (compactVideoByGeckoTab.get(tabId) === true) {
        pushCompactVideoToGeckoTab(tabId, true);
      }
    }
  });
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
