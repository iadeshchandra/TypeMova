"use strict";
// TypeMova Writing E2 side panel — editor, tone/actions, disclosure,
// diff preview, apply-to-page + copy, local-only history.
// AI goes through the background contract {type:'tmw-ai',action,text,
// disclosureToken} -> {ok,result,error,fallback}; TMWPrivacy is consulted
// when present, with a local secret scan as the floor. All user/AI text
// is rendered with textContent only.
var $ = function (id) { return document.getElementById(id); };
var settings = { disclosure: true, provider: "gemini", tone: "friendly", language: "bangla" };
var ACTIONS = [
  { id: "fix", label: "Fix" }, { id: "formal", label: "Formal" },
  { id: "friendly", label: "Friendly" }, { id: "short", label: "Short" },
  { id: "confident", label: "Confident" }, { id: "synonyms", label: "Synonyms" },
  { id: "translate-bn", label: "→ বাংলা" }, { id: "translate-hi", label: "→ हिन्दी" },
  { id: "translate-en", label: "→ English" }
];
var MAX_AI_CHARS = 8000, HISTORY_CAP = 50;
var pending = null;      // {action, text} awaiting disclosure consent
var lastResult = null;   // {action, before, after}
var requestSeq = 0;

function providerName() {
  var names = { gemini: "Google Gemini", groq: "Groq", openai: "OpenAI",
    "openai-compatible": "your OpenAI-compatible endpoint", none: "none" };
  return names[settings.provider] || settings.provider || "your chosen provider";
}
function setStatus(msg, warn) {
  $("status").textContent = msg;
  $("status").className = warn ? "status warn" : "status";
}

// --- Privacy guard (TMWPrivacy if present + local floor scan) ---
function privacyBlock(text) {
  if (typeof TMWPrivacy !== "undefined" && TMWPrivacy) {
    var fn = TMWPrivacy.check || TMWPrivacy.guard || TMWPrivacy.scan;
    if (typeof fn === "function") {
      try {
        var v = fn.call(TMWPrivacy, text);
        if (v === false) return "Blocked by the privacy guard. Nothing was sent.";
        if (v && v.ok === false) return v.reason || v.error || "Blocked by the privacy guard. Nothing was sent.";
        if (v && v.blocked) return v.reason || "Blocked by the privacy guard. Nothing was sent.";
      } catch (e) { /* fall through to local scan */ }
    }
  }
  if (!text.trim()) return "Nothing to send — write or paste some text first.";
  if (text.length > MAX_AI_CHARS)
    return "That is " + text.length + " characters — over the " + MAX_AI_CHARS +
      " limit for one AI request. Shorten it or split it.";
  if (/-----BEGIN [A-Z ]*PRIVATE KEY-----/.test(text))
    return "Blocked: this looks like a private key. It will not be sent.";
  if (/\b(sk-[A-Za-z0-9_-]{16,}|ghp_[A-Za-z0-9]{20,}|AIza[A-Za-z0-9_-]{20,}|AKIA[A-Z0-9]{16})\b/.test(text))
    return "Blocked: this looks like an API key or access token. It will not be sent.";
  if (/\b(?:password|passwd|otp|one[- ]?time code|cvv)\s*[:=]\s*\S+/i.test(text))
    return "Blocked: this looks like it contains a password or one-time code. It will not be sent.";
  var m = text.replace(/[ -]/g, "").match(/\b\d{13,19}\b/);
  if (m && luhn(m[0]))
    return "Blocked: this looks like a payment card number. It will not be sent.";
  return null;
}
function luhn(num) {
  var sum = 0, dbl = false;
  for (var i = num.length - 1; i >= 0; i--) {
    var d = num.charCodeAt(i) - 48;
    if (dbl) { d *= 2; if (d > 9) d -= 9; }
    sum += d; dbl = !dbl;
  }
  return sum % 10 === 0;
}

// --- Diff preview (word-level LCS, capped) ---
function renderDiff(before, after) {
  var box = $("diff");
  box.textContent = "";
  var a = before.split(/(\s+)/), b = after.split(/(\s+)/);
  if (a.length > 400 || b.length > 400) { box.textContent = after; return; }
  var dp = [], i, j;
  for (i = 0; i <= a.length; i++) dp.push(new Array(b.length + 1).fill(0));
  for (i = a.length - 1; i >= 0; i--)
    for (j = b.length - 1; j >= 0; j--)
      dp[i][j] = a[i] === b[j] ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
  function span(cls, text) {
    var s = document.createElement("span");
    s.className = cls; s.textContent = text;
    box.appendChild(s);
  }
  i = 0; j = 0;
  while (i < a.length && j < b.length) {
    if (a[i] === b[j]) { box.appendChild(document.createTextNode(a[i])); i++; j++; }
    else if (dp[i + 1][j] >= dp[i][j + 1]) span("del", a[i++]);
    else span("add", b[j++]);
  }
  while (i < a.length) span("del", a[i++]);
  while (j < b.length) span("add", b[j++]);
}

function rulesFix(text) {
  var R = window.TypeMovaRules;
  if (!R) return text;
  var found = R.check(text), out = text;
  for (var i = found.length - 1; i >= 0; i--)
    out = out.slice(0, found[i].start) + found[i].suggestion + out.slice(found[i].end);
  return out;
}

function showResult(action, before, after, sourceLabel) {
  lastResult = { action: action, before: before, after: after };
  $("resultTag").textContent = "Preview · " + sourceLabel;
  renderDiff(before, after);
  $("resultCard").hidden = false;
  $("resultStatus").textContent = after === before
    ? "No change suggested — your text already reads well."
    : "Green is new, struck-through is removed. Nothing is applied until you choose.";
  $("applyToPage").disabled = after === before;
  addHistory(action, before, after);
}
function showRulesFallback(action, text, why) {
  if (action.id !== "fix") {
    setStatus(why + " “" + action.label + "” needs your AI key (Settings). " +
      "On-device rules can still Fix spelling and grammar.", true);
    return;
  }
  showResult(action, text, rulesFix(text), "On-device rules (no AI)");
  setStatus("On-device rules (no AI) — " + why);
}

function startAction(action) {
  var text = $("editor").value;
  var blocked = privacyBlock(text);
  if (blocked) { setStatus(blocked, true); return; }
  if (settings.provider === "none") {
    showRulesFallback(action, text, "AI is set to “none” in Settings.");
    return;
  }
  if (settings.disclosure === false) { sendAI(action, text, ""); return; }
  // Background mints the one-shot token bound to this exact text.
  chrome.runtime.sendMessage(
    { type: "tmw-disclosure", action: action.id, text: text, scope: "field" },
    function (res) {
      if (chrome.runtime.lastError || !res || !res.ok || !res.disclosure) {
        if (res && res.fallback) { showRulesFallback(action, text, res.message || "AI is unavailable."); return; }
        setStatus((res && (res.message || res.error)) ||
          "The privacy check could not run, so nothing was sent.", true);
        return;
      }
      pending = { action: action, text: text, token: res.disclosure.token };
      $("disclosureText").textContent = (res.disclosure.summary || "") +
        " Action: " + action.label + " · scope: side-panel editor text. " +
        "TypeMova has no server and keeps no copy.";
      $("disclosureExact").textContent = text;
      $("disclosureCard").hidden = false;
      $("sendOnce").focus();
    });
}

function sendAI(action, text, disclosureToken) {
  var mySeq = ++requestSeq;
  $("disclosureCard").hidden = true;
  setStatus("Asking " + providerName() + "… (" + action.label + ") — ");
  var cancel = document.createElement("button");
  cancel.type = "button";
  cancel.textContent = "Cancel request";
  cancel.addEventListener("click", function () {
    requestSeq++;
    try {
      chrome.runtime.sendMessage({ type: "tmw-ai-cancel", requestId: String(mySeq) },
        function () { void chrome.runtime.lastError; });
    } catch (e) {}
    setStatus("Cancelled — the answer will be discarded.");
  });
  $("status").appendChild(cancel);
  chrome.runtime.sendMessage(
    { type: "tmw-ai", requestId: String(mySeq), action: action.id, text: text,
      disclosureToken: disclosureToken },
    function (res) {
      if (mySeq !== requestSeq) return; // cancelled or superseded
      if (chrome.runtime.lastError || !res) {
        setStatus("AI did not answer: " +
          ((chrome.runtime.lastError || {}).message || "no response") +
          ". Your text was not changed.", true);
        return;
      }
      var resultText = res.result || res.text;
      if (res.ok && typeof resultText === "string" && resultText.trim()) {
        setStatus("");
        showResult(action, text, resultText,
          res.fallback ? "On-device rules (no AI)" : providerName() + " · your key");
      } else if (res.fallback) {
        showRulesFallback(action, text, res.message || res.error || "No AI key is set up yet.");
      } else {
        setStatus("AI did not answer: " + (res.message || res.error || "empty result") +
          ". Your text was not changed.", true);
      }
    });
}

// --- History (local only, capped, erasable) ---
function addHistory(action, before, after) {
  chrome.storage.local.get(["tmwHistory"], function (d) {
    var list = (d && d.tmwHistory) || [];
    list.unshift({ ts: Date.now(), action: action.id, label: action.label, before: before, after: after });
    chrome.storage.local.set({ tmwHistory: list.slice(0, HISTORY_CAP) }, renderHistory);
  });
}
function renderHistory() {
  chrome.storage.local.get(["tmwHistory"], function (d) {
    var list = (d && d.tmwHistory) || [];
    var ul = $("history");
    ul.textContent = "";
    $("historyEmpty").hidden = list.length > 0;
    list.forEach(function (item) {
      var li = document.createElement("li");
      var when = document.createElement("div");
      when.className = "when";
      when.textContent = (item.label || item.action) + " · " + new Date(item.ts).toLocaleString();
      var text = document.createElement("div");
      text.className = "text";
      text.textContent = item.after;
      var load = document.createElement("button");
      load.type = "button";
      load.className = "ghost";
      load.textContent = "Load into editor";
      load.addEventListener("click", function () {
        $("editor").value = item.after;
        updateCount();
        $("editor").focus();
      });
      li.appendChild(when); li.appendChild(text); li.appendChild(load);
      ul.appendChild(li);
    });
  });
}

// --- Wiring ---
ACTIONS.forEach(function (a) {
  var b = document.createElement("button");
  b.type = "button";
  b.textContent = a.label;
  b.dataset.action = a.id;
  b.addEventListener("click", function () { startAction(a); });
  $("actions").appendChild(b);
});
function markTone() {
  Array.prototype.forEach.call($("actions").children, function (b) {
    b.setAttribute("aria-pressed", b.dataset.action === settings.tone ? "true" : "false");
  });
}
function updateCount() {
  $("charCount").textContent = $("editor").value.length + " characters";
}
$("editor").addEventListener("input", updateCount);
$("clearEditor").addEventListener("click", function () {
  $("editor").value = ""; updateCount(); $("editor").focus();
});
$("tone").addEventListener("change", function (ev) {
  settings.tone = ev.target.value;
  markTone();
  chrome.storage.local.get(["settings"], function (d) {
    var s = Object.assign({}, d.settings || {}, { tone: settings.tone });
    chrome.storage.local.set({ settings: s });
  });
});
$("sendOnce").addEventListener("click", function () {
  if (!pending) return;
  var p = pending; pending = null;
  sendAI(p.action, p.text, p.token);
});
$("cancelDisclosure").addEventListener("click", function () {
  pending = null;
  $("disclosureCard").hidden = true;
  setStatus("Not sent.");
});
$("dismissResult").addEventListener("click", function () {
  lastResult = null;
  $("resultCard").hidden = true;
});
$("useInEditor").addEventListener("click", function () {
  if (!lastResult) return;
  $("editor").value = lastResult.after;
  updateCount();
  $("resultStatus").textContent = "Result is in the editor.";
});
$("copyResult").addEventListener("click", function () {
  if (!lastResult) return;
  var done = function () { $("resultStatus").textContent = "Copied."; };
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(lastResult.after).then(done, function () {
      $("resultStatus").textContent = "Copy was blocked — select the preview text manually.";
    });
  } else {
    $("resultStatus").textContent = "Copy is unavailable here — select the preview text manually.";
  }
});
function activeTab(cb) {
  chrome.tabs.query({ active: true, currentWindow: true }, function (tabs) {
    cb(tabs && tabs[0] ? tabs[0].id : null);
  });
}
$("applyToPage").addEventListener("click", function () {
  if (!lastResult) return;
  activeTab(function (tabId) {
    if (tabId == null) { $("resultStatus").textContent = "No active tab."; return; }
    chrome.tabs.sendMessage(tabId, { type: "tmw-apply", text: lastResult.after }, function (res) {
      if (chrome.runtime.lastError || !res || !res.ok) {
        $("resultStatus").textContent = (res && res.error) ||
          "Could not apply — activate TypeMova on the tab and click into the target field first.";
        return;
      }
      $("resultStatus").textContent = "Applied to the " + (res.scope || "field") + " on the page.";
    });
  });
});
$("fromPage").addEventListener("click", function () {
  activeTab(function (tabId) {
    if (tabId == null) { setStatus("No active tab.", true); return; }
    chrome.tabs.sendMessage(tabId, { type: "tmw-get-selection" }, function (res) {
      if (chrome.runtime.lastError || !res || !res.ok) {
        setStatus((res && res.error) ||
          "Could not read the page — activate TypeMova on the tab and click into a field first.", true);
        return;
      }
      $("editor").value = res.text;
      updateCount();
      setStatus("Loaded the " + (res.scope || "text") + " from the page (" + res.text.length + " chars).");
    });
  });
});
$("eraseHistory").addEventListener("click", function () {
  chrome.storage.local.remove(["tmwHistory"], function () {
    renderHistory();
    setStatus("History erased.");
  });
});

chrome.storage.local.get(["settings"], function (d) {
  if (d.settings) settings = Object.assign(settings, d.settings);
  $("tone").value = settings.tone || "friendly";
  markTone();
  updateCount();
  renderHistory();
});
chrome.storage.onChanged.addListener(function (changes) {
  if (changes.settings) {
    settings = Object.assign(settings, changes.settings.newValue || {});
    $("tone").value = settings.tone || "friendly";
    markTone();
  }
  if (changes.tmwHistory) renderHistory();
});

// --- Detect tab: AI-text estimate (on-device + optional BYOK opinion) ---
var detectResult = null, detectModelVerdict = null;
var detectPendingAI = null; // {text, token} awaiting disclosure consent
var detectContext = { incognito: false, siteDenied: false };

function showTab(which) {
  var detect = which === "detect";
  $("writeTab").hidden = detect;
  $("detectTab").hidden = !detect;
  $("tabWrite").setAttribute("aria-selected", detect ? "false" : "true");
  $("tabDetect").setAttribute("aria-selected", detect ? "true" : "false");
  if (detect) $("detectText").focus();
}
$("tabWrite").addEventListener("click", function () { showTab("write"); });
$("tabDetect").addEventListener("click", function () { showTab("detect"); });

function detectWordCount() {
  var n = TMWDetect.words($("detectText").value).length;
  $("detectCount").textContent = n + " words" +
    (n < TMWDetect.MIN_WORDS ? " — under the " + TMWDetect.MIN_WORDS +
      "-word minimum for a meaningful estimate" : "");
  return n;
}
$("detectText").addEventListener("input", detectWordCount);

function renderDetectResult(r) {
  detectResult = r;
  $("detectResultCard").hidden = false;
  $("detectGaugeFill").style.width = (r.ok ? r.score : 0) + "%";
  $("detectBand").textContent = r.ok
    ? r.score + "/100 AI-leaning — " + r.band + " (confidence: " + r.confidence +
      ", " + r.words + " words, " + r.sentences + " sentences, " + r.language + ")"
    : r.band + " — " + r.words + " words";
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
}
function runDetect() {
  var text = $("detectText").value;
  if (!text.trim()) {
    $("detectStatus").textContent = "Paste some text first (100+ words works best).";
    return null;
  }
  var r = TMWDetect.analyze(text);
  renderDetectResult(r);
  $("detectStatus").textContent = "Checked on-device. Nothing was sent.";
  return r;
}
$("detectRun").addEventListener("click", runDetect);
$("detectClear").addEventListener("click", function () {
  $("detectText").value = "";
  detectResult = null; detectModelVerdict = null;
  $("detectResultCard").hidden = true;
  $("detectModelResult").hidden = true;
  detectWordCount();
  $("detectText").focus();
});
$("detectCopy").addEventListener("click", function () {
  if (!detectResult) return;
  var report = TMWDetect.buildReport(detectResult, detectModelVerdict);
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(report).then(
      function () { $("detectStatus").textContent = "Report copied (disclaimer included)."; },
      function () { $("detectStatus").textContent = "Copy was blocked by the browser."; });
  } else {
    $("detectStatus").textContent = "Copy is unavailable here.";
  }
});
$("detectFromPage").addEventListener("click", function () {
  activeTab(function (tabId) {
    if (tabId == null) { $("detectStatus").textContent = "No active tab."; return; }
    chrome.tabs.sendMessage(tabId, { type: "tmw-get-any-selection" }, function (res) {
      if (chrome.runtime.lastError || !res || !res.ok) {
        $("detectStatus").textContent = (res && res.error) ||
          "Could not read the page — activate TypeMova on the tab and select text first. " +
          "Or right-click a selection and choose “Check with TypeMova”.";
        return;
      }
      $("detectText").value = res.text;
      detectContext = { incognito: false, siteDenied: false };
      detectWordCount();
      runDetect();
    });
  });
});

// AI second opinion: same guard + disclosure + one-shot token as Write.
function setDetectAIStatus(msg, warn) {
  $("detectAIStatus").textContent = msg;
  $("detectAIStatus").className = warn ? "status warn" : "status";
}
$("detectAI").addEventListener("click", function () {
  var text = $("detectText").value;
  if (detectContext.incognito) {
    setDetectAIStatus("AI is off in incognito windows. The on-device estimate still works.", true);
    return;
  }
  if (detectContext.siteDenied) {
    setDetectAIStatus("You turned TypeMova Writing off for that site, so nothing is sent.", true);
    return;
  }
  var blocked = privacyBlock(text);
  if (blocked) { setDetectAIStatus(blocked, true); return; }
  if (settings.provider === "none") {
    setDetectAIStatus("AI is set to “none” in Settings — the on-device estimate above is what we have.", true);
    return;
  }
  if (!detectResult) runDetect();
  if (settings.disclosure === false) { sendDetectAI(text, ""); return; }
  chrome.runtime.sendMessage(
    { type: "tmw-disclosure", action: "detect", text: text, scope: "selection" },
    function (res) {
      if (chrome.runtime.lastError || !res || !res.ok || !res.disclosure) {
        setDetectAIStatus((res && (res.message || res.error)) ||
          "The privacy check could not run, so nothing was sent.", true);
        return;
      }
      detectPendingAI = { text: text, token: res.disclosure.token };
      $("detectDisclosureText").textContent = (res.disclosure.summary || "") +
        " Action: AI-text second opinion (model opinion, not proof). " +
        "TypeMova has no server and keeps no copy.";
      $("detectDisclosureExact").textContent = text;
      $("detectDisclosure").hidden = false;
      $("detectSendOnce").focus();
    });
});
$("detectCancelDisclosure").addEventListener("click", function () {
  detectPendingAI = null;
  $("detectDisclosure").hidden = true;
  setDetectAIStatus("Not sent.");
});
$("detectSendOnce").addEventListener("click", function () {
  if (!detectPendingAI) return;
  var p = detectPendingAI; detectPendingAI = null;
  sendDetectAI(p.text, p.token);
});
function sendDetectAI(text, disclosureToken) {
  $("detectDisclosure").hidden = true;
  setDetectAIStatus("Asking " + providerName() + " for a second opinion…");
  chrome.runtime.sendMessage(
    { type: "tmw-ai", action: "detect", text: text, disclosureToken: disclosureToken },
    function (res) {
      if (chrome.runtime.lastError || !res) {
        setDetectAIStatus("AI did not answer. The on-device estimate still stands.", true);
        return;
      }
      if (res.fallback) {
        setDetectAIStatus((res.message || "No AI key is set up yet.") +
          " The on-device estimate above is what we have.", true);
        return;
      }
      if (!res.ok || typeof res.text !== "string") {
        setDetectAIStatus("AI did not answer: " + (res.message || res.error || "empty result") +
          ". The on-device estimate still stands.", true);
        return;
      }
      var verdict = TMWDetect.parseModelVerdict(res.text);
      if (!verdict.ok) { setDetectAIStatus(verdict.message, true); return; }
      detectModelVerdict = verdict;
      $("detectModelResult").hidden = false;
      $("detectModelGaugeFill").style.width = verdict.score + "%";
      $("detectModelBand").textContent = verdict.score + "/100 AI-leaning — " +
        verdict.band + " · " + verdict.label + " (" + providerName() + ", your key)";
      var ul = $("detectModelReasons");
      ul.textContent = "";
      verdict.reasons.forEach(function (reason) {
        var li = document.createElement("li");
        li.textContent = reason;
        ul.appendChild(li);
      });
      $("detectModelDisclaimer").textContent = verdict.disclaimer;
      setDetectAIStatus("");
    });
}

// Right-click / popup hand-off: pending text in session storage only,
// read once, cleared immediately, auto-checked on-device.
function consumeDetectPending(pending) {
  if (!pending || !pending.text) return;
  detectContext = {
    incognito: !!pending.incognito, siteDenied: !!pending.siteDenied
  };
  $("detectText").value = pending.text;
  detectWordCount();
  showTab("detect");
  runDetect();
}
function readDetectPending() {
  var store = chrome.storage.session || chrome.storage.local;
  store.get(["tmwDetectPending"], function (d) {
    if (d && d.tmwDetectPending) {
      store.remove(["tmwDetectPending"]);
      consumeDetectPending(d.tmwDetectPending);
    }
  });
}
readDetectPending();
chrome.storage.onChanged.addListener(function (changes, area) {
  if (changes.tmwDetectPending && changes.tmwDetectPending.newValue) {
    var store = chrome.storage.session || chrome.storage.local;
    store.remove(["tmwDetectPending"]);
    consumeDetectPending(changes.tmwDetectPending.newValue);
  }
});
detectWordCount();
