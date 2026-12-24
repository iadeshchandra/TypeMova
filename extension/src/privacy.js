// TypeMova Writing E2 — privacy guard + pre-send disclosure.
// Law: password / OTP / payment fields and incognito are never read for AI,
// denied sites get nothing, and cloud sends need a one-shot disclosure
// bound to the exact text (hash + 60s expiry, burned on first verify).
(function (root) {
  "use strict";

  var DISCLOSURE_TTL_MS = 60000;
  var MAX_TEXT_CHARS = 8000;

  var PROVIDER_LABELS = {
    gemini: "Google Gemini",
    groq: "Groq",
    "openai-compatible": "your OpenAI-compatible provider"
  };

  // "cardNumber" / "card-number" / "card_number" -> "card number"
  function normaliseHint(s) {
    return String(s == null ? "" : s)
      .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
      .replace(/[-_/]+/g, " ")
      .toLowerCase();
  }

  // Text that looks like a one-time code or a payment number must not be
  // sent even from an ordinary field (pasted codes, chat messages).
  function sensitiveTextReason(text) {
    var t = String(text == null ? "" : text).trim();
    if (!t) return null;
    if (/^\d{4,8}$/.test(t)) return "otp-text"; // bare code, nothing to rewrite
    if (/\b(otp|one[ -]?time (code|password|pin)|verification code|security code|passcode|auth(entication)? code|2fa code)\b[^0-9]{0,24}\d{4,8}\b/i.test(t)) {
      return "otp-text";
    }
    if (/\bcode (is|:)\s*\d{4,8}\b/i.test(t)) return "otp-text";
    var digits = t.replace(/[ -]/g, "");
    if (/^\d{13,19}$/.test(digits)) return "payment-text"; // bare card-like number
    return null;
  }

  // canUseAI({ fieldType, autocomplete, name, id, placeholder,
  //            incognito, siteDenied, text })
  // -> { allowed, reason, message } — message is plain words for the UI.
  function canUseAI(ctx) {
    ctx = ctx || {};
    function block(reason, message) { return { allowed: false, reason: reason, message: message }; }

    if (ctx.incognito) {
      return block("incognito", "AI is off in incognito windows. On-device rules still work.");
    }
    if (ctx.siteDenied) {
      return block("site-denied", "You turned TypeMova Writing off for this site, so nothing is sent.");
    }
    var type = String(ctx.fieldType || "").toLowerCase();
    if (type === "password" || type === "hidden") {
      return block("password-field", "Password fields are never read or sent.");
    }
    var ac = String(ctx.autocomplete || "").toLowerCase();
    if (/current-password|new-password/.test(ac)) {
      return block("password-field", "Password fields are never read or sent.");
    }
    if (/one-time-code/.test(ac)) {
      return block("otp-field", "One-time-code fields are never read or sent.");
    }
    if (/(^|\s)cc-/.test(ac) || /credit-card/.test(ac)) {
      return block("payment-field", "Payment fields are never read or sent.");
    }
    var hint = normaliseHint([ctx.name, ctx.id, ctx.placeholder].filter(Boolean).join(" "));
    if (/\b(password|passcode|passwd|pwd)\b/.test(hint)) {
      return block("password-field", "Password fields are never read or sent.");
    }
    if (/\b(otp|one time|verification code|security code|2fa|two factor|auth code)\b/.test(hint)) {
      return block("otp-field", "One-time-code fields are never read or sent.");
    }
    if (/\b(card number|credit card|debit card|cvv|cvc|card expiry|expiry date|iban|account number|routing number)\b/.test(hint)) {
      return block("payment-field", "Payment fields are never read or sent.");
    }
    if (/\bpin\b/.test(hint) && /\b(enter|your|code|number|bank|card)\b/.test(hint)) {
      return block("otp-field", "PIN fields are never read or sent.");
    }
    var text = ctx.text == null ? "" : String(ctx.text);
    if (!text.trim()) return block("empty-text", "Select or type some text first.");
    if (text.length > MAX_TEXT_CHARS) {
      return block("text-too-long",
        "That is " + text.length + " characters; AI actions take up to " + MAX_TEXT_CHARS + ". Select a shorter part.");
    }
    var sr = sensitiveTextReason(text);
    if (sr === "otp-text") {
      return block(sr, "This looks like a one-time code, so it is never sent to AI.");
    }
    if (sr === "payment-text") {
      return block(sr, "This looks like a payment card number, so it is never sent to AI.");
    }
    return { allowed: true, reason: "ok", message: "" };
  }

  // --- Disclosure: one-shot, bound to exact text --------------------------
  // cyrb53 hash: binding, not secrecy — it proves the text did not change
  // between disclosure and send. The token itself is random and held only
  // in this module's memory, so a worker restart invalidates it and the
  // user simply sees the disclosure again.
  function hashText(text) {
    var str = String(text == null ? "" : text);
    var h1 = 0xdeadbeef, h2 = 0x41c6ce57;
    for (var i = 0; i < str.length; i++) {
      var ch = str.charCodeAt(i);
      h1 = Math.imul(h1 ^ ch, 2654435761);
      h2 = Math.imul(h2 ^ ch, 1597334677);
    }
    h1 = Math.imul(h1 ^ (h1 >>> 16), 2246822507) ^ Math.imul(h2 ^ (h2 >>> 13), 3266489909);
    h2 = Math.imul(h2 ^ (h2 >>> 16), 2246822507) ^ Math.imul(h1 ^ (h1 >>> 13), 3266489909);
    return (h2 >>> 0).toString(16).padStart(8, "0") + (h1 >>> 0).toString(16).padStart(8, "0") +
           ":" + str.length;
  }

  function randomToken() {
    var c = typeof globalThis !== "undefined" ? globalThis.crypto : null;
    if (c && c.getRandomValues) {
      var b = c.getRandomValues(new Uint8Array(16)), s = "";
      for (var i = 0; i < b.length; i++) s += b[i].toString(16).padStart(2, "0");
      return "tmw-" + s;
    }
    return "tmw-" + Date.now().toString(36) + Math.random().toString(36).slice(2);
  }

  var pending = new Map(); // token -> { hash, provider, action, expiresAt }

  function countWords(text) {
    var m = String(text).trim().match(/\S+/g);
    return m ? m.length : 0;
  }

  // buildDisclosure({ provider, action, text, scope }, opts?)
  // -> { provider, providerLabel, action, chars, words, scope, text,
  //      summary, token, expiresAt }
  // scope: "selection" | "field" (what the user is about to send).
  function buildDisclosure(input, opts) {
    input = input || {}; opts = opts || {};
    var text = String(input.text == null ? "" : input.text);
    var provider = input.provider || "gemini";
    var label = PROVIDER_LABELS[provider] || String(provider);
    var now = opts.now != null ? opts.now : Date.now();
    var ttl = opts.ttlMs > 0 ? opts.ttlMs : DISCLOSURE_TTL_MS;
    var token = randomToken();
    var chars = text.length, words = countWords(text);
    pending.set(token, {
      hash: hashText(text), provider: provider,
      action: input.action || null, expiresAt: now + ttl
    });
    return {
      provider: provider, providerLabel: label,
      action: input.action || null,
      chars: chars, words: words,
      scope: input.scope || "selection",
      text: text, token: token, expiresAt: now + ttl,
      summary: "Send " + chars + " characters (" + words + (words === 1 ? " word" : " words") +
        ") to " + label + "? Only this exact text is sent, once, with your own API key. " +
        "Nothing else from the page is included."
    };
  }

  // verifyDisclosure(tokenOrDisclosure, { provider, action, text, now })
  // One-shot: the token is burned on ANY verify attempt, pass or fail, so
  // it cannot be probed or replayed. -> { ok, reason }
  function verifyDisclosure(tokenOrDisclosure, expect) {
    expect = expect || {};
    var token = typeof tokenOrDisclosure === "string"
      ? tokenOrDisclosure
      : tokenOrDisclosure && tokenOrDisclosure.token;
    if (!token || !pending.has(token)) return { ok: false, reason: "unknown-token" };
    var rec = pending.get(token);
    pending.delete(token); // burn first, judge second
    var now = expect.now != null ? expect.now : Date.now();
    if (now > rec.expiresAt) return { ok: false, reason: "expired" };
    if (expect.provider && expect.provider !== rec.provider) return { ok: false, reason: "provider-mismatch" };
    if (expect.action && rec.action && expect.action !== rec.action) return { ok: false, reason: "action-mismatch" };
    if (hashText(expect.text == null ? "" : expect.text) !== rec.hash) {
      return { ok: false, reason: "text-changed" };
    }
    return { ok: true, reason: "ok" };
  }

  function revokeDisclosure(tokenOrDisclosure) {
    var token = typeof tokenOrDisclosure === "string"
      ? tokenOrDisclosure
      : tokenOrDisclosure && tokenOrDisclosure.token;
    if (token) pending.delete(token);
  }

  var api = {
    DISCLOSURE_TTL_MS: DISCLOSURE_TTL_MS, MAX_TEXT_CHARS: MAX_TEXT_CHARS,
    PROVIDER_LABELS: PROVIDER_LABELS,
    canUseAI: canUseAI, sensitiveTextReason: sensitiveTextReason,
    buildDisclosure: buildDisclosure, verifyDisclosure: verifyDisclosure,
    revokeDisclosure: revokeDisclosure, hashText: hashText, countWords: countWords
  };
  root.TMWPrivacy = api;
  root.TypeMovaPrivacy = api;
  if (typeof module !== "undefined" && module.exports) module.exports = api;
})(typeof self !== "undefined" ? self : this);
