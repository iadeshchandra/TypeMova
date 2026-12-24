// TypeMova Writing E2 content script — injected on user activation (activeTab)
// or on sites the user granted. E1 rules + phonetic kept; E2 adds the AI
// action bar (via background only), pre-send disclosure, diff preview,
// cancel, rules fallback, privacy guard and learned words.
// Page text never changes until the user clicks Accept on a preview card.
// XSS law: every piece of user/AI text enters the DOM via textContent only.
(function () {
  "use strict";
  if (window.__typemovaWriting) return;
  window.__typemovaWriting = true;
  var R = window.TypeMovaRules;
  if (!R) return;

  var LANGS = ["bangla", "hindi", "assamese", "nepali", "marathi", "urdu",
    "punjabi", "gujarati", "tamil", "telugu", "malayalam", "kannada", "odia"];
  var ACTIONS = [
    { id: "fix", label: "Fix" },
    { id: "formal", label: "Formal" },
    { id: "friendly", label: "Friendly" },
    { id: "short", label: "Short" },
    { id: "confident", label: "Confident" },
    { id: "synonyms", label: "Synonyms" },
    { id: "translate-bn", label: "→ বাংলা" },
    { id: "translate-hi", label: "→ हिन्दी" },
    { id: "translate-en", label: "→ English" }
  ];
  var MAX_AI_CHARS = 8000; // matches TMWAI/TMWPrivacy hard cap

  var settings = { enabled: true, language: "bangla", phonetic: true,
    allow: [], deny: [], disclosure: true, provider: "gemini",
    model: "", baseUrl: "", keyStorage: "session", tone: "friendly" };
  var pack = null, packLang = null, packCache = {};
  var activeEl = null, issues = [], debounce = null;
  var learned = {}; // { <lang>: { <romanLower>: {native, count} } }
  var requestSeq = 0; // bumped to cancel / supersede in-flight AI calls

  // --- Shadow-DOM UI (style isolation both ways). Static markup only. ---
  var host = document.createElement("div");
  host.id = "typemova-writing-root";
  var shadow = host.attachShadow({ mode: "open" });
  shadow.innerHTML =
    "<style>" +
    ":host{all:initial}" +
    ".layer{position:fixed;inset:0;pointer-events:none;z-index:2147483646}" +
    ".u{position:absolute;border-bottom:2px wavy #f0b429;pointer-events:auto;cursor:pointer}" +
    ".card{position:fixed;z-index:2147483647;background:#020617;color:#e6f4ec;" +
    "border:1px solid #34d399;border-radius:14px;padding:14px 16px;width:340px;max-width:calc(100vw - 24px);" +
    "max-height:calc(100vh - 24px);overflow:auto;" +
    "font:14px/1.55 system-ui,sans-serif;box-shadow:0 12px 40px rgba(0,0,0,.55);animation:tmw-in .16s ease-out}" +
    "@keyframes tmw-in{from{opacity:0;transform:translateY(4px)}to{opacity:1}}" +"@media (prefers-reduced-motion:reduce){.card,.chip,.fab{animation:none!important;transition:none!important}}" +".card b{color:#34d399}.card .orig{text-decoration:line-through;opacity:.75}" +
    ".card button{margin:8px 8px 0 0;padding:7px 14px;border-radius:8px;border:1px solid #34d399;" +
    "background:#34d399;color:#020617;font-weight:600;cursor:pointer;min-height:36px;font:inherit}" +
    ".card button.ghost{background:transparent;color:#34d399}" +
    ".card button:disabled{opacity:.45;cursor:default}" +
    ".card button:focus-visible,.chip:focus-visible,.fab:focus-visible{outline:2px solid #f0b429;outline-offset:2px}" +
    ".card .tag{font-size:11px;letter-spacing:.08em;text-transform:uppercase;color:#b7e4cd}" +
    ".bar{display:flex;flex-wrap:wrap;gap:6px;margin-top:10px}" +
    ".bar button{margin:0;padding:6px 10px;min-height:34px;background:transparent;color:#34d399;font-size:13px}" +
    ".bar button:hover{background:#0b2e22}" +
    ".diff{white-space:pre-wrap;word-break:break-word;background:#0b1530;border:1px solid #1c2c52;" +
    "border-radius:8px;padding:8px 10px;margin-top:8px}" +
    ".diff .del{text-decoration:line-through;opacity:.65;color:#f0b429}" +
    ".diff .add{color:#34d399;font-weight:600}" +
    ".exact{white-space:pre-wrap;word-break:break-word;background:#0b1530;border:1px solid #1c2c52;" +
    "border-radius:8px;padding:8px 10px;max-height:160px;overflow:auto;font-size:13px}" +
    ".meta{color:#b7e4cd;font-size:13px;margin-top:6px}" +
    ".warn{color:#f0b429;margin-top:6px}" +
    "details{margin-top:8px}summary{cursor:pointer;color:#34d399}" +
    ".chip{position:fixed;z-index:2147483647;background:#020617;color:#e6f4ec;border:1px solid #34d399;" +
    "border-radius:999px;padding:6px 14px;font:15px system-ui,sans-serif;cursor:pointer;" +
    "box-shadow:0 6px 20px rgba(0,0,0,.45)}" +
    ".chip .learned{color:#f0b429;font-size:12px;font-weight:700}" +
    ".fab{position:fixed;z-index:2147483647;background:#020617;color:#34d399;border:1px solid #34d399;" +
    "border-radius:999px;padding:5px 12px;font:600 13px system-ui,sans-serif;cursor:pointer;" +
    "box-shadow:0 6px 20px rgba(0,0,0,.45)}" +
    "</style><div class='layer' role='presentation'></div>";
  document.documentElement.appendChild(host);
  var layer = shadow.querySelector(".layer");
  var cardEl = null, chipEl = null, fabEl = null;

  function el(tag, cls, text) {
    var n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text != null) n.textContent = text;
    return n;
  }
  function btn(label, cls, onClick) {
    var b = el("button", cls || "", label);
    b.type = "button";
    b.addEventListener("click", onClick);
    return b;
  }

  function loadSettings(cb) {
    chrome.storage.local.get(["settings", "learnedWords"], function (d) {
      if (d && d.settings) settings = Object.assign(settings, d.settings);
      if (d && d.learnedWords) learned = d.learnedWords || {};
      cb && cb();
    });
  }
  // Lazy pack fetch, whitelisted ids only; cached per language.
  function loadPack() {
    var lang = settings.language;
    if (!settings.phonetic || LANGS.indexOf(lang) === -1) { pack = null; packLang = null; return; }
    if (packCache[lang]) { pack = packCache[lang]; packLang = lang; schedule(); return; }
    fetch(chrome.runtime.getURL("packs/" + lang + ".json"))
      .then(function (r) { if (!r.ok) throw new Error("pack " + r.status); return r.json(); })
      .then(function (p) {
        packCache[lang] = p;
        if (settings.language === lang) { pack = p; packLang = lang; schedule(); }
      })
      .catch(function () { if (settings.language === lang) { pack = null; packLang = null; } });
  }

  function isField(node) {
    if (!node || R.isSensitiveField(node)) return false;
    if (node.isContentEditable) return true;
    if (node.tagName === "TEXTAREA") return true;
    if (node.tagName === "INPUT") {
      var t = (node.getAttribute("type") || "text").toLowerCase();
      return ["text", "search", "email", "url", "tel", ""].indexOf(t) !== -1;
    }
    return false;
  }
  function getText(node) { return node.isContentEditable ? (node.innerText || "") : (node.value || ""); }

  // Scope: selection if any, else whole field. Synonyms fall back to caret word.
  function currentScope(actionId) {
    if (!activeEl || !isField(activeEl)) return null;
    var text = getText(activeEl);
    var start = 0, end = text.length, kind = "whole field";
    if (!activeEl.isContentEditable &&
        typeof activeEl.selectionStart === "number" &&
        activeEl.selectionEnd > activeEl.selectionStart) {
      start = activeEl.selectionStart; end = activeEl.selectionEnd; kind = "selected text";
    } else if (activeEl.isContentEditable) {
      var sel = window.getSelection();
      if (sel && !sel.isCollapsed && activeEl.contains(sel.anchorNode)) {
        var picked = sel.toString();
        var idx = text.indexOf(picked);
        if (picked && idx !== -1) { start = idx; end = idx + picked.length; kind = "selected text"; }
      }
    }
    if (actionId === "synonyms" && kind === "whole field") {
      var caret = activeEl.isContentEditable ? text.length : (activeEl.selectionStart || 0);
      var before = text.slice(0, caret).match(/[A-Za-z][A-Za-z'-]*$/);
      var after = text.slice(caret).match(/^[A-Za-z'-]*/);
      if (before) {
        start = caret - before[0].length;
        end = caret + (after ? after[0].length : 0);
        kind = "word at cursor";
      }
    }
    return { start: start, end: end, kind: kind, text: text.slice(start, end) };
  }

  // --- Privacy guard: block obvious secrets before anything is sent. ---
  function privacyBlock(text) {
    if (!text || !text.trim()) return "Nothing to send — type or select some text first.";
    if (text.length > MAX_AI_CHARS)
      return "That is " + text.length + " characters — over the " + MAX_AI_CHARS +
        " limit for one AI request. Select a shorter part.";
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

  // Mirror-div measurement for input/textarea caret/span geometry.
  var mirror = document.createElement("div");
  mirror.setAttribute("aria-hidden", "true");
  function spanRect(node, start, end) {
    if (node.isContentEditable) {
      try {
        var range = document.createRange();
        var tn = firstTextNode(node);
        if (!tn) return null;
        range.setStart(tn, Math.min(start, tn.length));
        range.setEnd(tn, Math.min(end, tn.length));
        var r = range.getBoundingClientRect();
        return r.width || r.height ? r : null;
      } catch (e) { return null; }
    }
    var cs = getComputedStyle(node), rect = node.getBoundingClientRect();
    mirror.style.cssText = "position:fixed;visibility:hidden;white-space:pre-wrap;word-wrap:break-word;" +
      "font:" + cs.font + ";letter-spacing:" + cs.letterSpacing + ";padding:" + cs.padding +
      ";border:" + cs.border + ";box-sizing:" + cs.boxSizing + ";width:" + rect.width + "px;" +
      "left:" + rect.left + "px;top:" + rect.top + "px;line-height:" + cs.lineHeight;
    var text = getText(node);
    mirror.textContent = text.slice(0, start);
    var span = document.createElement("span");
    span.textContent = text.slice(start, end) || " ";
    mirror.appendChild(span);
    document.body.appendChild(mirror);
    var sr = span.getBoundingClientRect();
    mirror.remove();
    var top = sr.top - node.scrollTop, left = sr.left - node.scrollLeft;
    if (top < rect.top - 4 || top > rect.bottom) return null;
    return { left: left, top: top, width: Math.max(sr.width, 6), height: sr.height || parseFloat(cs.lineHeight) || 18 };
  }
  function firstTextNode(node) {
    var w = document.createTreeWalker(node, NodeFilter.SHOW_TEXT);
    return w.nextNode();
  }

  function closeCard() { requestSeq++; if (cardEl) { cardEl.remove(); cardEl = null; } }
  function closeChip() { if (chipEl) { chipEl.remove(); chipEl = null; } }
  function closeFab() { if (fabEl) { fabEl.remove(); fabEl = null; } }

  function render() {
    layer.textContent = ""; closeChip(); closeFab();
    if (!activeEl || !R.siteAllowed(location.hostname, settings)) return;
    if (!document.contains(activeEl)) { activeEl = null; return; }
    var text = getText(activeEl);
    issues = R.check(text);
    issues.forEach(function (iss) {
      var r = spanRect(activeEl, iss.start, iss.end);
      if (!r) return;
      var u = el("div", "u");
      u.style.cssText = "left:" + r.left + "px;top:" + (r.top + r.height - 3) +
        "px;width:" + r.width + "px;height:3px";
      u.title = iss.message;
      u.setAttribute("role", "button");
      u.setAttribute("aria-label", iss.message);
      u.addEventListener("mousedown", function (ev) { ev.preventDefault(); showIssueCard(iss, r); });
      layer.appendChild(u);
    });
    renderPhoneticChip(text);
    renderFab();
  }

  // Small AI trigger near the focused field, so the action bar is reachable
  // even when the rules find nothing.
  function renderFab() {
    if (!activeEl || cardEl) return;
    var r = activeEl.getBoundingClientRect();
    if (!r.width && !r.height) return;
    fabEl = btn("✦ AI", "fab", function () { openActionCard(); });
    fabEl.setAttribute("aria-label", "TypeMova Writing AI actions");
    fabEl.style.left = Math.max(4, Math.min(r.right - 64, innerWidth - 72)) + "px";
    fabEl.style.top = Math.min(r.bottom + 6, innerHeight - 40) + "px";
    fabEl.addEventListener("mousedown", function (ev) { ev.preventDefault(); });
    shadow.appendChild(fabEl);
  }

  // --- Learned words: accept increments; >=3 promotes (priority + badge). ---
  function learnedEntry(roman) {
    var byLang = learned[packLang || settings.language] || {};
    return byLang[roman.toLowerCase()] || null;
  }
  function recordLearned(roman, native) {
    var lang = packLang || settings.language;
    if (!learned[lang]) learned[lang] = {};
    var key = roman.toLowerCase();
    var cur = learned[lang][key] || { native: native, count: 0 };
    cur.native = native;
    cur.count += 1;
    learned[lang][key] = cur;
    chrome.storage.local.set({ learnedWords: learned });
  }

  function renderPhoneticChip(text) {
    if (!activeEl) return;
    var caret = activeEl.isContentEditable ? text.length : (activeEl.selectionStart || 0);
    var m = text.slice(0, caret).match(/([A-Za-z]+)$/);
    if (!m) return;
    // Promoted learned words win over the pack (and over the English guard):
    // the user taught us this word, three accepts in.
    var entry = learnedEntry(m[1]);
    var promoted = !!(entry && entry.count >= 3);
    var hit = promoted ? { roman: m[1], native: entry.native }
      : (pack ? R.phonetic(m[1], pack) : null);
    if (!hit) return;
    var start = caret - m[1].length;
    var r = spanRect(activeEl, start, caret);
    if (!r) return;
    chipEl = document.createElement("button");
    chipEl.type = "button";
    chipEl.className = "chip";
    chipEl.appendChild(document.createTextNode(hit.native + "  ·  " + hit.roman + " — tap to use"));
    if (promoted) chipEl.appendChild(el("span", "learned", "  ★ Learned"));
    chipEl.style.left = Math.min(r.left, innerWidth - 240) + "px";
    chipEl.style.top = (r.top + r.height + 6) + "px";
    chipEl.setAttribute("aria-label", "Replace " + hit.roman + " with " + hit.native +
      (promoted ? " (learned word)" : ""));
    chipEl.addEventListener("mousedown", function (ev) {
      ev.preventDefault();
      applyRange(activeEl, start, caret, hit.native);
      recordLearned(hit.roman, hit.native);
      closeChip();
    });
    shadow.appendChild(chipEl);
  }

  // --- Cards ---
  function placeCard(r) {
    var left = r ? r.left : Math.max(8, innerWidth / 2 - 170);
    var top = r ? r.top + r.height + 8 : 80;
    cardEl.style.left = Math.max(4, Math.min(left, innerWidth - 356)) + "px";
    cardEl.style.top = Math.max(4, Math.min(top, innerHeight - 120)) + "px";
  }
  function newCard(r, label) {
    closeCard(); closeFab();
    cardEl = el("div", "card");
    cardEl.setAttribute("role", "dialog");
    cardEl.setAttribute("aria-label", label || "TypeMova Writing");
    cardEl.appendChild(el("div", "tag", "TypeMova Writing"));
    shadow.appendChild(cardEl);
    placeCard(r || (activeEl && activeEl.getBoundingClientRect()));
    return cardEl;
  }
  function actionBar() {
    var bar = el("div", "bar");
    bar.setAttribute("role", "group");
    bar.setAttribute("aria-label", "AI actions");
    ACTIONS.forEach(function (a) {
      bar.appendChild(btn(a.label, "", function () { startAI(a); }));
    });
    return bar;
  }
  function scopeNote() {
    var s = currentScope();
    if (!s) return "";
    return s.kind === "selected text"
      ? "AI acts on your selected text (" + s.text.length + " chars)."
      : "AI acts on the whole field (" + s.text.length + " chars). Select text to narrow it.";
  }

  function showIssueCard(iss, r) {
    var card = newCard(r, "Writing suggestion");
    card.querySelector(".tag").textContent = "TypeMova Writing · On-device rules";
    card.appendChild(el("div", "", iss.message));
    var prev = el("div");
    prev.appendChild(el("span", "orig", iss.original));
    prev.appendChild(document.createTextNode("  →  "));
    prev.appendChild(el("b", "", iss.suggestion));
    card.appendChild(prev);
    var accept = btn("Accept", "", function () {
      applyRange(activeEl, iss.start, iss.end, iss.suggestion);
      closeCard(); schedule();
    });
    card.appendChild(accept);
    card.appendChild(btn("Dismiss", "ghost", closeCard));
    card.appendChild(el("div", "meta", scopeNote()));
    card.appendChild(actionBar());
    accept.focus();
  }

  function openActionCard() {
    if (!activeEl) return;
    var card = newCard(null, "AI writing actions");
    card.appendChild(el("div", "", "Improve this text with your own AI key — preview first, nothing applies without Accept."));
    card.appendChild(el("div", "meta", scopeNote()));
    card.appendChild(actionBar());
    card.appendChild(btn("Close", "ghost", function () { closeCard(); schedule(); }));
    var first = card.querySelector(".bar button");
    if (first) first.focus();
  }

  // --- AI flow: guard -> disclosure (default ON) -> background -> diff ---
  function providerName() {
    var names = { gemini: "Google Gemini", groq: "Groq", openai: "OpenAI",
      "openai-compatible": "your OpenAI-compatible endpoint", none: "none" };
    return names[settings.provider] || settings.provider || "your chosen provider";
  }
  function startAI(action) {
    var scope = currentScope(action.id);
    if (!scope) { showNotice("Click into a text field first, then choose an action."); return; }
    if (action.id === "synonyms" && scope.kind === "whole field" &&
        scope.text.trim().split(/\s+/).length > 3) {
      showNotice("For synonyms, select one word (or put the cursor in it) first.");
      return;
    }
    var blocked = privacyBlock(scope.text);
    if (blocked) { showNotice(blocked); return; }
    if (settings.provider === "none") {
      showRulesFallback(action, scope, "AI is set to “none” in Settings.");
      return;
    }
    if (settings.disclosure === false) { sendAI(action, scope, ""); return; }
    requestDisclosure(action, scope);
  }

  // The background mints the one-shot disclosure token (bound to exact
  // text + provider + action); we only render it and hand it back.
  function fieldInfo() {
    if (!activeEl) return {};
    return { type: activeEl.getAttribute("type") || (activeEl.isContentEditable ? "contenteditable" : ""),
      autocomplete: activeEl.getAttribute("autocomplete") || "",
      name: activeEl.getAttribute("name") || "", id: activeEl.getAttribute("id") || "",
      placeholder: activeEl.getAttribute("placeholder") || "" };
  }
  function requestDisclosure(action, scope) {
    chrome.runtime.sendMessage(
      { type: "tmw-disclosure", action: action.id, text: scope.text,
        scope: scope.kind === "selected text" ? "selection" : "field",
        field: fieldInfo() },
      function (res) {
        if (chrome.runtime.lastError || !res || !res.ok || !res.disclosure) {
          if (res && res.fallback) { showRulesFallback(action, scope, res.message || "AI is unavailable."); return; }
          showNotice((res && (res.message || res.error)) ||
            "The privacy check could not run, so nothing was sent.");
          return;
        }
        showDisclosure(action, scope, res.disclosure);
      });
  }
  function showDisclosure(action, scope, disclosure) {
    var card = newCard(null, "Before sending to AI");
    card.querySelector(".tag").textContent = "TypeMova Writing · Before anything is sent";
    card.appendChild(el("div", "", disclosure.summary ||
      ("Send once to " + providerName() + " with your own key?")));
    card.appendChild(el("div", "meta",
      "Action: " + action.label + " · " + disclosure.chars + " characters · scope: " +
      scope.kind + " on " + location.hostname +
      ". TypeMova has no server and keeps no copy."));
    var details = document.createElement("details");
    details.appendChild(el("summary", "", "Show the exact text that will be sent"));
    details.appendChild(el("div", "exact", scope.text));
    card.appendChild(details);
    var send = btn("Send once", "", function () { sendAI(action, scope, disclosure.token); });
    card.appendChild(send);
    card.appendChild(btn("Cancel", "ghost", function () { closeCard(); schedule(); }));
    send.focus();
  }

  function sendAI(action, scope, disclosureToken) {
    var mySeq = ++requestSeq;
    var card = newCard(null, "AI working");
    // newCard bumped requestSeq via closeCard; re-take ownership.
    mySeq = ++requestSeq;
    card.appendChild(el("div", "", "Asking " + providerName() + "… (" + action.label + ")"));
    card.appendChild(el("div", "meta", "You can cancel — a cancelled answer is discarded."));
    var cancel = btn("Cancel request", "ghost", function () {
      requestSeq++;
      try {
        chrome.runtime.sendMessage({ type: "tmw-ai-cancel", requestId: String(mySeq) },
          function () { void chrome.runtime.lastError; });
      } catch (e) {}
      closeCard(); schedule();
    });
    card.appendChild(cancel);
    cancel.focus();
    chrome.runtime.sendMessage(
      { type: "tmw-ai", requestId: String(mySeq), action: action.id, text: scope.text,
        disclosureToken: disclosureToken, field: fieldInfo() },
      function (res) {
        if (mySeq !== requestSeq) return; // cancelled or superseded
        if (chrome.runtime.lastError || !res) {
          showAIError(action, scope,
            (chrome.runtime.lastError || {}).message || "No answer from the background worker.");
          return;
        }
        var resultText = res.result || res.text;
        if (res.ok && typeof resultText === "string" && resultText.trim()) {
          showResult(action, scope, resultText,
            res.fallback ? "On-device rules (no AI)" : providerName() + " · your key");
        } else if (res.fallback) {
          showRulesFallback(action, scope, res.message || res.error || "No AI key is set up yet.");
        } else {
          showAIError(action, scope, res.message || res.error || "The provider returned no result.");
        }
      });
  }

  // On-device rules applied to the whole scope, honestly labelled.
  function rulesFix(text) {
    var found = R.check(text), out = text;
    for (var i = found.length - 1; i >= 0; i--)
      out = out.slice(0, found[i].start) + found[i].suggestion + out.slice(found[i].end);
    return out;
  }
  function showRulesFallback(action, scope, why) {
    if (action.id !== "fix") {
      showNotice(why + " “" + action.label + "” needs your AI key (Settings → AI provider). " +
        "On-device rules can still Fix spelling and grammar.");
      if (cardEl) cardEl.appendChild(btn("Fix with on-device rules", "", function () {
        showResult({ id: "fix", label: "Fix" }, scope, rulesFix(scope.text), "On-device rules (no AI)");
      }));
      return;
    }
    showResult(action, scope, rulesFix(scope.text), "On-device rules (no AI) — " + why);
  }
  function showAIError(action, scope, message) {
    var card = newCard(null, "AI problem");
    card.appendChild(el("div", "warn", "AI did not answer: " + message));
    card.appendChild(el("div", "meta", "Your text was not changed."));
    if (action.id === "fix")
      card.appendChild(btn("Use on-device rules instead", "", function () {
        showResult(action, scope, rulesFix(scope.text), "On-device rules (no AI)");
      }));
    card.appendChild(btn("Dismiss", "ghost", function () { closeCard(); schedule(); }));
  }
  function showNotice(message) {
    var card = newCard(null, "TypeMova Writing notice");
    card.appendChild(el("div", "", message));
    card.appendChild(btn("OK", "ghost", function () { closeCard(); schedule(); }));
  }

  // Word-level diff (LCS, capped; plain preview for very long text).
  function diffNode(before, after) {
    var box = el("div", "diff");
    box.setAttribute("aria-label", "Preview of changes");
    var a = before.split(/(\s+)/), b = after.split(/(\s+)/);
    if (a.length > 400 || b.length > 400) { box.textContent = after; return box; }
    var dp = [], i, j;
    for (i = 0; i <= a.length; i++) dp.push(new Array(b.length + 1).fill(0));
    for (i = a.length - 1; i >= 0; i--)
      for (j = b.length - 1; j >= 0; j--)
        dp[i][j] = a[i] === b[j] ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
    i = 0; j = 0;
    while (i < a.length && j < b.length) {
      if (a[i] === b[j]) { box.appendChild(document.createTextNode(a[i])); i++; j++; }
      else if (dp[i + 1][j] >= dp[i][j + 1]) { box.appendChild(el("span", "del", a[i])); i++; }
      else { box.appendChild(el("span", "add", b[j])); j++; }
    }
    while (i < a.length) box.appendChild(el("span", "del", a[i++]));
    while (j < b.length) box.appendChild(el("span", "add", b[j++]));
    return box;
  }

  function showResult(action, scope, result, sourceLabel) {
    var card = newCard(null, "AI result preview");
    card.querySelector(".tag").textContent = "TypeMova Writing · " + sourceLabel;
    if (result === scope.text) {
      card.appendChild(el("div", "", "No change suggested — your text already reads well."));
    } else {
      card.appendChild(el("div", "", action.label + " preview — green is new, struck-through is removed:"));
      card.appendChild(diffNode(scope.text, result));
    }
    var accept = btn("Accept", "", function () {
      // Refuse to apply over text that changed while we waited.
      if (!activeEl || getText(activeEl).slice(scope.start, scope.end) !== scope.text) {
        showNotice("The field changed since this preview, so nothing was applied. Run the action again.");
        return;
      }
      applyRange(activeEl, scope.start, scope.end, result);
      closeCard(); schedule();
    });
    accept.disabled = result === scope.text;
    card.appendChild(accept);
    card.appendChild(btn("Dismiss", "ghost", function () { closeCard(); schedule(); }));
    accept.focus();
  }

  function applyRange(node, start, end, replacement) {
    if (!node) return;
    node.focus();
    if (node.isContentEditable) {
      var tn = firstTextNode(node);
      if (tn) {
        var sel = window.getSelection(), range = document.createRange();
        range.setStart(tn, Math.min(start, tn.length));
        range.setEnd(tn, Math.min(end, tn.length));
        sel.removeAllRanges(); sel.addRange(range);
        document.execCommand("insertText", false, replacement);
      }
    } else {
      var text = node.value;
      var next = text.slice(0, start) + replacement + text.slice(end);
      // Native setter so React/Vue controlled fields notice the change.
      var proto = node.tagName === "TEXTAREA" ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      var setter = Object.getOwnPropertyDescriptor(proto, "value").set;
      setter.call(node, next);
      var caret = start + replacement.length;
      try { node.setSelectionRange(caret, caret); } catch (e) {}
      node.dispatchEvent(new InputEvent("input", { bubbles: true, inputType: "insertText", data: replacement }));
      node.dispatchEvent(new Event("change", { bubbles: true }));
    }
    schedule();
  }

  function schedule() {
    clearTimeout(debounce);
    debounce = setTimeout(render, 300);
  }

  document.addEventListener("focusin", function (ev) {
    if (isField(ev.target)) { activeEl = ev.target; schedule(); }
  }, true);
  document.addEventListener("input", function (ev) {
    if (ev.target === activeEl) schedule();
  }, true);
  document.addEventListener("scroll", schedule, true);
  window.addEventListener("resize", schedule);
  document.addEventListener("mousedown", function (ev) {
    if (!host.contains(ev.target) && ev.target !== activeEl) closeCard();
  }, true);
  document.addEventListener("keydown", function (ev) {
    if (ev.key === "Escape" && cardEl) { closeCard(); schedule(); }
  }, true);

  chrome.storage.onChanged.addListener(function (changes) {
    if (changes.settings) {
      settings = Object.assign(settings, changes.settings.newValue || {});
      loadPack(); schedule();
    }
    if (changes.learnedWords) learned = changes.learnedWords.newValue || {};
  });

  // Messages from popup / side panel / options.
  chrome.runtime.onMessage.addListener(function (msg, sender, sendResponse) {
    if (!msg) return false;
    if (msg.type === "tmw-ai-action") {
      var action = ACTIONS.filter(function (a) { return a.id === msg.action; })[0];
      if (!action) { sendResponse({ ok: false, error: "Unknown action." }); return false; }
      if (!activeEl || !isField(activeEl)) {
        if (isField(document.activeElement)) activeEl = document.activeElement;
        else { sendResponse({ ok: false, error: "Click into a text field on the page first." }); return false; }
      }
      startAI(action);
      sendResponse({ ok: true });
      return false;
    }
    if (msg.type === "tmw-get-any-selection") {
      // For the AI-text check: page selection first, else focused field.
      // Sensitive fields are never read (isField already excludes them).
      var picked = "";
      try { picked = String(window.getSelection() || ""); } catch (e) { picked = ""; }
      if (picked.trim()) {
        sendResponse({ ok: true, text: picked.slice(0, 20000), scope: "selected text" });
        return false;
      }
      if (!activeEl || !isField(activeEl)) {
        if (isField(document.activeElement)) activeEl = document.activeElement;
        else { sendResponse({ ok: false, error: "Select text on the page, or click into a text field first." }); return false; }
      }
      var sc = currentScope();
      sendResponse(sc && sc.text.trim()
        ? { ok: true, text: sc.text.slice(0, 20000), scope: sc.kind }
        : { ok: false, error: "That field is empty — select or type some text first." });
      return false;
    }
    if (msg.type === "tmw-get-selection") {
      var s = currentScope();
      sendResponse(s ? { ok: true, text: s.text, scope: s.kind }
        : { ok: false, error: "No text field is focused on the page." });
      return false;
    }
    if (msg.type === "tmw-apply") {
      if (!activeEl || !isField(activeEl)) {
        if (isField(document.activeElement)) activeEl = document.activeElement;
        else { sendResponse({ ok: false, error: "Click into the target field on the page first." }); return false; }
      }
      var scope = currentScope();
      applyRange(activeEl, scope.start, scope.end, String(msg.text || ""));
      sendResponse({ ok: true, scope: scope.kind });
      return false;
    }
    if (msg.type === "tmw-erase-learned") {
      learned = {};
      chrome.storage.local.remove(["learnedWords"], function () {
        sendResponse({ ok: true });
        schedule();
      });
      return true;
    }
    return false;
  });

  loadSettings(function () {
    if (!R.siteAllowed(location.hostname, settings)) return;
    loadPack();
    if (isField(document.activeElement)) { activeEl = document.activeElement; schedule(); }
  });
})();
