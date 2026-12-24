"use strict";
var $ = function (id) { return document.getElementById(id); };
var settings = { enabled: true, language: "bangla", phonetic: true, allow: [], deny: [] };

function lines(id) {
  return $(id).value.split(/\s+/).map(function (s) {
    return s.trim().toLowerCase().replace(/^https?:\/\//, "").replace(/\/.*$/, "");
  }).filter(Boolean);
}
chrome.storage.local.get(["settings"], function (d) {
  if (d.settings) settings = Object.assign(settings, d.settings);
  $("enabled").checked = settings.enabled;
  $("phonetic").checked = settings.phonetic;
  $("language").value = settings.language;
  $("allow").value = (settings.allow || []).join("\n");
  $("deny").value = (settings.deny || []).join("\n");
});
$("save").addEventListener("click", function () {
  settings.enabled = $("enabled").checked;
  settings.phonetic = $("phonetic").checked;
  settings.language = $("language").value;
  settings.allow = lines("allow");
  settings.deny = lines("deny");
  chrome.storage.local.set({ settings: settings }, function () {
    $("status").textContent = "Saved.";
  });
});
$("grant").addEventListener("click", function () {
  chrome.permissions.request({ origins: ["<all_urls>"] }, function (granted) {
    $("grantStatus").textContent = granted
      ? "Granted — TypeMova Writing can now start on pages you visit (activate per tab still works)."
      : "Not granted — per-tab activation still works, nothing changes.";
  });
});
