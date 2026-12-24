# How you control the TypeMova website

Plain words, for Adesh. The live site is **https://typemova.web.app**.

## The one idea

The website is not edited inside Firebase. The website **is** the `website/`
folder in the GitHub repo (`iadeshchandra/TypeMova`). Firebase only serves
(publishes) whatever is in that folder.

```
edit files in repo website/  →  push to main  →  auto-deploy runs  →  live in ~1 minute
```

## How an update happens

1. You say what should change (new feature, new price — there is none, new
   screenshot, new words). Muse edits the files in `website/`.
2. The change is pushed to the repo's `main` branch, with your approval tap.
3. GitHub automatically runs the **Deploy website** workflow
   (`.github/workflows/deploy-website.yml`) whenever `website/**` or
   `firebase.json` changes.
4. About a minute later, typemova.web.app shows the new version. No Firebase
   console visit needed.

You never edit HTML yourself unless you want to. Your job stays:
**Approve / Change / Stop**.

## Will it update with future features?

Yes — but not by magic. The site only says what we write in it. So every
release carries a small website checklist (below). When a feature ships in
the app, the same push (or the next one) updates the site words. That is the
system: **feature ships → site words ship with it.**

### Per-release website checklist

- [ ] Home page feature cards match what actually shipped (no promised-but-unbuilt features).
- [ ] Download page: version number, flavour files, checksum note, honest limits.
- [ ] FAQ: anything testers keep asking.
- [ ] Privacy page: only if data behaviour changed (new provider, new permission).
- [ ] Screenshots/OG image if the app's look changed.
- [ ] Donate page: only when a donation channel is live and verified — never a fake link.
- [ ] After deploy: open typemova.web.app and look at it (phone + desktop).

## What Firebase console is for

Only two things:

- **Hosting releases / rollback:** console → project `typemova` → Hosting.
  If a bad deploy ever goes live, pick the previous release and roll back.
  (Fixing forward with a new push is usually cleaner.)
- **The deploy secret:** the auto-deploy uses a service-account key stored
  as the GitHub secret `FIREBASE_SERVICE_ACCOUNT_TYPEMOVA`. It lives in
  GitHub repo Settings → Secrets, never in chat, never in the repo.

There is **no app** registered in the Firebase project, and none is needed.
The keyboard core stays offline; Firebase only hosts this static website on
the free Spark plan ($0).

## If the secret ever needs rotating

1. Firebase console → ⚙ Project settings → Service accounts →
   Generate new private key (downloads a JSON file).
2. GitHub repo → Settings → Secrets and variables → Actions →
   `FIREBASE_SERVICE_ACCOUNT_TYPEMOVA` → update value with the JSON contents.
3. Delete the downloaded JSON from your device. Tell Muse "secret rotated"
   and the next deploy proves it works.
4. Old keys can be revoked in Google Cloud console → IAM → Service accounts.

## What the site is made of

Plain HTML + one CSS file. Zero JavaScript, zero analytics, zero trackers,
zero external requests — the privacy promise includes the website itself.
Logo: `website/assets/logo.png` (the real Keycap-T). Studio link:
https://syncopsstudio.web.app.
