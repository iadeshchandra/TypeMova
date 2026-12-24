"use strict";
document.getElementById("openOptions").addEventListener("click", function () {
  chrome.runtime.openOptionsPage();
});
document.getElementById("openPanel").addEventListener("click", function () {
  chrome.runtime.sendMessage({ type: "tmw-open-sidepanel" }, function (res) {
    if (!res || !res.ok) {
      document.getElementById("status").textContent =
        "Use the TypeMova Writing toolbar button, then “Open side panel”.";
    }
  });
});
