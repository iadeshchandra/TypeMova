# Contributing to TypeMova

Thank you for helping build a keyboard that respects its users.

## Ground rules

- **Privacy is the product.** No tracking, no analytics, no network calls from
  the core keyboard. Network features belong in separate, opt-in plugins.
  The Offline flavour must never gain an internet permission.
- **Free means free.** No paywalls, premium tiers or ads — in code or in
  proposals.
- **Floor first.** Every feature must stay smooth on a 2 GB RAM phone.
  Typing must never wait on the engine, the network or the AI.
- **Honest features only.** If something cannot work offline, say so in the
  UI and docs instead of faking it.

## Ways to contribute

- **Language packs** — phonetic rule packs and dictionaries are data, not
  code. A new language should not need engine changes; if it does, open an
  issue first so we can generalise the engine.
- **Testing** — try builds on real devices (especially low-end ones) and
  report typing feel, latency and crashes with device + Android version.
- **Code** — pick an open issue or propose one before large changes.
- **Docs & translations** — README, guides and UI strings.

## Development

- Android / Kotlin. Builds run in CI (GitHub Actions) on every push; debug
  APKs are attached to workflow runs.
- Keep changes focused; one concern per pull request.
- By contributing, you agree your work is licensed under GPL-3.0, the
  project's licence.

## Reporting issues

Use the issue templates. For anything security- or privacy-related, please
open an issue marked `security` with minimal detail and we will follow up.
