# Security Policy

## Reporting a vulnerability

Email **iadeshchandra@gmail.com** with details and steps to reproduce.
Please do not open a public issue for an unpatched vulnerability.
We aim to acknowledge within a few days; TypeMova is maintained by a
small studio, so please allow reasonable time before disclosure.

## Official releases & signing

- Official downloads: https://typemova.web.app and
  https://github.com/iadeshchandra/TypeMova/releases only.
- Release APKs are signed with a private SyncOps Studio release key
  that never enters this repository (CI secrets only). The SHA-256
  certificate fingerprint will be published in `TRADEMARK.md` and on
  the website at first release.
- The committed `debug.keystore` is a **public test key** (password
  `android`) so CI test APKs update in place. Anyone can sign with it;
  a debug-signed APK proves nothing about origin and is never an
  official release.
- Verify every release download against `SHA256SUMS.txt`.

## Secrets

No API keys, service-account files, or release credentials belong in
this repository — the keyboard and extension are bring-your-own-key,
and keys live only on the user's device. `tools/check_secrets.py`
scans tracked files for credential patterns; run it before pushing.
If a real secret ever lands in history, treat it as compromised:
rotate it first, then clean history.
