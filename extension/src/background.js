// TypeMova Writing E1 service worker — stateless, wakes on message.
// Injects the content script into the active tab on user activation
// (activeTab), or into granted sites. No network, no AI in E1.
"use strict";

var DEFAULTS = { enabled: true, language: "bangla", phonetic: true, allow: [], deny: [] };

chrome.runtime.onInstalled.addListener(function () {
  chrome.storage.local.get(["settings"], function (d) {
    if (!d.settings) chrome.storage.local.set({ settings: DEFAULTS });
  });
  syncAutoInject();
});
chrome.runtime.onStartup.addListener(syncAutoInject);
chrome.permissions.onAdded.addListener(syncAutoInject);
chrome.permissions.onRemoved.addListener(syncAutoInject);

// If the user granted all-sites access, register auto-injection;
// otherwise per-tab activeTab activation only.
function syncAutoInject() {
  chrome.permissions.contains({ origins: ["<all_urls>"] }, function (granted) {
    chrome.scripting.getRegisteredContentScripts({ ids: ["typemova-auto"] }, function (existing) {
      if (granted && !existing.length) {
        chrome.scripting.registerContentScripts([{
          id: "typemova-auto", matches: ["<all_urls>"],
          js: ["src/rules.js", "src/content.js"], runAt: "document_idle"
        }]).catch(function () {});
      } else if (!granted && existing.length) {
        chrome.scripting.unregisterContentScripts({ ids: ["typemova-auto"] }).catch(function () {});
      }
    });
  });
}

function inject(tabId) {
  return chrome.scripting.executeScript({
    target: { tabId: tabId },
    files: ["src/rules.js", "src/content.js"]
  });
}

chrome.runtime.onMessage.addListener(function (msg, sender, sendResponse) {
  if (msg && msg.type === "activate") {
    chrome.tabs.query({ active: true, currentWindow: true }, function (tabs) {
      if (!tabs[0]) { sendResponse({ ok: false, error: "No active tab." }); return; }
      inject(tabs[0].id)
        .then(function () { sendResponse({ ok: true }); })
        .catch(function (e) { sendResponse({ ok: false, error: String(e && e.message || e) }); });
    });
    return true; // async response
  }
  if (msg && msg.type === "getSettings") {
    chrome.storage.local.get(["settings"], function (d) {
      sendResponse({ settings: Object.assign({}, DEFAULTS, d.settings || {}) });
    });
    return true;
  }
  return false;
});
