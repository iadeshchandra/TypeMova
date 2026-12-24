"use strict";
// Run: node --test extension/tests/
const { test } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const path = require("node:path");
const R = require("../src/rules.js");

const kinds = (t) => R.check(t).map((i) => i.kind + ":" + i.suggestion);

test("typo dictionary with case preserved", () => {
  assert.deepStrictEqual(kinds("teh cat"), ["spelling:The"]);
  assert.ok(kinds("Teh cat sat.").includes("spelling:The"));
  assert.ok(kinds("I recieve mail.").includes("spelling:receive"));
  assert.ok(kinds("i cant go").includes("spelling:can't"));
});
test("double word", () => {
  const [i] = R.check("the the cat");
  assert.strictEqual(i.kind, "double-word");
  assert.strictEqual(i.suggestion, "the");
});
test("capitalization: sentence start and standalone i", () => {
  assert.ok(kinds("hello world. i am here").includes("capitalization:I"));
  assert.ok(R.check("hello. world").some((i) => i.suggestion === "W"));
});
test("spacing and punctuation", () => {
  assert.ok(R.check("hello  world").some((i) => i.kind === "spacing"));
  assert.ok(R.check("hello , world").some((i) => i.suggestion === ","));
  assert.ok(R.check("done.Next").some((i) => i.suggestion === "e. N"));
});
test("a/an heuristic with exceptions", () => {
  assert.ok(R.check("a apple").some((i) => i.suggestion === "An"));
  assert.ok(R.check("an dog").some((i) => i.suggestion === "A"));
  assert.ok(!R.check("a university").some((i) => i.kind === "grammar"));
  assert.ok(!R.check("an hour").some((i) => i.kind === "grammar"));
});
test("clean text has no issues; ranges are exact", () => {
  assert.deepStrictEqual(R.check("The quick brown fox jumps over the lazy dog."), []);
  const t = "I recieve teh mail.";
  for (const i of R.check(t)) assert.strictEqual(t.slice(i.start, i.end), i.original);
});
test("phonetic Bangla + Hindi packs, english guard", () => {
  const bn = JSON.parse(fs.readFileSync(path.join(__dirname, "../packs/bangla.json"), "utf8"));
  const hi = JSON.parse(fs.readFileSync(path.join(__dirname, "../packs/hindi.json"), "utf8"));
  assert.strictEqual(R.phonetic("kemon", bn).native, "কেমন");
  assert.strictEqual(R.phonetic("kmon", bn).native, "কেমন"); // chat spelling alias
  assert.strictEqual(R.phonetic("please", bn), null); // english guard stays English
  assert.ok(R.phonetic("kaise", hi).native.length > 0);
  assert.strictEqual(R.phonetic("zzzzqq", bn), null);
});
test("sensitive fields are hard-skipped", () => {
  const el = (attrs) => ({ getAttribute: (k) => attrs[k] || null });
  assert.ok(R.isSensitiveField(el({ type: "password" })));
  assert.ok(R.isSensitiveField(el({ type: "text", autocomplete: "one-time-code" })));
  assert.ok(R.isSensitiveField(el({ type: "text", name: "card-number" })));
  assert.ok(R.isSensitiveField(el({ type: "text", placeholder: "Enter OTP" })));
  assert.ok(!R.isSensitiveField(el({ type: "text", name: "comment" })));
});
test("site allow/deny lists", () => {
  assert.ok(R.siteAllowed("example.com", { enabled: true, allow: [], deny: [] }));
  assert.ok(!R.siteAllowed("bank.example", { enabled: true, allow: [], deny: ["bank.example"] }));
  assert.ok(!R.siteAllowed("sub.bank.example", { enabled: true, allow: [], deny: ["bank.example"] }));
  assert.ok(R.siteAllowed("a.com", { enabled: true, allow: ["a.com"], deny: [] }));
  assert.ok(!R.siteAllowed("b.com", { enabled: true, allow: ["a.com"], deny: [] }));
  assert.ok(!R.siteAllowed("a.com", { enabled: false, allow: [], deny: [] }));
});
