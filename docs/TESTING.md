# Testing TypeMova on your phone (easy way)

One link, always the newest test build:

**https://github.com/iadeshchandra/TypeMova/releases/download/test-latest/TypeMova-test.apk**

Open it on your phone → download → tap the file → **Install**.
First time only, Android asks to allow installs from your browser:
tap **Settings → Allow from this source → back → Install**.
Then open TypeMova and follow the setup wizard
(enable keyboard → select it → pick your language → type `kemon acho`).

Other test files on the same
[test-latest release](https://github.com/iadeshchandra/TypeMova/releases/tag/test-latest):

- `TypeMova-offline-test.apk` — Offline flavour (no internet permission)
- `TypeMova-GIF-plugin-test.apk` — optional GIF plugin
- `SHA256SUMS.txt` — checksums

## Updating

Download the same link again and install over the old one.
Your settings, learned words and clips stay. This works because every
test APK is signed with the same pinned **debug** key
(`debug.keystore` in the repo root, password `android`).

> **Security note:** that debug key is public on purpose — anyone can
> sign a test APK with it, so a test APK proves nothing about who
> built it. It is used **only** for debug/test builds, never for a
> release. Release builds use a secret key that is never committed.
> Only download test APKs from this repository's releases page.

## If install fails

- "App not installed" / signature conflict: an older build signed
  with a different key is on the phone — uninstall TypeMova once,
  then install the test APK. Future updates will work in place.
- Tell us: phone model, Android version, exact error text or a
  screenshot — https://github.com/iadeshchandra/TypeMova/issues

## বাংলা (সংক্ষেপে)

ফোনে উপরের লিংক খুলুন → ডাউনলোড → ফাইলে ট্যাপ → **Install**।
প্রথমবার Android অনুমতি চাইলে **Settings → Allow from this source**
চালু করে আবার Install করুন। তারপর TypeMova খুলে সেটআপ শেষ করুন,
`kemon acho` লিখে দেখুন। আপডেটের জন্য একই লিংক আবার ডাউনলোড করে
আগেরটার উপরেই ইনস্টল করুন — সেটিংস ও শেখা শব্দ থেকে যাবে।
