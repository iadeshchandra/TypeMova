# Phase 4 seam map — existing GIF plugin contract (verified in source, 2026-12-18)

## Core already supports (no rebuild needed)
- Panel: `helium314/keyboard/latin/gif/GifPickerView.kt` (1,383 lines) — search box,
  tabs Recent / GIFs / Stickers / Memes / Animated Emoji (visibility by provider kinds),
  trending + search paging, packs/categories via `listPacks/getPack`, status states
  (not installed / untrusted / too old / unavailable) with honest messages.
- Insert: `GifInserter.kt` — `InputConnectionCompat.commitContent` with MIME
  negotiation (image/gif, image/webp, image/png, WhatsApp `image/webp.wasticker`
  normalization), sniffed-MIME validation, toast fallback where the editor accepts
  no rich content.
- Recents: `GifRecentManager.kt` — on-device, 30 items, prefs JSON. **No favourites.**
- Settings: `GifSettingsScreen.kt` — provider list, enable/active selection,
  per-provider credential fields (custom API keys already supported by contract).
- Emoji search exists (`EmojiPalettesView.performSearch`) but is dictionary-driven
  (English); no Bangla/Banglish terms, no kaomoji set found.

## Plugin contract (AIDL, contract VERSION=2)
- `app/src/main/aidl/com/leanbitlab/leantype/gif/IGifEngine.aidl`:
  getContractVersion, listProviders, has/set/clear/getCredential,
  oneway search/trending/listPacks/getPack/searchKind/trendingKind/fetch/cancel.
- Callback `IGifCallback`: onItems(requestId, items, nextPos),
  onFetched(requestId, ParcelFileDescriptor, mime, w, h), onError(requestId, code, msg).
- `GifItem(id, provider, kind, previewUri content://, w, h, isPack, attribution, extra)`;
  `ProviderInfo(id, displayName, kinds, capabilities, credentialFields, configured,
  needsNetwork, attribution)`. Kinds GIF/STICKER/ANIMATED_EMOJI/MEME;
  caps SEARCH/TRENDING/PACKS; typed error codes in `Contract.kt`.
- Thumbnails served by plugin ContentProvider authority
  `com.leanbitlab.leantype.gif.thumbs` (GifPickerView THUMB_AUTHORITY).
- Discovery/trust: `GifPluginManager.kt` binds package `com.leanbitlab.leantype.gif`
  action `com.leanbitlab.leantype.gif.ENGINE`; **signing certs pinned to LeanBitLab
  keys** (PINNED_PLUGIN_CERTS); `PluginTrust.kt` same for in-process plugins.
  Manifest `<queries>` lists the LeanType plugin packages.
- Providers today (docs/FEATURES.md §31): GIPHY + KLIPY via LeanType GIF Plugin.

## Gaps Phase 4 must close
1. **Our own plugin app** — today GIF search depends on LeanBitLab's plugin +
   their signing key. TypeMova needs `app.typemova.keyboard.gif` implementing the
   same AIDL contract, plus core changes: PLUGIN_PACKAGE/ACTION, pinned cert =
   SyncOps release key, manifest <queries>, thumb authority, settings download links
   (Constants.GIF_PLUGIN_REPO). AIDL/Kotlin contract package stays
   `com.leanbitlab.leantype.gif` for IPC compatibility (same reasoning as internal
   packages kept in Phase 1); attribution stays.
2. Favourites (core, on-device) beside recents.
3. Bangla/Banglish (+Hindi) emoji search terms; kaomoji set.
4. Offline truth: Offline flavor has no INTERNET (verified: only
   `app/src/standard/AndroidManifest.xml` declares it) — panel must say plainly
   "no GIF search offline" and keep local emoji/kaomoji/stickers.
   **Honesty flag:** Standard-flavor CORE also declares INTERNET today (upstream
   design: updates/dictionary/AI). Blueprint law says core keeps none; removing it
   is a separate audit (what breaks), owner decision — plugin holds its own either way.
5. Cache limit + clear control in plugin; lazy-load/pause already in panel
   (open/close lifecycle) — verify on device for 2 GB floor acceptance.
