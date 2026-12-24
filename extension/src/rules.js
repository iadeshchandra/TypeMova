// TypeMova Writing E1 — on-device rules engine (pure, testable).
// No AI, no network. Issues carry exact ranges; nothing applies without accept.
(function (root) {
  "use strict";
  var TYPOS = {
    teh:"the",recieve:"receive",seperate:"separate",occured:"occurred",accomodate:"accommodate",
    adress:"address",alot:"a lot",becuase:"because",beleive:"believe",calender:"calendar",
    definately:"definitely",enviroment:"environment",existance:"existence",goverment:"government",
    grammer:"grammar",happend:"happened",independant:"independent",knowlege:"knowledge",
    libary:"library",maintainance:"maintenance",neccessary:"necessary",noticable:"noticeable",
    occassion:"occasion",posession:"possession",preferance:"preference",publically:"publicly",
    refering:"referring",rember:"remember",rythm:"rhythm",succesful:"successful",tommorrow:"tomorrow",
    truely:"truly",until:"until",wierd:"weird",writting:"writing",langage:"language",
    freind:"friend",thier:"their",wich:"which",withing:"within",comming:"coming",
    finaly:"finally",realy:"really",usualy:"usually",basicly:"basically",basiclly:"basically",
    doesnt:"doesn't",didnt:"didn't",cant:"can't",wont:"won't",isnt:"isn't",arent:"aren't",
    couldnt:"couldn't",shouldnt:"shouldn't",wouldnt:"wouldn't",havent:"haven't",hasnt:"hasn't",
    im:"I'm",ive:"I've",ill:"I'll",id:"I'd",thats:"that's",whats:"what's",lets:"let's",
    alotof:"a lot of",infact:"in fact",atleast:"at least",eachother:"each other",
    incase:"in case",aswell:"as well",thankyou:"thank you",goodmorning:"good morning"
  };
  delete TYPOS.until;

  function preserveCase(src, fix) {
    if (src === src.toUpperCase() && src.length > 1) return fix.toUpperCase();
    if (src[0] === src[0].toUpperCase()) return fix[0].toUpperCase() + fix.slice(1);
    return fix;
  }

  function check(text) {
    var issues = [];
    if (!text) return issues;
    var m, re;

    // Double word: "the the"
    re = /\b(\w+)([ \t]+)\1\b/gi;
    while ((m = re.exec(text))) {
      issues.push({ start: m.index, end: m.index + m[0].length, kind: "double-word",
        original: m[0], suggestion: m[1],
        message: "Repeated word — keep one “" + m[1] + "”?" });
    }

    // Typo dictionary (word-boundary, case preserved)
    re = /[A-Za-z][A-Za-z']*/g;
    while ((m = re.exec(text))) {
      var low = m[0].toLowerCase();
      if (TYPOS[low] && low !== "im" || (low === "im" && m[0] === "im")) {
        if (TYPOS[low]) issues.push({ start: m.index, end: m.index + m[0].length,
          kind: "spelling", original: m[0],
          suggestion: preserveCase(m.index === 0 ? m[0][0].toUpperCase() + m[0].slice(1) : m[0], TYPOS[low]),
          message: "Spelling — did you mean “" + preserveCase(m[0], TYPOS[low]) + "”?" });
      }
      // Standalone lowercase i
      if (m[0] === "i") issues.push({ start: m.index, end: m.index + 1, kind: "capitalization",
        original: "i", suggestion: "I", message: "“I” is always capital." });
    }

    // Sentence-start capitalization (start of text or after . ! ? + space)
    re = /(^|[.!?]\s+)([a-z])/g;
    while ((m = re.exec(text))) {
      var idx = m.index + m[1].length;
      // Skip if this letter is part of a typo already flagged at same start
      issues.push({ start: idx, end: idx + 1, kind: "capitalization",
        original: m[2], suggestion: m[2].toUpperCase(),
        message: "Capitalize the first letter of the sentence." });
    }

    // Double space (not at line start)
    re = /(\S) {2,}(\S)/g;
    while ((m = re.exec(text))) {
      issues.push({ start: m.index + 1, end: m.index + m[0].length - 1, kind: "spacing",
        original: m[0].slice(1, -1), suggestion: " ",
        message: "Extra spaces — use one." });
    }

    // Space before punctuation
    re = /[ \t]+([,.!?;:])/g;
    while ((m = re.exec(text))) {
      issues.push({ start: m.index, end: m.index + m[0].length, kind: "punctuation",
        original: m[0], suggestion: m[1],
        message: "No space before “" + m[1] + "”." });
    }

    // Missing space after punctuation before a letter
    re = /([a-z])([.!?])([A-Z])/g;
    while ((m = re.exec(text))) {
      issues.push({ start: m.index, end: m.index + 3, kind: "punctuation",
        original: m[0], suggestion: m[1] + m[2] + " " + m[3],
        message: "Add a space after “" + m[2] + "”." });
    }

    // a/an before vowel sound (simple heuristic, honest label)
    re = /\b(a|A)[ \t]+([aeiouAEIOU]\w*)/g;
    while ((m = re.exec(text))) {
      if (/^(uni|use|user|euro|one|once)/i.test(m[2])) continue;
      issues.push({ start: m.index, end: m.index + 1, kind: "grammar",
        original: m[1], suggestion: (m[1] === "A" || m.index === 0) ? "An" : "an",
        message: "Use “an” before a vowel sound." });
    }
    re = /\ban[ \t]+([bcdfgjklmnpqrstvwxyz]\w*)/gi;
    while ((m = re.exec(text))) {
      if (/^(hour|honest|honour|honor|heir)/i.test(m[1])) continue;
      issues.push({ start: m.index, end: m.index + 2, kind: "grammar",
        original: text.slice(m.index, m.index + 2),
        suggestion: (text[m.index] === "A" || m.index === 0) ? "A" : "a",
        message: "Use “a” before a consonant sound." });
    }

    // Dedupe overlaps: keep earliest start, longest span first
    var prio = { grammar: 0, spelling: 1, "double-word": 2, punctuation: 3, spacing: 4, capitalization: 5 };
    issues.sort(function (a, b) {
      return a.start - b.start || (b.end - b.start) - (a.end - a.start) || prio[a.kind] - prio[b.kind];
    });
    var out = [], lastEnd = -1;
    for (var i = 0; i < issues.length; i++) {
      if (issues[i].start >= lastEnd) { out.push(issues[i]); lastEnd = issues[i].end; }
    }
    return out;
  }

  // Phonetic lookup: pack = {dictionary, aliases, englishGuard}
  function phonetic(word, pack) {
    if (!word || !pack) return null;
    var low = word.toLowerCase();
    if (pack.englishGuard && pack.englishGuard.indexOf(low) !== -1) return null;
    var key = (pack.aliases && pack.aliases[low]) || low;
    var native = pack.dictionary && pack.dictionary[key];
    return native ? { roman: word, native: native } : null;
  }

  function isSensitiveField(el) {
    if (!el) return true;
    var type = (el.getAttribute && (el.getAttribute("type") || "") || "").toLowerCase();
    if (type === "password" || type === "hidden") return true;
    var ac = (el.getAttribute && (el.getAttribute("autocomplete") || "") || "").toLowerCase();
    if (/one-time-code|cc-|current-password|new-password/.test(ac)) return true;
    var hint = ((el.getAttribute && el.getAttribute("name")) || "") + " " +
               ((el.getAttribute && el.getAttribute("id")) || "") + " " +
               ((el.getAttribute && el.getAttribute("placeholder")) || "");
    if (/pass(word|code)?|otp|one[- ]?time|cvv|cvc|card[- ]?number|pin\b/i.test(hint)) return true;
    return false;
  }

  function siteAllowed(host, settings) {
    if (!settings || settings.enabled === false) return false;
    var deny = settings.deny || [], allow = settings.allow || [];
    for (var i = 0; i < deny.length; i++) if (host === deny[i] || host.endsWith("." + deny[i])) return false;
    if (allow.length) {
      for (var j = 0; j < allow.length; j++) if (host === allow[j] || host.endsWith("." + allow[j])) return true;
      return false;
    }
    return true;
  }

  var api = { check: check, phonetic: phonetic, isSensitiveField: isSensitiveField,
              siteAllowed: siteAllowed, TYPOS: TYPOS };
  root.TypeMovaRules = api;
  if (typeof module !== "undefined" && module.exports) module.exports = api;
})(typeof self !== "undefined" ? self : this);
