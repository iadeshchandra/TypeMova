# TypeMova GIF Plugin

Separate app implementing the GIF engine AIDL contract the TypeMova keyboard
already speaks. Holds the INTERNET permission so the core keyboard does not
have to. Providers: KLIPY (primary) + GIPHY, bring-your-own-key only — no key
is embedded. See ../docs/gif/PROVIDER-DECISION.md.

Decision: separate repo (TypeMova-Gif-Plugin) mirroring LeanType's structure —
independent releases, independent signing, plugin isolates provider risk.
This tree is staged inside the main repo under plugin/ until the owner creates
the repo; then it moves as-is. Core-side switch (package, action, pinned cert,
queries, thumb authority) is listed in ../docs/gif/SEAM-MAP.md and needs the
SyncOps release keystore (owner-hand) before release builds trust it.
