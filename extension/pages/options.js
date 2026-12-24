"use strict";
// TypeMova Writing E2 options. The API key itself is NEVER written to
// settings or chrome.storage.local by this page: it goes to TMWKeystore
// (session or passphrase-wrapped). Fallback without keystore: session
// storage only; wrapped mode refuses rather than storing plaintext.
var $ = function (id) { return document.getElementById(id); };
var settings = { enabled: true, language: "bangla", phonetic: true, allow: [], deny: [],
  disclosure: true, provider: "gemini", model: "", baseUrl: "", keyStorage: "session",
  tone: "friendly" };

function lines(id) {
  return $(id).value.split(/\s+/).map(function (s) {
    return s.trim().toLowerCase().replace(/^https?:\/\//, "").replace(/\/.*$/, "");
  }).filter(Boolean);
}
function keyStorageMode() {
  return $("keyStorageWrapped").checked ? "wrapped" : "session";
}
function syncPassphraseBlock() {
  $("passphraseBlock").hidden = keyStorageMode() !== "wrapped";
}

// --- Key storage via TMWKeystore (sibling module) ---
// session: chrome.storage.session via saveSessionKey (dies with browser).
// wrapped: wrapKey record in chrome.storage.local under
// "tmw:wrapped-key:<provider>"; unlock unwraps here and hands the key to
// the background's memory only ({type:"tmw-unlock"} — passphrase never
// leaves this page). Plaintext is never written to local storage.
function wrappedSlot(provider) { return "tmw:wrapped-key:" + provider; }
function ks() { return (typeof TMWKeystore !== "undefined") ? TMWKeystore : null; }
function localGet(key) {
  return new Promise(function (resolve) {
    chrome.storage.local.get([key], function (d) { resolve(d && d[key]); });
  });
}
function localSet(key, value) {
  return new Promise(function (resolve, reject) {
    var o = {}; o[key] = value;
    chrome.storage.local.set(o, function () {
      if (chrome.runtime.lastError) reject(new Error(chrome.runtime.lastError.message));
      else resolve();
    });
  });
}
function unlockWith(key) {
  return new Promise(function (resolve, reject) {
    chrome.runtime.sendMessage(
      { type: "tmw-unlock", provider: settings.provider, key: key },
      function (res) {
        if (chrome.runtime.lastError || !res || !res.ok)
          reject(new Error((res && res.message) || "Unlock was refused."));
        else resolve();
      });
  });
}
function saveKey(key, mode, passphrase) {
  var store = ks();
  if (!store) return Promise.reject(new Error("Key storage module did not load — key not saved."));
  if (mode === "wrapped") {
    return store.wrapKey(key, passphrase).then(function (record) {
      return localSet(wrappedSlot(settings.provider), record);
    }).then(function () { return unlockWith(key); });
  }
  return store.saveSessionKey(store.createSessionStore(), settings.provider, key);
}
function clearKey() {
  var store = ks();
  var jobs = [new Promise(function (resolve) {
    chrome.storage.local.remove([wrappedSlot(settings.provider)], resolve);
  }), new Promise(function (resolve) {
    chrome.runtime.sendMessage({ type: "tmw-lock", provider: settings.provider },
      function () { void chrome.runtime.lastError; resolve(); });
  })];
  if (store) jobs.push(store.clearSessionKey(store.createSessionStore(), settings.provider));
  if (chrome.storage.session) jobs.push(chrome.storage.session.remove(["tmwApiKey"]));
  return Promise.all(jobs);
}
function refreshKeyState() {
  Promise.all([
    new Promise(function (resolve) {
      chrome.runtime.sendMessage({ type: "tmw-ai-status" }, function (res) {
        resolve(!chrome.runtime.lastError && res ? res : null);
      });
    }),
    localGet(wrappedSlot(settings.provider))
  ]).then(function (vals) {
    var status = vals[0], wrapped = vals[1];
    var has = !!(status && status.hasKey) || !!wrapped;
    $("keyState").textContent = status && status.hasKey
      ? "— key ready for this session (masked)"
      : wrapped ? "— wrapped key saved, locked (masked)"
      : "— no key saved yet";
    $("apiKey").placeholder = has
      ? "•••••••• saved — paste a new key to replace it"
      : "Paste your key — it is never shown again";
  });
}

function refreshCounts() {
  chrome.storage.local.get(["learnedWords", "tmwHistory"], function (d) {
    var learnedCount = 0;
    var learned = (d && d.learnedWords) || {};
    Object.keys(learned).forEach(function (lang) {
      learnedCount += Object.keys(learned[lang] || {}).length;
    });
    var historyCount = ((d && d.tmwHistory) || []).length;
    $("localCounts").textContent = "Stored only in this browser: " + learnedCount +
      " learned word(s), " + historyCount + " history item(s). Erasing is immediate and final.";
  });
}

chrome.storage.local.get(["settings"], function (d) {
  if (d.settings) settings = Object.assign(settings, d.settings);
  $("enabled").checked = settings.enabled;
  $("phonetic").checked = settings.phonetic;
  $("language").value = settings.language;
  $("allow").value = (settings.allow || []).join("\n");
  $("deny").value = (settings.deny || []).join("\n");
  if (settings.provider === "openai") settings.provider = "openai-compatible";
  $("provider").value = settings.provider || "gemini";
  $("model").value = settings.model || "";
  $("baseUrl").value = settings.baseUrl || "";
  $("disclosure").checked = settings.disclosure !== false; // default ON
  $("keyStorageWrapped").checked = settings.keyStorage === "wrapped";
  $("keyStorageSession").checked = settings.keyStorage !== "wrapped";
  syncPassphraseBlock();
  refreshKeyState();
  refreshCounts();
});

$("keyStorageSession").addEventListener("change", syncPassphraseBlock);
$("keyStorageWrapped").addEventListener("change", syncPassphraseBlock);

$("save").addEventListener("click", function () {
  settings.enabled = $("enabled").checked;
  settings.phonetic = $("phonetic").checked;
  settings.language = $("language").value;
  settings.allow = lines("allow");
  settings.deny = lines("deny");
  settings.provider = $("provider").value;
  settings.model = $("model").value.trim();
  settings.baseUrl = $("baseUrl").value.trim();
  settings.disclosure = $("disclosure").checked;
  settings.keyStorage = keyStorageMode();

  if (settings.provider === "openai-compatible" && settings.baseUrl &&
      !/^https:\/\//i.test(settings.baseUrl)) {
    $("status").textContent = "Base URL must start with https:// — your key and text must travel encrypted.";
    $("status").className = "status warn";
    return;
  }

  if (settings.provider === "openai-compatible" && settings.baseUrl) {
    try {
      var origin = new URL(settings.baseUrl).origin;
      chrome.permissions.request({ origins: [origin + "/*"] }, function () {
        void chrome.runtime.lastError;
      });
    } catch (e) { /* base URL validated above */ }
  }

  var key = $("apiKey").value.trim();
  var finish = function (note) {
    chrome.storage.local.set({ settings: settings }, function () {
      $("status").textContent = note;
      $("status").className = "status";
      $("apiKey").value = "";
      $("passphrase").value = "";
      $("passphraseConfirm").value = "";
      refreshKeyState();
    });
  };
  if (!key) { finish("Saved."); return; }

  var passphrase = $("passphrase").value;
  if (settings.keyStorage === "wrapped") {
    if (passphrase.length < 8) {
      $("status").textContent = "Passphrase needs at least 8 characters to wrap the key.";
      $("status").className = "status warn";
      return;
    }
    if (passphrase !== $("passphraseConfirm").value) {
      $("status").textContent = "Passphrases do not match — key not saved.";
      $("status").className = "status warn";
      return;
    }
  }
  saveKey(key, settings.keyStorage, passphrase).then(function () {
    finish(settings.keyStorage === "wrapped"
      ? "Saved. Key is passphrase-wrapped; unlock it once per browser session."
      : "Saved. Key is kept for this browser session only.");
  }, function (e) {
    $("status").textContent = "Settings not saved: " + (e && e.message || e);
    $("status").className = "status warn";
  });
});

$("clearKey").addEventListener("click", function () {
  clearKey().then(function () {
    $("keyStatus").textContent = "Saved key removed. AI actions will use on-device rules until a key is added.";
    refreshKeyState();
  }, function (e) {
    $("keyStatus").textContent = "Could not remove the key: " + (e && e.message || e);
  });
});

$("eraseLearned").addEventListener("click", function () {
  chrome.storage.local.remove(["learnedWords"], function () {
    // Also tell open pages, so their in-memory copy goes too.
    chrome.tabs.query({}, function (tabs) {
      (tabs || []).forEach(function (tab) {
        chrome.tabs.sendMessage(tab.id, { type: "tmw-erase-learned" },
          function () { void chrome.runtime.lastError; });
      });
    });
    $("eraseStatus").textContent = "Learned words erased.";
    refreshCounts();
  });
});
$("eraseHistory").addEventListener("click", function () {
  chrome.storage.local.remove(["tmwHistory"], function () {
    $("eraseStatus").textContent = "History erased.";
    refreshCounts();
  });
});

$("unlockKey").addEventListener("click", function () {
  var store = ks();
  var passphrase = $("passphrase").value;
  if (!store) { $("keyStatus").textContent = "Key storage module did not load."; return; }
  if (!passphrase) {
    $("keyStatus").textContent = "Choose passphrase-wrapped above and type your passphrase, then unlock.";
    return;
  }
  settings.provider = $("provider").value;
  localGet(wrappedSlot(settings.provider)).then(function (record) {
    if (!record) throw new Error("No wrapped key saved for this provider yet — paste a key and Save first.");
    return store.unwrapKey(record, passphrase);
  }).then(function (key) {
    return unlockWith(key);
  }).then(function () {
    $("passphrase").value = "";
    $("keyStatus").textContent = "Unlocked for this browser session. It locks again when the browser closes.";
    refreshKeyState();
  }, function (e) {
    $("keyStatus").textContent = "Unlock failed: " + (e && e.message || e);
  });
});

$("grant").addEventListener("click", function () {
  chrome.permissions.request({ origins: ["<all_urls>"] }, function (granted) {
    $("grantStatus").textContent = granted
      ? "Granted — TypeMova Writing can now start on pages you visit (activate per tab still works)."
      : "Not granted — per-tab activation still works, nothing changes.";
  });
});
