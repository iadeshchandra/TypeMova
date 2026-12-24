"use strict";
var $ = function (id) { return document.getElementById(id); };
var settings = { enabled: true, language: "bangla", phonetic: true, allow: [], deny: [] };
var host = "";

function save() { chrome.storage.local.set({ settings: settings }); }
function render() {
  $("site").textContent = host || "This page cannot be checked (browser page).";
  $("siteEnabled").checked = !!host && settings.deny.indexOf(host) === -1;
  $("language").value = settings.language;
  $("phonetic").checked = settings.phonetic;
}
chrome.storage.local.get(["settings"], function (d) {
  if (d.settings) settings = Object.assign(settings, d.settings);
  chrome.tabs.query({ active: true, currentWindow: true }, function (tabs) {
    try { host = new URL(tabs[0].url).hostname; } catch (e) { host = ""; }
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
