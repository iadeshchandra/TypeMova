// TypeMova Writing E2 — API-key storage honesty layer.
// chrome.storage.local is NOT encrypted at rest, so a saved key is either
// (a) session-only: chrome.storage.session, dies with the browser, or
// (b) passphrase-wrapped: AES-GCM-256 with a PBKDF2-SHA256 (600k) key,
//     unlocked per session; the wrapped record alone reveals nothing.
// Keys are NEVER put in chrome.storage.sync — that would copy a secret to
// every signed-in Chrome. assertNeverSync() makes that a hard failure.
// Pure crypto via globalThis.crypto.subtle: same code runs in node tests.
(function (root) {
  "use strict";

  var ITERATIONS = 600000; // OWASP 2023+ guidance for PBKDF2-HMAC-SHA256
  var MIN_PASSPHRASE = 8;
  var SESSION_KEY_PREFIX = "tmw:session-key:";

  function ksError(code, message) {
    var e = new Error(message);
    e.name = "TMWKeystoreError";
    e.code = code;
    return e;
  }

  function subtle() {
    var c = typeof globalThis !== "undefined" ? globalThis.crypto : null;
    if (!c || !c.subtle) {
      throw ksError("no-webcrypto", "WebCrypto is not available here, so keys cannot be wrapped safely.");
    }
    return c.subtle;
  }
  function randomBytes(n) {
    var c = typeof globalThis !== "undefined" ? globalThis.crypto : null;
    if (!c || !c.getRandomValues) throw ksError("no-webcrypto", "Secure random is not available here.");
    return c.getRandomValues(new Uint8Array(n));
  }

  function toB64(bytes) {
    var bin = "";
    for (var i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
    if (typeof btoa !== "undefined") return btoa(bin);
    return Buffer.from(bytes).toString("base64");
  }
  function fromB64(b64) {
    if (typeof atob !== "undefined") {
      var bin = atob(String(b64)), out = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
      return out;
    }
    return new Uint8Array(Buffer.from(String(b64), "base64"));
  }

  function deriveKey(passphrase, salt, iterations) {
    return subtle().importKey("raw", new TextEncoder().encode(String(passphrase)),
      "PBKDF2", false, ["deriveKey"]).then(function (base) {
      return subtle().deriveKey(
        { name: "PBKDF2", salt: salt, iterations: iterations, hash: "SHA-256" },
        base, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]);
    });
  }

  // wrapKey(apiKey, passphrase) -> storable record (JSON-safe, no secret).
  // opts.iterations exists for tests; production always uses ITERATIONS.
  function wrapKey(apiKey, passphrase, opts) {
    opts = opts || {};
    if (!apiKey || !String(apiKey).trim()) {
      return Promise.reject(ksError("empty-key", "Enter an API key first."));
    }
    if (!passphrase || String(passphrase).length < MIN_PASSPHRASE) {
      return Promise.reject(ksError("weak-passphrase",
        "Passphrase needs at least " + MIN_PASSPHRASE + " characters. It never leaves this device and cannot be recovered."));
    }
    var iterations = opts.iterations > 0 ? Math.floor(opts.iterations) : ITERATIONS;
    var salt = randomBytes(16), iv = randomBytes(12);
    return deriveKey(passphrase, salt, iterations).then(function (key) {
      return subtle().encrypt({ name: "AES-GCM", iv: iv }, key,
        new TextEncoder().encode(String(apiKey)));
    }).then(function (cipher) {
      return {
        v: 1, alg: "AES-GCM", kdf: "PBKDF2", hash: "SHA-256",
        iterations: iterations, salt: toB64(salt), iv: toB64(iv),
        ciphertext: toB64(new Uint8Array(cipher))
      };
    });
  }

  // unwrapKey(record, passphrase) -> apiKey. Wrong passphrase and a corrupt
  // record give the same honest error (AES-GCM cannot tell them apart).
  function unwrapKey(record, passphrase) {
    if (!record || record.v !== 1 || !record.salt || !record.iv || !record.ciphertext) {
      return Promise.reject(ksError("bad-record", "The saved key record is damaged. Paste the key again in Options."));
    }
    if (!passphrase) {
      return Promise.reject(ksError("wrong-passphrase", "Enter your passphrase to unlock the saved key."));
    }
    var salt, iv, cipher;
    try {
      salt = fromB64(record.salt); iv = fromB64(record.iv); cipher = fromB64(record.ciphertext);
    } catch (e) {
      return Promise.reject(ksError("bad-record", "The saved key record is damaged. Paste the key again in Options."));
    }
    var iterations = record.iterations > 0 ? Math.floor(record.iterations) : ITERATIONS;
    return deriveKey(passphrase, salt, iterations).then(function (key) {
      return subtle().decrypt({ name: "AES-GCM", iv: iv }, key, cipher);
    }).then(function (plain) {
      return new TextDecoder().decode(plain);
    }).catch(function (e) {
      if (e && e.code) throw e;
      throw ksError("wrong-passphrase", "That passphrase did not unlock the saved key.");
    });
  }

  // --- Storage: session-only, never sync ---------------------------------
  function assertNeverSync(areaName) {
    if (String(areaName).toLowerCase() === "sync") {
      throw ksError("sync-forbidden",
        "API keys are never stored in sync storage — that would copy the secret to every signed-in browser.");
    }
    return true;
  }

  // createSessionStore(chromeLike?) -> { kind, set, get, remove, clear }
  // Uses chrome.storage.session when present; otherwise an in-memory map
  // (dies with the worker/page). All methods return promises.
  function createSessionStore(chromeLike) {
    var chromeObj = chromeLike ||
      (typeof chrome !== "undefined" ? chrome : null);
    var area = chromeObj && chromeObj.storage && chromeObj.storage.session;
    if (area && typeof area.set === "function" && typeof area.get === "function") {
      return {
        kind: "session",
        set: function (k, v) { var o = {}; o[k] = v; return area.set(o); },
        get: function (k) {
          return area.get(k).then(function (d) { return d ? d[k] : undefined; });
        },
        remove: function (k) { return area.remove(k); },
        clear: function () { return area.clear(); }
      };
    }
    var mem = new Map();
    return {
      kind: "memory",
      set: function (k, v) { mem.set(k, v); return Promise.resolve(); },
      get: function (k) { return Promise.resolve(mem.has(k) ? mem.get(k) : undefined); },
      remove: function (k) { mem.delete(k); return Promise.resolve(); },
      clear: function () { mem.clear(); return Promise.resolve(); }
    };
  }

  // Session-key helpers: raw key lives only for this browser session.
  function saveSessionKey(store, provider, apiKey) {
    if (!store || store.kind === "sync") assertNeverSync("sync");
    return store.set(SESSION_KEY_PREFIX + provider, String(apiKey));
  }
  function loadSessionKey(store, provider) {
    return store.get(SESSION_KEY_PREFIX + provider).then(function (v) {
      return v ? String(v) : null;
    });
  }
  function clearSessionKey(store, provider) {
    return store.remove(SESSION_KEY_PREFIX + provider);
  }

  // --- Display helpers ----------------------------------------------------
  // maskKey("sk-…wxyz") -> "••••wxyz"; never reveals more than last 4.
  function maskKey(apiKey) {
    var k = String(apiKey == null ? "" : apiKey).trim();
    if (!k) return "";
    if (k.length <= 4) return "••••";
    return "••••" + k.slice(-4);
  }
  function isWrappedRecord(v) {
    return !!(v && typeof v === "object" && v.v === 1 && v.alg === "AES-GCM" &&
              v.ciphertext && v.salt && v.iv);
  }

  var api = {
    ITERATIONS: ITERATIONS, MIN_PASSPHRASE: MIN_PASSPHRASE,
    wrapKey: wrapKey, unwrapKey: unwrapKey,
    createSessionStore: createSessionStore, assertNeverSync: assertNeverSync,
    saveSessionKey: saveSessionKey, loadSessionKey: loadSessionKey,
    clearSessionKey: clearSessionKey,
    maskKey: maskKey, isWrappedRecord: isWrappedRecord
  };
  root.TMWKeystore = api;
  root.TypeMovaKeystore = api;
  if (typeof module !== "undefined" && module.exports) module.exports = api;
})(typeof self !== "undefined" ? self : this);
