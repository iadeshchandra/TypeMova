# Phase 4 — GIF system

Core panel already existed upstream (search/trending/tabs/recents/commitContent).
Phase 4 = our own plugin app + favourites + Bangla/Banglish emoji search + kaomoji.
See SEAM-MAP.md and PROVIDER-DECISION.md.

Push order (parent, owner watching):
1. docs + favourites core + tests (safe, no behavior change)
2. plugin/ tree (moves to TypeMova-Gif-Plugin repo when owner creates it)
3. Core switch (GifPluginManager/GifPickerView/Constants/manifest) ONLY when the
   plugin APK is installable — switching earlier breaks GIF for anyone using
   LeanType's plugin. Debug builds trust own cert, so device test works pre-release-key.

Acceptance still owed: device test on 2 GB floor (panel lazy-load, typing never
stutters), live provider calls with a real user key, release cert pinning.
