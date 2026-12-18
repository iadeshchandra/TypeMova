# Provider decision — GIPHY vs KLIPY vs Tenor (from knowledge; verify terms at signup)

## Facts that decide it for a free open-source app
- **No embedded key is possible.** An open-source APK cannot keep a secret; any
  embedded key will be extracted and abused, and the account holder carries the
  rate-limit/ToS risk. Design is therefore **bring-your-own-key (BYOK)** in plugin
  settings — the contract already supports credentialFields per provider.
- **GIPHY:** free beta keys are heavily rate-limited (order of 100 requests/hour);
  production keys need GIPHY approval with app review. Attribution "Powered by
  GIPHY" required; caching/redistribution restricted by terms; content rating
  parameter available. Strong catalogue, stickers + GIFs.
- **KLIPY:** newer provider built for keyboards/messaging; free API key with
  comparatively generous limits, GIFs + stickers + memes + animated emoji
  (matches contract kinds exactly — upstream chose it for this reason).
  Attribution required. Smaller catalogue than GIPHY; company younger (continuity
  risk isolated by plugin design).
- **Tenor (Google):** API key via Google Cloud; attribution "Powered by Tenor";
  access has tightened over time and terms favour Google-ecosystem use; sticker
  support weaker. Not recommended as primary.

## Recommendation
**KLIPY primary + GIPHY secondary, both BYOK**, provider selectable in existing
GIF settings; queries go only to the provider the user chose and configured,
named in settings (blueprint privacy note). No account needed from SyncOps to
ship; owner decision only if we later want a default key (then: KLIPY developer
account + production approval, key still extractable — accept abuse risk or skip).
Rate-limit/network errors map to Contract ERR_RATE_LIMITED/ERR_NETWORK with
honest panel messages. Content rating: request family-safe rating by default
(GIPHY rating=g/pg, KLIPY equivalent) — dignity law for a Sanatani-flagship studio.
