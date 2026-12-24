// TypeMova Writing — AI-text detection estimate (pure, on-device, testable).
// HONESTY LAW: no detector is proof of authorship. This module only measures
// statistical style signals and returns an estimate with its workings shown.
// It must never be presented as an accusation. Bands: Likely human / Mixed /
// Likely AI. Short text (<50 words) and non-English text get explicit
// low-confidence warnings. Nothing here touches the network or storage.
(function (root) {
  "use strict";

  var MIN_WORDS = 50;      // below this, confidence is capped low + warning
  var HARD_MIN_WORDS = 20; // below this, no score at all
  var DISCLAIMER = "Estimate only — not proof. No detector can prove who " +
    "wrote a text. Human writing can look AI-like (formal, edited, " +
    "non-native, templated) and AI text can look human. Never use this " +
    "alone to accuse anyone.";

  // Formulaic transitions / stock phrases common in generated prose.
  var TRANSITIONS = [
    "furthermore", "moreover", "additionally", "in conclusion",
    "in summary", "overall", "it is important to note", "it's important to note",
    "it is worth noting", "in today's world", "in the realm of",
    "when it comes to", "plays a crucial role", "plays a vital role",
    "a wide range of", "in order to", "due to the fact that",
    "as a result", "on the other hand", "in addition", "firstly",
    "secondly", "thirdly", "lastly", "delve", "tapestry", "landscape",
    "crucial", "comprehensive", "furthermore,", "moreover,", "ultimately",
    "notably", "significantly", "effectively", "efficiently", "seamlessly",
    "robust", "leverage", "utilize", "facilitate", "enhance", "ensure that",
    "whether you are", "whether you're", "look no further", "in essence"
  ];

  // Very common English words — predictability proxy (perplexity stand-in:
  // text built mostly from the most predictable words leans generated).
  var COMMON = {};
  ("the of and a an in is are was were be been being to for with on at by " +
   "from as it its this that these those i you he she we they my your his " +
   "her our their me him us them what which who whom when where why how " +
   "all any both each few more most other some such no nor not only own " +
   "same so than too very can will just should now also into over under " +
   "about between through during before after above below up down out " +
   "off again further then once here there if but or because until while " +
   "do does did done have has had having would could shall may might " +
   "one two first new way many much make made take get go know see " +
   "time year people work life world good well back even still use used " +
   "using help helps provide provides include includes important different " +
   "available various many often however therefore thus hence overall " +
   "example instance result results process system information service " +
   "services support ensure ensures allow allows enable enables offer " +
   "offers create creates improve improves enhance key role part area " +
   "areas level levels number range type types need needs based related " +
   "specific general effective efficient quality experience content data " +
   "online digital business market industry technology future growth " +
   "development solution solutions approach strategy strategies benefit " +
   "benefits value values customer customers user users team teams"
  ).split(/\s+/).forEach(function (w) { COMMON[w] = true; });

  function clamp01(x) { return Math.max(0, Math.min(1, x)); }
  // Linear map: value <= lo -> 1 (AI-leaning), value >= hi -> 0, or inverse.
  function mapDown(v, lo, hi) { // low value = AI-leaning
    if (hi === lo) return 0.5;
    return clamp01((hi - v) / (hi - lo));
  }
  function mapUp(v, lo, hi) { // high value = AI-leaning
    if (hi === lo) return 0.5;
    return clamp01((v - lo) / (hi - lo));
  }

  function words(text) {
    return String(text == null ? "" : text)
      .match(/[\p{L}\p{M}]+(?:['’][\p{L}\p{M}]+)*/gu) || [];
  }
  function sentences(text) {
    var parts = String(text == null ? "" : text)
      .split(/[.!?…।॥]+(?:\s+|$)/)
      .map(function (s) { return s.trim(); })
      .filter(function (s) { return words(s).length > 0; });
    return parts;
  }
  function detectScript(text) {
    var t = String(text || "");
    var bn = (t.match(/[\u0980-\u09FF]/g) || []).length;
    var hi = (t.match(/[\u0900-\u097F]/g) || []).length;
    var latin = (t.match(/[A-Za-z]/g) || []).length;
    var total = bn + hi + latin;
    if (!total) return { script: "unknown", language: "unknown", english: false };
    if (bn / total > 0.4) return { script: "Bengali", language: "Bangla", english: false };
    if (hi / total > 0.4) return { script: "Devanagari", language: "Hindi", english: false };
    if (latin / total > 0.6) return { script: "Latin", language: "English (assumed)", english: true };
    return { script: "mixed", language: "mixed", english: false };
  }

  function mean(a) { return a.reduce(function (s, x) { return s + x; }, 0) / a.length; }
  function stdev(a, m) {
    return Math.sqrt(mean(a.map(function (x) { return (x - m) * (x - m); })));
  }

  // analyze(text) -> {
  //   ok, score (0-100 AI-leaning estimate or null), band, confidence,
  //   words, sentences, language, english, warnings[], signals[]
  //   [{id,label,score(0-1 AI-leaning),weight,detail}], disclaimer
  // }
  function analyze(text) {
    var raw = String(text == null ? "" : text);
    var ws = words(raw);
    var lower = ws.map(function (w) { return w.toLowerCase().replace(/’/g, "'"); });
    var sents = sentences(raw);
    var lang = detectScript(raw);
    var warnings = [];
    var signals = [];

    if (ws.length < MIN_WORDS) {
      warnings.push("Only " + ws.length + " words — under the " + MIN_WORDS +
        "-word minimum for a meaningful estimate. Short text is unreliable; " +
        "paste a longer passage if you can.");
    }
    if (!lang.english) {
      warnings.push("Text looks like " + lang.language + ". These signals were " +
        "tuned on English and are weaker for Bangla/Hindi and other languages — " +
        "treat the result as rough only.");
    }
    if (ws.length < HARD_MIN_WORDS) {
      return {
        ok: false, score: null, band: "Not enough text",
        confidence: "none", words: ws.length, sentences: sents.length,
        language: lang.language, english: lang.english,
        warnings: warnings.concat(["Add more text (at least " + MIN_WORDS +
          " words, ideally 100+) and try again."]),
        signals: [], disclaimer: DISCLAIMER
      };
    }

    // 1) Burstiness: sentence-length variation. Generated prose tends to
    //    keep a steady rhythm; human writing mixes short and long.
    var lens = sents.map(function (s) { return words(s).length; });
    if (lens.length >= 3) {
      var m = mean(lens), sd = stdev(lens, m);
      var cv = m ? sd / m : 0;
      signals.push({
        id: "burstiness", label: "Sentence rhythm (burstiness)",
        score: mapDown(cv, 0.18, 0.62), weight: 3,
        detail: lens.length + " sentences, average " + m.toFixed(1) +
          " words, variation " + Math.round(cv * 100) + "%" +
          (cv < 0.3 ? " — very even rhythm" : cv > 0.55 ? " — varied rhythm" : "")
      });
    } else {
      warnings.push("Fewer than 3 sentences — sentence rhythm could not be measured.");
    }

    // 2) Vocabulary diversity (moving-average type-token ratio, window 50).
    var mattr;
    if (lower.length <= 50) {
      mattr = new Set(lower).size / lower.length;
    } else {
      var sum = 0, windows = 0;
      for (var i = 0; i + 50 <= lower.length; i += 10) {
        sum += new Set(lower.slice(i, i + 50)).size / 50;
        windows++;
      }
      mattr = sum / windows;
    }
    signals.push({
      id: "vocabulary", label: "Vocabulary diversity",
      score: mapDown(mattr, 0.55, 0.82), weight: 1,
      detail: Math.round(mattr * 100) + "% distinct words in rolling 50-word windows" +
        (mattr < 0.68 ? " — narrow, repetitive vocabulary" : mattr > 0.85 ? " — rich vocabulary" : "")
    });

    // 3) Formulaic transitions / stock phrases (English list).
    if (lang.english) {
      var hay = " " + raw.toLowerCase().replace(/’/g, "'") + " ";
      var hits = 0, found = [];
      // Longest phrases first, matched spans blanked out, so
      // "plays a crucial role" is one hit, not three overlapping ones.
      TRANSITIONS.slice().sort(function (a, b) { return b.length - a.length; })
        .forEach(function (p) {
          var idx = 0;
          while (true) {
            idx = hay.indexOf(p, idx);
            if (idx === -1) break;
            hits++; if (found.indexOf(p) === -1) found.push(p);
            hay = hay.slice(0, idx) + " ".repeat(p.length) + hay.slice(idx + p.length);
            idx += p.length;
          }
        });
      var per100 = hits / ws.length * 100;
      signals.push({
        id: "transitions", label: "Formulaic transitions",
        score: mapUp(per100, 0.4, 2.6), weight: 3,
        detail: hits + " stock phrase" + (hits === 1 ? "" : "s") +
          " (" + per100.toFixed(1) + " per 100 words)" +
          (found.length ? ": " + found.slice(0, 5).join(", ") : "")
      });

      // 4) Predictability proxy: share of very common words + repeated
      //    word pairs. Low-perplexity text leans generated.
      var commonHits = lower.filter(function (w) { return COMMON[w]; }).length;
      var commonRatio = commonHits / lower.length;
      var bigrams = {}, repeated = 0, totalPairs = Math.max(1, lower.length - 1);
      for (var j = 0; j + 1 < lower.length; j++) {
        var bg = lower[j] + " " + lower[j + 1];
        if (bigrams[bg]) repeated++;
        bigrams[bg] = true;
      }
      var repeatRatio = repeated / totalPairs;
      signals.push({
        id: "predictability", label: "Word predictability (perplexity proxy)",
        score: clamp01(0.65 * mapUp(commonRatio, 0.38, 0.60) +
                       0.35 * mapUp(repeatRatio, 0.02, 0.14)),
        weight: 2,
        detail: Math.round(commonRatio * 100) + "% very common words, " +
          Math.round(repeatRatio * 100) + "% repeated word pairs"
      });

      // 5) Personal voice: contractions, first person, questions/exclaims.
      var contractions = (raw.match(/\b\w+['’](t|re|ve|ll|d|m)\b/gi) || []).length;
      var firstPerson = lower.filter(function (w) {
        return ["i", "me", "my", "we", "our", "us"].indexOf(w) !== -1;
      }).length;
      var voicePer100 = (contractions + firstPerson) / ws.length * 100;
      signals.push({
        id: "voice", label: "Personal voice (contractions, first person)",
        score: mapDown(voicePer100, 0.3, 3.2), weight: 2,
        detail: contractions + " contractions, " + firstPerson +
          " first-person words (" + voicePer100.toFixed(1) + " per 100 words)" +
          (voicePer100 < 0.5 ? " — impersonal, formal voice" : "")
      });
    }

    // 6) Punctuation polish: em dashes/semicolons/colons per 100 words,
    //    with near-zero exclamation/question marks, leans generated/formal.
    var polished = (raw.match(/[—–;:]/g) || []).length;
    var lively = (raw.match(/[!?]/g) || []).length;
    var polishedPer100 = polished / ws.length * 100;
    signals.push({
      id: "punctuation", label: "Punctuation patterns",
      score: clamp01(0.7 * mapUp(polishedPer100, 0.2, 1.8) +
                     0.3 * (lively === 0 && ws.length >= 80 ? 0.65 : 0.25)),
      weight: 1,
      detail: polished + " dashes/semicolons/colons, " + lively +
        " question/exclamation marks"
    });

    // 7) Repeated sentence starters.
    if (sents.length >= 4) {
      var starters = sents.map(function (s) {
        var w = words(s); return w.length ? w[0].toLowerCase() : "";
      });
      var seen = {}, dup = 0;
      starters.forEach(function (s) { if (seen[s]) dup++; seen[s] = true; });
      var dupRatio = dup / starters.length;
      signals.push({
        id: "starters", label: "Repeated sentence starters",
        score: mapUp(dupRatio, 0.08, 0.45), weight: 1,
        detail: dup + " of " + starters.length + " sentences start with a repeated word"
      });
    }

    var wSum = 0, sSum = 0;
    signals.forEach(function (s) { wSum += s.weight; sSum += s.score * s.weight; });
    var score = Math.round((wSum ? sSum / wSum : 0.5) * 100);
    var band = score < 40 ? "Likely human" : score <= 65 ? "Mixed signals" : "Likely AI";
    var confidence = ws.length >= 200 && lang.english ? "moderate"
      : ws.length >= 100 && lang.english ? "low–moderate"
      : ws.length >= MIN_WORDS ? "low" : "very low";
    if (!lang.english && confidence === "moderate") confidence = "low";

    return {
      ok: true, score: score, band: band, confidence: confidence,
      words: ws.length, sentences: sents.length,
      language: lang.language, english: lang.english,
      warnings: warnings, signals: signals, disclaimer: DISCLAIMER
    };
  }

  // Parse the BYOK model's structured verdict. Tolerant of fences/prose
  // around the JSON; clamps everything; never throws on model output.
  function parseModelVerdict(text) {
    var raw = String(text == null ? "" : text);
    var m = raw.match(/\{[\s\S]*\}/);
    if (!m) return { ok: false, message: "The model did not return a readable verdict." };
    var obj;
    try { obj = JSON.parse(m[0]); } catch (e) {
      return { ok: false, message: "The model returned a verdict we could not parse." };
    }
    var score = Number(obj.score);
    if (!isFinite(score)) score = 50;
    score = Math.max(0, Math.min(100, Math.round(score)));
    var band = score < 40 ? "Likely human" : score <= 65 ? "Mixed signals" : "Likely AI";
    var reasons = Array.isArray(obj.reasons)
      ? obj.reasons.map(function (r) { return String(r).slice(0, 300); }).slice(0, 6)
      : [];
    return {
      ok: true, score: score, band: band, reasons: reasons,
      label: "Model opinion (your AI provider) — not proof",
      disclaimer: DISCLAIMER
    };
  }

  // Plain-text report for copy/share. Always carries the disclaimer.
  function buildReport(result, modelVerdict) {
    if (!result) return "";
    var lines = ["TypeMova Writing — AI-text check (estimate, not proof)"];
    if (result.ok) {
      lines.push("On-device signals: " + result.score + "/100 AI-leaning — " +
        result.band + " (confidence: " + result.confidence + ", " +
        result.words + " words, " + result.language + ")");
      result.signals.forEach(function (s) {
        lines.push("  • " + s.label + ": " + Math.round(s.score * 100) +
          "/100 — " + s.detail);
      });
    } else {
      lines.push("On-device signals: not enough text (" + result.words + " words).");
    }
    (result.warnings || []).forEach(function (w) { lines.push("  ! " + w); });
    if (modelVerdict && modelVerdict.ok) {
      lines.push("AI second opinion (model opinion, not proof): " +
        modelVerdict.score + "/100 — " + modelVerdict.band);
      modelVerdict.reasons.forEach(function (r) { lines.push("  • " + r); });
    }
    lines.push(result.disclaimer || DISCLAIMER);
    return lines.join("\n");
  }

  var api = {
    analyze: analyze, parseModelVerdict: parseModelVerdict,
    buildReport: buildReport, words: words, sentences: sentences,
    detectScript: detectScript,
    MIN_WORDS: MIN_WORDS, HARD_MIN_WORDS: HARD_MIN_WORDS,
    DISCLAIMER: DISCLAIMER
  };
  root.TMWDetect = api;
  root.TypeMovaDetect = api;
  if (typeof module !== "undefined" && module.exports) module.exports = api;
})(typeof self !== "undefined" ? self : this);
