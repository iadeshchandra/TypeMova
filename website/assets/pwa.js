// Register the TypeMova service worker (installable PWA, offline shell).
(function () {
  'use strict';
  if (!('serviceWorker' in navigator)) return;
  window.addEventListener('load', function () {
    navigator.serviceWorker.register('/sw.js', { scope: '/' }).catch(function () {
      // Offline support is progressive enhancement; site works without it.
    });
  });
})();
