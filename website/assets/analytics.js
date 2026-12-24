// TypeMova website GA4 — consent-first. Keyboard has no analytics.
(function () {
  'use strict';
  var GA_ID = 'G-21TCQ0N61D';
  var KEY = 'typemova-analytics-consent';
  window.dataLayer = window.dataLayer || [];
  function gtag() { window.dataLayer.push(arguments); }
  window.gtag = gtag;
  // Consent Mode v2: everything denied until the visitor accepts.
  gtag('consent', 'default', {
    analytics_storage: 'denied',
    ad_storage: 'denied',
    ad_user_data: 'denied',
    ad_personalization: 'denied',
    wait_for_update: 500
  });
  var loaded = false;
  function loadGA() {
    if (loaded) return;
    loaded = true;
    gtag('consent', 'update', { analytics_storage: 'granted' });
    var s = document.createElement('script');
    s.async = true;
    s.src = 'https://www.googletagmanager.com/gtag/js?id=' + GA_ID;
    document.head.appendChild(s);
    gtag('js', new Date());
    gtag('config', GA_ID, {
      anonymize_ip: true,
      allow_google_signals: false,
      allow_ad_personalization_signals: false
    });
  }
  function choice() {
    try { return window.localStorage.getItem(KEY); } catch (e) { return null; }
  }
  function save(v) {
    try { window.localStorage.setItem(KEY, v); } catch (e) {}
  }
  document.addEventListener('DOMContentLoaded', function () {
    var banner = document.getElementById('consent-banner');
    var c = choice();
    if (c === 'accepted') { loadGA(); return; }
    if (c === 'declined') { return; }
    if (!banner) return;
    banner.hidden = false;
    document.getElementById('consent-accept').addEventListener('click', function () {
      save('accepted'); banner.hidden = true; loadGA();
    });
    document.getElementById('consent-decline').addEventListener('click', function () {
      save('declined'); banner.hidden = true;
    });
  });
})();
