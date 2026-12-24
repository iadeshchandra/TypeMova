"use strict";
// TypeMova Writing E2 popup — AI quick actions go to the active tab's
// content script (which shows disclosure + diff preview in the page).
var $ = function (id) { return document.getElementById(id); };
var settings = { enabled: true, language: "bangla", phonetic: true, allow: [], deny: [],
  disclosure: true, provider: "gemini", model: "", baseUrl: "", keyStorage: "session" };
var host = "", activeTabId = null, activeWindowId = null;

var ACTIONS = [
  { id: "fix", label: "Fix" }, { id: "formal", label: "Formal" },
  { id: "friendly", label: "Friendly" }, { id: "short", label: "Short" },
  { id: "confident", label: "Confident" }, { id: "synonyms", label: "Synonyms" },
  { id: "translate-bn", label: "→ বাংলা" }, { id: "translate-hi", label: "→ हिन्दी" },
  { id: "translate-en", label: "→ English" }
];

function save() { chrome.storage.local.set({ settings: settings }); }
function providerName() {
  var names = { gemini: "Google Gemini", groq: "Groq", openai: "OpenAI",
    "openai-compatible": "OpenAI-compatible endpoint", none: "none (on-device rules only)" };
  return names[settings.provider] || settings.provider || "not set";
}
function render() {
  $("site").textContent = host || "This page cannot be checked (browser page).";
  $("siteEnabled").checked = !!host && settings.deny.indexOf(host) === -1;
  $("language").value = settings.language;
  $("phonetic").checked = settings.phonetic;
  $("providerStatus").textContent = "AI provider: " + providerName() +
    (settings.disclosure === false ? " · disclosure off" : " · disclosure on");
}

ACTIONS.forEach(function (a) {
  var b = document.createElement("button");
  b.type = "button";
  b.textContent = a.label;
  b.setAttribute("aria-label", a.label + " — run on selected or focused text");
  b.addEventListener("click", function () { runAction(a); });
  $("actions").appendChild(b);
});

function sendToTab(msg, cb) {
  if (activeTabId == null) { cb(null, "No active tab."); return; }
  chrome.tabs.sendMessage(activeTabId, msg, function (res) {
    if (chrome.runtime.lastError) { cb(null, chrome.runtime.lastError.message); return; }
    cb(res, null);
  });
}
function runAction(action) {
  $("aiStatus").textContent = "Sending “" + action.label + "” to the page…";
  sendToTab({ type: "tmw-ai-action", action: action.id }, function (res, err) {
    if (res && res.ok) {
      $("aiStatus").textContent = "Check the page — disclosure and preview are there.";
      window.close();
      return;
    }
    if (res && res.error) { $("aiStatus").textContent = res.error; return; }
    // Content script may not be injected yet: activate, then retry once.
    chrome.runtime.sendMessage({ type: "activate" }, function (act) {
      if (!act || !act.ok) {
        $("aiStatus").textContent = "Could not activate here: " +
          ((act && act.error) || err || "unknown error");
        return;
      }
      setTimeout(function () {
        sendToTab({ type: "tmw-ai-action", action: action.id }, function (res2, err2) {
          if (res2 && res2.ok) { window.close(); return; }
          $("aiStatus").textContent = (res2 && res2.error) ||
            "Activated — click into a text field, then try again." + (err2 ? "" : "");
        });
      }, 250);
    });
  });
}

chrome.storage.local.get(["settings"], function (d) {
  if (d.settings) settings = Object.assign(settings, d.settings);
  chrome.tabs.query({ active: true, currentWindow: true }, function (tabs) {
    if (tabs[0]) {
      activeTabId = tabs[0].id;
      activeWindowId = tabs[0].windowId;
      try { host = new URL(tabs[0].url).hostname; } catch (e) { host = ""; }
    }
    render();
  });
});

$("siteEnabled").addEventListener("change", function (ev) {
  if (!host) return;
  if (ev.target.checked) settings.deny = settings.deny.filter(function (h) { return h !== host; });
  else if (settings.deny.indexOf(host) === -1) settings.deny.push(host);
  save();
  $("status").textContent = ev.target.checked ? "Enabled here — tap Activate." : "Disabled on " + host + ".";
});
$("language").addEventListener("change", function (ev) { settings.language = ev.target.value; save(); });
$("phonetic").addEventListener("change", function (ev) { settings.phonetic = ev.target.checked; save(); });
$("activate").addEventListener("click", function () {
  $("status").textContent = "Activating…";
  chrome.runtime.sendMessage({ type: "activate" }, function (res) {
    $("status").textContent = res && res.ok
      ? "Active — click into a text field and type."
      : "Could not activate here: " + ((res && res.error) || "unknown error");
  });
});
$("options").addEventListener("click", function () { chrome.runtime.openOptionsPage(); });
$("sidePanel").addEventListener("click", function () {
  if (chrome.sidePanel && chrome.sidePanel.open && activeWindowId != null) {
    chrome.sidePanel.open({ windowId: activeWindowId }).then(
      function () { window.close(); },
      function (e) { $("aiStatus").textContent = "Side panel could not open: " + e.message; });
  } else {
    $("aiStatus").textContent = "This browser has no side panel for extensions.";
  }
});

// --- AI-text check (on-device estimate; never an accusation) ---
var lastDetectText = "";
function renderDetect(text) {
  lastDetectText = text;
  var r = TMWDetect.analyze(text);
  $("detectResult").hidden = false;
  $("detectGaugeFill").style.width = (r.ok ? r.score : 0) + "%";
  $("detectBand").textContent = r.ok
    ? r.score + "/100 AI-leaning — " + r.band + " (confidence: " + r.confidence +
      ", " + r.words + " words, " + r.language + ")"
    : r.band + " (" + r.words + " words)";
  var ul = $("detectSignals");
  ul.textContent = "";
  r.signals.forEach(function (sig) {
    var li = document.createElement("li");
    li.textContent = sig.label + ": " + Math.round(sig.score * 100) + "/100 — " + sig.detail;
    ul.appendChild(li);
  });
  r.warnings.forEach(function (w) {
    var li = document.createElement("li");
    li.className = "warn";
    li.textContent = w;
    ul.appendChild(li);
  });
  $("detectDisclaimer").textContent = r.disclaimer;
  $("detectStatus").textContent = "";
}
function fetchPageText(cb) {
  sendToTab({ type: "tmw-get-any-selection" }, function (res, err) {
    if (res && res.ok) { cb(res.text, res.scope); return; }
    if (res && res.error) { cb(null, res.error); return; }
    chrome.runtime.sendMessage({ type: "activate" }, function (act) {
      if (!act || !act.ok) {
        cb(null, "Could not activate here: " + ((act && act.error) || err || "unknown error"));
        return;
      }
      setTimeout(function () {
        sendToTab({ type: "tmw-get-any-selection" }, function (res2) {
          if (res2 && res2.ok) cb(res2.text, res2.scope);
          else cb(null, (res2 && res2.error) ||
            "Activated — select text or click into a field, then check again.");
        });
      }, 250);
    });
  });
}
$("detectCheck").addEventListener("click", function () {
  $("detectStatus").textContent = "Reading the selection…";
  fetchPageText(function (text, scopeOrError) {
    if (!text) { $("detectStatus").textContent = scopeOrError; return; }
    renderDetect(text);
    $("detectStatus").textContent = "Checked the " + scopeOrError + " on-device. Nothing was sent.";
  });
});
$("detectOpenPanel").addEventListener("click", function () {
  chrome.runtime.sendMessage(
    { type: "tmw-detect-pending", text: lastDetectText },
    function (res) {
      if (res && res.ok && res.opened) window.close();
      else $("detectStatus").textContent =
        (res && res.message) || "Open the side panel and use the Detect tab.";
    });
});
