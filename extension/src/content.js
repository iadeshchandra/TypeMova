// TypeMova Writing E1 content script — injected on user activation (activeTab)
// or on sites the user granted. Overlay underlines only; page text never
// changes until the user clicks Accept on a preview card.
(function () {
  "use strict";
  if (window.__typemovaWriting) return;
  window.__typemovaWriting = true;
  var R = window.TypeMovaRules;
  if (!R) return;

  var settings = { enabled: true, language: "bangla", phonetic: true, allow: [], deny: [] };
  var pack = null, activeEl = null, issues = [], debounce = null;

  // --- Shadow-DOM UI (style isolation both ways) ---
  var host = document.createElement("div");
  host.id = "typemova-writing-root";
  var shadow = host.attachShadow({ mode: "open" });
  shadow.innerHTML =
    "<style>" +
    ":host{all:initial}" +
    ".layer{position:fixed;inset:0;pointer-events:none;z-index:2147483646}" +
    ".u{position:absolute;border-bottom:2px wavy #f0b429;pointer-events:auto;cursor:pointer}" +
    ".u.ph{border-bottom:2px dotted #34d399}" +
    ".card{position:fixed;z-index:2147483647;background:#020617;color:#e6f4ec;" +
    "border:1px solid #34d399;border-radius:12px;padding:12px 14px;max-width:320px;" +
    "font:14px/1.45 system-ui,sans-serif;box-shadow:0 8px 30px rgba(0,0,0,.5)}" +
    ".card b{color:#34d399}.card .orig{text-decoration:line-through;opacity:.75}" +
    ".card button{margin:8px 8px 0 0;padding:7px 14px;border-radius:8px;border:1px solid #34d399;" +
    "background:#34d399;color:#020617;font-weight:600;cursor:pointer;min-height:36px}" +
    ".card button.ghost{background:transparent;color:#34d399}" +
    ".card .tag{font-size:11px;letter-spacing:.08em;text-transform:uppercase;color:#9fd8bd}" +
    ".chip{position:fixed;z-index:2147483647;background:#020617;color:#e6f4ec;border:1px solid #34d399;" +
    "border-radius:999px;padding:6px 14px;font:15px system-ui,sans-serif;cursor:pointer;" +
    "box-shadow:0 6px 20px rgba(0,0,0,.45)} .chip b{color:#34d399}" +
    "</style><div class='layer' role='presentation'></div>";
  document.documentElement.appendChild(host);
  var layer = shadow.querySelector(".layer");
  var cardEl = null, chipEl = null;

  function loadSettings(cb) {
    chrome.storage.local.get(["settings"], function (d) {
      if (d && d.settings) settings = Object.assign(settings, d.settings);
      cb && cb();
    });
  }
  function loadPack() {
    if (!settings.phonetic || settings.language === "off") { pack = null; return; }
    fetch(chrome.runtime.getURL("packs/" + settings.language + ".json"))
      .then(function (r) { return r.json(); })
      .then(function (p) { pack = p; schedule(); })
      .catch(function () { pack = null; });
  }

  function isField(el) {
    if (!el || R.isSensitiveField(el)) return false;
    if (el.isContentEditable) return true;
    if (el.tagName === "TEXTAREA") return true;
    if (el.tagName === "INPUT") {
      var t = (el.getAttribute("type") || "text").toLowerCase();
      return ["text", "search", "email", "url", "tel", ""].indexOf(t) !== -1;
    }
    return false;
  }
  function getText(el) { return el.isContentEditable ? (el.innerText || "") : (el.value || ""); }

  // Mirror-div measurement for input/textarea caret/span geometry.
  var mirror = document.createElement("div");
  mirror.setAttribute("aria-hidden", "true");
  function spanRect(el, start, end) {
    if (el.isContentEditable) {
      var sel = window.getSelection();
      try {
        var range = document.createRange();
        var node = firstTextNode(el);
        if (!node) return null;
        range.setStart(node, Math.min(start, node.length));
        range.setEnd(node, Math.min(end, node.length));
        var r = range.getBoundingClientRect();
        return r.width || r.height ? r : null;
      } catch (e) { return null; }
    }
    var cs = getComputedStyle(el), rect = el.getBoundingClientRect();
    mirror.style.cssText = "position:fixed;visibility:hidden;white-space:pre-wrap;word-wrap:break-word;" +
      "font:" + cs.font + ";letter-spacing:" + cs.letterSpacing + ";padding:" + cs.padding +
      ";border:" + cs.border + ";box-sizing:" + cs.boxSizing + ";width:" + rect.width + "px;" +
      "left:" + rect.left + "px;top:" + rect.top + "px;line-height:" + cs.lineHeight;
    var text = getText(el);
    mirror.textContent = text.slice(0, start);
    var span = document.createElement("span");
    span.textContent = text.slice(start, end) || " ";
    mirror.appendChild(span);
    document.body.appendChild(mirror);
    var sr = span.getBoundingClientRect();
    mirror.remove();
    var top = sr.top - el.scrollTop, left = sr.left - el.scrollLeft;
    if (top < rect.top - 4 || top > rect.bottom) return null;
    return { left: left, top: top, width: Math.max(sr.width, 6), height: sr.height || parseFloat(cs.lineHeight) || 18 };
  }
  function firstTextNode(el) {
    var w = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
    return w.nextNode();
  }

  function clearUI() { layer.innerHTML = ""; closeCard(); closeChip(); }
  function closeCard() { if (cardEl) { cardEl.remove(); cardEl = null; } }
  function closeChip() { if (chipEl) { chipEl.remove(); chipEl = null; } }

  function render() {
    layer.innerHTML = ""; closeChip();
    if (!activeEl || !R.siteAllowed(location.hostname, settings)) return;
    var text = getText(activeEl);
    issues = R.check(text);
    issues.forEach(function (iss) {
      var r = spanRect(activeEl, iss.start, iss.end);
      if (!r) return;
      var u = document.createElement("div");
      u.className = "u";
      u.style.cssText = "left:" + r.left + "px;top:" + (r.top + r.height - 3) +
        "px;width:" + r.width + "px;height:3px";
      u.title = iss.message;
      u.setAttribute("role", "button");
      u.setAttribute("aria-label", iss.message);
      u.addEventListener("mousedown", function (ev) { ev.preventDefault(); showCard(iss, r); });
      layer.appendChild(u);
    });
    renderPhoneticChip(text);
  }

  function renderPhoneticChip(text) {
    if (!pack || !activeEl) return;
    var caret = activeEl.isContentEditable ? text.length : (activeEl.selectionStart || 0);
    var before = text.slice(0, caret);
    var m = before.match(/([A-Za-z]+)$/);
    if (!m) return;
    var hit = R.phonetic(m[1], pack);
    if (!hit) return;
    var start = caret - m[1].length;
    var r = spanRect(activeEl, start, caret);
    if (!r) return;
    chipEl = document.createElement("button");
    chipEl.className = "chip";
    chipEl.innerHTML = "";
    chipEl.textContent = hit.native + "  ·  " + hit.roman + " — tap to use";
    chipEl.style.left = Math.min(r.left, innerWidth - 240) + "px";
    chipEl.style.top = (r.top + r.height + 6) + "px";
    chipEl.setAttribute("aria-label", "Replace " + hit.roman + " with " + hit.native);
    chipEl.addEventListener("mousedown", function (ev) {
      ev.preventDefault();
      applyRange(activeEl, start, caret, hit.native);
      closeChip();
    });
    shadow.appendChild(chipEl);
  }

  function showCard(iss, r) {
    closeCard();
    cardEl = document.createElement("div");
    cardEl.className = "card";
    cardEl.setAttribute("role", "dialog");
    cardEl.setAttribute("aria-label", "Writing suggestion");
    var tag = document.createElement("div"); tag.className = "tag";
    tag.textContent = "TypeMova Writing · On-device rules";
    var msg = document.createElement("div"); msg.textContent = iss.message;
    var prev = document.createElement("div");
    var o = document.createElement("span"); o.className = "orig"; o.textContent = iss.original;
    var arrow = document.createTextNode("  →  ");
    var s = document.createElement("b"); s.textContent = iss.suggestion;
    prev.append(o, arrow, s);
    var accept = document.createElement("button"); accept.textContent = "Accept";
    var dismiss = document.createElement("button"); dismiss.className = "ghost"; dismiss.textContent = "Dismiss";
    accept.addEventListener("click", function () {
      applyRange(activeEl, iss.start, iss.end, iss.suggestion);
      closeCard();
    });
    dismiss.addEventListener("click", closeCard);
    cardEl.append(tag, msg, prev, accept, dismiss);
    cardEl.style.left = Math.min(r.left, innerWidth - 340) + "px";
    cardEl.style.top = (r.top + r.height + 8) + "px";
    shadow.appendChild(cardEl);
    accept.focus();
  }

  function applyRange(el, start, end, replacement) {
    if (!el) return;
    el.focus();
    if (el.isContentEditable) {
      var node = firstTextNode(el);
      if (node) {
        var sel = window.getSelection(), range = document.createRange();
        range.setStart(node, Math.min(start, node.length));
        range.setEnd(node, Math.min(end, node.length));
        sel.removeAllRanges(); sel.addRange(range);
        document.execCommand("insertText", false, replacement);
      }
    } else {
      var text = el.value;
      var next = text.slice(0, start) + replacement + text.slice(end);
      // Native setter so React/Vue controlled fields notice the change.
      var proto = el.tagName === "TEXTAREA" ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      var setter = Object.getOwnPropertyDescriptor(proto, "value").set;
      setter.call(el, next);
      var caret = start + replacement.length;
      try { el.setSelectionRange(caret, caret); } catch (e) {}
      el.dispatchEvent(new InputEvent("input", { bubbles: true, inputType: "insertText", data: replacement }));
      el.dispatchEvent(new Event("change", { bubbles: true }));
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
  chrome.storage.onChanged.addListener(function (changes) {
    if (changes.settings) { settings = Object.assign(settings, changes.settings.newValue || {}); loadPack(); schedule(); }
  });

  loadSettings(function () {
    if (!R.siteAllowed(location.hostname, settings)) return;
    loadPack();
    if (isField(document.activeElement)) { activeEl = document.activeElement; schedule(); }
  });
})();
