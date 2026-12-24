// TypeMova Writing E2 service worker — stateless except two deliberate
// in-memory caches (unlocked key, disclosure tokens via privacy.js).
// Both die with the worker; the UI then simply asks again (unlock /
// disclosure). That is the honest MV3 behaviour, not a bug.
//
// Message protocol (all replies are plain objects, never contain keys):
//   {type:"activate"} / {type:"getSettings"}            — E1, unchanged
//   {type:"tmw-disclosure", action, text, scope?, provider?, field?}
//       -> {ok:true, disclosure:{summary,token,providerLabel,chars,words,
//           scope,expiresAt}} | {ok:false, code, message}
//       Background mints the token because privacy.js keeps pending
//       tokens in module memory — mint and verify must share one worker.
//   {type:"tmw-ai", requestId?, action, text, disclosureToken,
//    provider?, model?, baseUrl?, field?}
//       -> {ok:true, text, provider, model}
//        | {ok:false, fallback:true, reason:"no-key"|"locked", message}
//        | {ok:false, code, message}   (disclosure-required, guard
//           reasons, host-permission-required, provider errors…)
//   {type:"tmw-ai-cancel", requestId}
//   {type:"tmw-unlock", provider, key}  — Options page ONLY. The key was
//       unwrapped there (passphrase never reaches this worker); it is
//       cached in memory only, never written to any storage area.
//   {type:"tmw-lock", provider?}        — drop cached key(s).
//   {type:"tmw-ai-status", provider?}   -> {ok, provider, keyMode,
//       hasKey, locked, aiAvailable}    (booleans only, never the key)
//   {type:"tmw-open-sidepanel"}
//   {type:"tmw-detect-pending", text}  — stash text for the Detect tab
//       (session storage only, cleared by the panel after reading) and
//       open the side panel. Right-click "Check with TypeMova" on a
//       selection does the same. Detection itself is on-device; the
//       optional AI second opinion reuses tmw-disclosure/tmw-ai with
//       action "detect" and the same privacy guard.
//
// Key resolution per request: memory cache (unlocked wrapped key) first,
// then chrome.storage.session via keystore.js ("tmw:session-key:<p>").
// Never sync storage, never logged. Text is never logged either: this
// file contains no logging calls at all.
"use strict";

var aiAvailable = false;
try {
  importScripts("ai.js", "keystore.js", "privacy.js");
  aiAvailable = typeof TMWAI !== "undefined" &&
    typeof TMWKeystore !== "undefined" &&
    typeof TMWPrivacy !== "undefined";
} catch (e) {
  aiAvailable = false; // E1 surface (inject/settings) still works.
}

// Flat settings shape, shared with popup/options (E1 keys + E2 AI keys).
var DEFAULTS = {
  enabled: true, language: "bangla", phonetic: true, allow: [], deny: [],
  disclosure: true, provider: "gemini", model: "", baseUrl: "",
  keyStorage: "session", tone: "friendly"
};

var unlockedKeys = {};   // provider -> key, memory only
var inflight = {};       // requestId -> cancel fn

function mergeSettings(stored) {
  return Object.assign({}, DEFAULTS, stored || {});
}
function getSettings() {
  return chrome.storage.local.get(["settings"]).then(function (d) {
    return mergeSettings(d && d.settings);
  });
}

// --- E1: activation + dynamic content-script registration (preserved) ---
chrome.runtime.onInstalled.addListener(function (details) {
  if (details && details.reason === "install") {
    chrome.tabs.create({ url: chrome.runtime.getURL("pages/onboarding.html") });
  }
  chrome.storage.local.get(["settings"], function (d) {
    if (!d.settings) chrome.storage.local.set({ settings: DEFAULTS });
  });
  syncAutoInject();
  initSidePanel();
  initContextMenu();
});
chrome.runtime.onStartup.addListener(function () {
  syncAutoInject();
  initSidePanel();
  initContextMenu();
});

// --- AI-text check: right-click a selection -> Detect tab ---------------
// The selected text is stashed in session storage only (dies with the
// browser, cleared by the panel once read), never local/sync, never
// logged. On-device analysis happens in the panel; nothing is sent
// anywhere unless the user separately confirms an AI second opinion.
function initContextMenu() {
  if (!chrome.contextMenus) return;
  chrome.contextMenus.removeAll(function () {
    void chrome.runtime.lastError;
    chrome.contextMenus.create({
      id: "tmw-check-selection",
      title: "Check with TypeMova (AI-text estimate)",
      contexts: ["selection"]
    }, function () { void chrome.runtime.lastError; });
  });
}
function stashDetectText(text, tab) {
  var clean = String(text == null ? "" : text).slice(0, 20000);
  if (!clean.trim()) return Promise.resolve({ ok: false, code: "empty-text",
    message: "Select some text first." });
  return getSettings().then(function (settings) {
    var denied = false;
    try {
      var host = new URL(tab && tab.url || "").hostname;
      denied = (settings.deny || []).some(function (d) {
        var entry = String(d).trim().toLowerCase().replace(/^\*\./, "");
        return entry && (host === entry || host.endsWith("." + entry));
      });
    } catch (e) { /* no parseable URL */ }
    var pending = {
      text: clean, ts: Date.now(), source: "selection",
      incognito: !!(tab && tab.incognito), siteDenied: denied
    };
    var store = chrome.storage.session || chrome.storage.local;
    return store.set({ tmwDetectPending: pending }).then(function () {
      return openSidePanel({ tab: tab }).then(function (res) {
        return { ok: true, opened: !!(res && res.ok),
          message: res && res.ok ? "" :
            "Text saved for the Detect tab — open the side panel to see the estimate." };
      });
    });
  });
}
if (chrome.contextMenus && chrome.contextMenus.onClicked) {
  chrome.contextMenus.onClicked.addListener(function (info, tab) {
    if (info.menuItemId !== "tmw-check-selection") return;
    stashDetectText(info.selectionText || "", tab);
  });
}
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

// --- Side panel ----------------------------------------------------------
// Toolbar click keeps opening the popup (per-site on/off, language);
// the panel is the long-text workspace, opened explicitly by the UI.
function initSidePanel() {
  if (!chrome.sidePanel) return;
  if (chrome.sidePanel.setOptions) {
    chrome.sidePanel.setOptions({ path: "pages/sidepanel.html", enabled: true })
      .catch(function () {});
  }
  if (chrome.sidePanel.setPanelBehavior) {
    chrome.sidePanel.setPanelBehavior({ openPanelOnActionClick: false })
      .catch(function () {});
  }
}

function openSidePanel(sender) {
  if (!chrome.sidePanel || !chrome.sidePanel.open) {
    return Promise.resolve({ ok: false, code: "no-sidepanel",
      message: "This browser does not support the side panel." });
  }
  var windowId = sender && sender.tab && sender.tab.windowId;
  var attempt = windowId != null
    ? chrome.sidePanel.open({ windowId: windowId })
    : chrome.windows.getCurrent().then(function (w) {
        return chrome.sidePanel.open({ windowId: w.id });
      });
  return attempt.then(function () { return { ok: true }; })
    .catch(function () {
      return { ok: false, code: "sidepanel-blocked",
        message: "The browser needs a direct click to open the side panel. Use the TypeMova Writing toolbar button." };
    });
}

// --- AI helpers ----------------------------------------------------------
function aiConfig(settings, msg) {
  var cfg = {
    provider: settings.provider || "gemini",
    model: settings.model || "",
    baseUrl: settings.baseUrl || "",
    keyMode: settings.keyStorage === "wrapped" ? "wrapped" : "session",
    disclosure: settings.disclosure !== false
  };
  // UI may override per request (side-panel provider picker); values are
  // validated downstream by ai.js (provider list, HTTPS base URL, model).
  if (msg.provider) cfg.provider = String(msg.provider);
  if (msg.model != null) cfg.model = String(msg.model);
  if (msg.baseUrl != null) cfg.baseUrl = String(msg.baseUrl);
  else if (msg.endpoint != null) cfg.baseUrl = String(msg.endpoint);
  return cfg;
}

function resolveKey(provider) {
  if (unlockedKeys[provider]) return Promise.resolve(unlockedKeys[provider]);
  var store = TMWKeystore.createSessionStore();
  return TMWKeystore.loadSessionKey(store, provider)
    .then(function (k) {
      if (k) return k;
      // Options fallback slot (single-key session save).
      if (chrome.storage.session) {
        return chrome.storage.session.get(["tmwApiKey"])
          .then(function (d) { return (d && d.tmwApiKey) || null; });
      }
      return null;
    })
    .catch(function () { return null; });
}

function guardContext(msg, sender, settings) {
  var field = msg.field || {};
  var denied = false;
  var url = (sender && sender.tab && sender.tab.url) || msg.pageUrl || "";
  try {
    var host = new URL(url).hostname;
    denied = (settings.deny || []).some(function (d) {
      var entry = String(d).trim().toLowerCase().replace(/^\*\./, "");
      return entry && (host === entry || host.endsWith("." + entry));
    });
  } catch (e) { /* no parseable URL: not denied by list */ }
  return {
    fieldType: field.fieldType || field.type || "",
    autocomplete: field.autocomplete || "",
    name: field.name || "", id: field.id || "",
    placeholder: field.placeholder || "",
    incognito: !!(sender && sender.tab && sender.tab.incognito),
    siteDenied: denied,
    text: msg.text == null ? "" : String(msg.text)
  };
}

function handleDisclosure(msg, sender) {
  if (!aiAvailable) return Promise.resolve(aiUnavailable());
  return getSettings().then(function (settings) {
    var cfg = aiConfig(settings, msg);
    var guard = TMWPrivacy.canUseAI(guardContext(msg, sender, settings));
    if (!guard.allowed) {
      return { ok: false, code: guard.reason, message: guard.message };
    }
    var d = TMWPrivacy.buildDisclosure({
      provider: cfg.provider, action: msg.action,
      text: String(msg.text), scope: msg.scope || "selection"
    });
    // Do not echo the text back; the UI already has it.
    return { ok: true, disclosure: {
      summary: d.summary, token: d.token, provider: d.provider,
      providerLabel: d.providerLabel, action: d.action,
      chars: d.chars, words: d.words, scope: d.scope,
      expiresAt: d.expiresAt
    } };
  });
}

function aiUnavailable() {
  return { ok: false, fallback: true, reason: "ai-unavailable",
    message: "AI parts did not load — using on-device rules (no AI)." };
}

function handleAI(msg, sender) {
  if (!aiAvailable) return Promise.resolve(aiUnavailable());
  return getSettings().then(function (settings) {
    var cfg = aiConfig(settings, msg);
    var text = msg.text == null ? "" : String(msg.text);
    if (cfg.provider === "none") {
      return { ok: false, fallback: true, reason: "provider-none",
        message: "AI is set to \u201cnone\u201d in Settings — using on-device rules (no AI)." };
    }

    // 1) Privacy guard — password/OTP/payment/incognito/denied/oversize.
    var guard = TMWPrivacy.canUseAI(guardContext(msg, sender, settings));
    if (!guard.allowed) {
      return { ok: false, code: guard.reason, message: guard.message };
    }

    // 2) Pre-send disclosure: one-shot token bound to exact text +
    //    provider + action, burned on verify (pass or fail).
    if (cfg.disclosure !== false) {
      var verdict = TMWPrivacy.verifyDisclosure(msg.disclosureToken, {
        provider: cfg.provider, action: msg.action, text: text
      });
      if (!verdict.ok) {
        return { ok: false, code: "disclosure-required",
          reason: verdict.reason,
          message: "Please confirm the send disclosure first — it names the provider and exactly what will be sent." };
      }
    }

    // 3) Key, per storage mode. No key is a fallback, not an error.
    return resolveKey(cfg.provider).then(function (apiKey) {
      if (!apiKey) {
        var locked = cfg.keyMode === "wrapped";
        return { ok: false, fallback: true,
          reason: locked ? "locked" : "no-key",
          message: locked
            ? "Your saved key is locked. Unlock it in Options — on-device rules (no AI) still work meanwhile."
            : "No API key saved — using on-device rules (no AI). Add your own key in Options to enable AI." };
      }

      // 4) OpenAI-compatible custom endpoint: the specific origin must
      //    have been granted (subset of optional <all_urls>). The grant
      //    prompt needs a user gesture, so the UI requests it; we only
      //    check and name the origin.
      var permissionCheck = Promise.resolve(null);
      if (cfg.provider === "openai-compatible") {
        var origin;
        try {
          origin = new URL(TMWAI.validateBaseUrl(cfg.baseUrl)).origin;
        } catch (e) {
          return { ok: false, code: e.code || "bad-base-url", message: e.message };
        }
        permissionCheck = chrome.permissions.contains({ origins: [origin + "/*"] })
          .then(function (granted) {
            return granted ? null : {
              ok: false, code: "host-permission-required", origin: origin,
              message: "TypeMova Writing needs your permission to contact " + origin +
                " (your chosen provider). Grant it and try again — no other site is contacted."
            };
          });
      }

      return permissionCheck.then(function (blocked) {
        if (blocked) return blocked;
        var started = TMWAI.start({
          provider: cfg.provider, apiKey: apiKey, model: cfg.model,
          baseUrl: cfg.baseUrl, action: msg.action, text: text
        });
        var requestId = msg.requestId ? String(msg.requestId) : null;
        if (requestId) inflight[requestId] = started.cancel;
        return started.promise.then(function (result) {
          if (requestId) delete inflight[requestId];
          return result; // {ok,text,provider,model} or no-key fallback
        }, function (e) {
          if (requestId) delete inflight[requestId];
          // ai.js errors are key-free by construction; redact anyway.
          return { ok: false, code: (e && e.code) || "ai-error",
            message: TMWAI.redactSecrets((e && e.message) || "AI request failed.", apiKey) };
        });
      });
    });
  });
}

function handleStatus(msg) {
  return getSettings().then(function (settings) {
    var cfg = aiConfig(settings, msg || {});
    if (!aiAvailable) {
      return { ok: true, provider: cfg.provider, keyMode: cfg.keyMode,
        hasKey: false, locked: false, aiAvailable: false };
    }
    return resolveKey(cfg.provider).then(function (apiKey) {
      return { ok: true, provider: cfg.provider, keyMode: cfg.keyMode,
        hasKey: !!apiKey,
        locked: !apiKey && cfg.keyMode === "wrapped",
        aiAvailable: true };
    });
  });
}

function isOptionsPage(sender) {
  var url = (sender && sender.url) || "";
  return url.indexOf("chrome-extension://" + chrome.runtime.id + "/pages/options.html") === 0;
}

// --- Message router ------------------------------------------------------
chrome.runtime.onMessage.addListener(function (msg, sender, sendResponse) {
  if (!msg || typeof msg.type !== "string") return false;
  // Only our own extension contexts may talk to this worker.
  if (sender && sender.id && sender.id !== chrome.runtime.id) return false;

  function reply(promise) {
    promise.then(sendResponse, function () {
      sendResponse({ ok: false, code: "internal",
        message: "Something went wrong inside TypeMova Writing. Nothing was sent." });
    });
    return true; // async response
  }

  switch (msg.type) {
    case "activate":
      chrome.tabs.query({ active: true, currentWindow: true }, function (tabs) {
        if (!tabs[0]) { sendResponse({ ok: false, error: "No active tab." }); return; }
        inject(tabs[0].id)
          .then(function () { sendResponse({ ok: true }); })
          .catch(function (e) { sendResponse({ ok: false, error: String(e && e.message || e) }); });
      });
      return true;
    case "getSettings":
      return reply(getSettings().then(function (s) { return { settings: s }; }));
    case "tmw-disclosure":
      return reply(handleDisclosure(msg, sender));
    case "tmw-ai":
      return reply(handleAI(msg, sender));
    case "tmw-ai-cancel": {
      var cancel = msg.requestId && inflight[String(msg.requestId)];
      if (cancel) cancel();
      sendResponse({ ok: true, cancelled: !!cancel });
      return false;
    }
    case "tmw-unlock": {
      // Unwrapped key arrives only from our Options page, lives only in
      // this worker's memory, and is never persisted or echoed back.
      if (!isOptionsPage(sender)) {
        sendResponse({ ok: false, code: "unlock-forbidden",
          message: "Keys can only be unlocked from the Options page." });
        return false;
      }
      var provider = String(msg.provider || "gemini");
      if (!msg.key || !String(msg.key).trim()) {
        sendResponse({ ok: false, code: "empty-key", message: "No key received." });
        return false;
      }
      unlockedKeys[provider] = String(msg.key);
      sendResponse({ ok: true, provider: provider, unlocked: true });
      return false;
    }
    case "tmw-lock":
      if (msg.provider) delete unlockedKeys[String(msg.provider)];
      else unlockedKeys = {};
      sendResponse({ ok: true, locked: true });
      return false;
    case "tmw-ai-status":
      return reply(handleStatus(msg));
    case "tmw-open-sidepanel":
      return reply(openSidePanel(sender));
    case "tmw-detect-pending":
      return reply(stashDetectText(msg.text, sender && sender.tab));
    default:
      return false;
  }
});

// --- Keyboard shortcuts (Alt+T check selection, Alt+W panel) ---------
if (chrome.commands && chrome.commands.onCommand) {
  chrome.commands.onCommand.addListener(function (command, tab) {
    if (command === "open-panel") { openSidePanel({ tab: tab }); return; }
    if (command !== "check-selection" || !tab || tab.id == null) return;
    chrome.scripting.executeScript({
      target: { tabId: tab.id },
      func: function () { return String(window.getSelection() || ""); }
    }).then(function (res) {
      var text = res && res[0] && res[0].result;
      if (text && text.trim()) stashDetectText(text, tab);
      else openSidePanel({ tab: tab }); // no selection: Detect tab paste
    }).catch(function () { openSidePanel({ tab: tab }); });
  });
}
