# TypeMova Donations — Decision Brief

TypeMova is 100% free, open source (GPL-3.0), no paywall, no ads —
forever. Donations are voluntary support, never a purchase. Status today:
**no donation channel is live**, and none should be linked until money
can actually reach the owner cleanly. This brief compares the realistic
options for a developer based in **Bangladesh** and recommends an order.

> Fees, eligibility and payout rules change. Figures below are the
> commonly published terms at writing and are labelled **verify at
> signup** — confirm each on the platform's own pages before committing,
> especially anything touching Bangladesh payout eligibility.

## The Bangladesh payout reality (the deciding factor)

- **PayPal is not available in Bangladesh** (no ordinary PayPal account /
  receiving). Any platform whose only payout rail is PayPal is a dead end
  for direct receipt — this knocks out or complicates several options
  below.
- **Wise / Payoneer:** the owner's account details are still pending
  (open owner-hand item). Once a Wise/Payoneer account with USD/EUR
  receiving details exists, several platforms can pay into it as a bank
  transfer. Until then, there is nowhere clean for money to land.
- **Bank wire to Bangladesh** is possible on some platforms but often has
  high minimums/fees; small donations would be eaten by transfer costs.
- Tax/record-keeping: donation income is still income. Keep platform
  payout reports; the owner's e-TIN exists and past filings were lawful
  at ৳0 below threshold — revisit with an accountant if donations become
  material. (Not tax advice.)

## Options compared

### 1. GitHub Sponsors
- **What:** sponsor button on the repo/profile; monthly or one-time.
  Perfect audience fit — the repo is where users and developers already
  are; zero extra marketing surface.
- **Fees:** GitHub currently takes **0% platform fee** on Sponsors for
  individual developers (payment processing is covered by GitHub —
  verify at signup; terms have historically been generous).
- **Payout problem:** Sponsors pays out via **Stripe Connect**, and
  Stripe's supported-country list has historically **not included
  Bangladesh** for direct accounts. **Verify current eligibility at
  signup** — if BD is still unsupported, Sponsors cannot pay the owner
  directly, and using another person's/country's Stripe account would
  violate terms and create tax/ownership mess. Do not do that.
- **Verdict:** first choice *if* BD payout is supported when checked;
  otherwise parked until it is. Checking eligibility costs nothing and
  should be step one.

### 2. Open Collective
- **What:** transparent collective page; one-time/monthly contributions,
  public budget. Strong fit for open-source credibility (upstream
  LeanType uses it, so the audience knows the pattern).
- **Fees:** platform fee commonly **~10%** when using a fiscal host
  (host fee + platform fee combined varies by host), plus payment
  processing (~3% + fixed) — verify the exact stack with the chosen host.
- **Payout:** money is held by a **fiscal host** (e.g. Open Source
  Collective / other hosts) and paid out against expense claims via bank
  transfer / Wise-type rails — this structure can work for hosts
  supporting international payouts, including to Bangladesh, **subject to
  the specific host's policies (verify before joining)**. The fiscal-host
  model also means funds are the collective's, spent on project expenses,
  not personal income — clean for project costs (domains, store fees,
  devices), less flexible as personal support.
- **Verdict:** the most credible *project-fund* option that can plausibly
  pay into BD via a host. Best if donations should visibly fund TypeMova
  costs.

### 3. Ko-fi
- **What:** simple tip jar / memberships page; very low friction for
  supporters, popular with indie creators.
- **Fees:** **0% platform fee** on one-time tips in the free tier
  (Ko-fi Gold/subscription changes this), payment processor fees apply —
  verify at signup.
- **Payout problem:** Ko-fi pays via **PayPal or Stripe** — both blocked
  or doubtful for a Bangladesh-based receiver today (PayPal unavailable
  in BD; Stripe country support as above). Verify at signup, but expect
  this to be unusable until payout rails change.
- **Verdict:** lovely UX, wrong rails for BD right now. Revisit if/when
  Stripe/PayPal availability changes.

### 4. Liberapay
- **What:** recurring-only donations, built for free-software creators;
  no platform fee by design (they run on donations themselves).
- **Fees:** **0% platform fee**; payment processing via Stripe/PayPal is
  passed through (roughly a few percent depending on method/country —
  verify).
- **Payout problem:** same rails issue — Liberapay pays out through
  Stripe/PayPal accounts, so Bangladesh receipt faces the same
  eligibility wall. Verify at signup.
- **Verdict:** ideologically perfect for GPL software, practically gated
  by the same payout problem.

### Also considered, briefly
- **Direct Wise/Payoneer link or bank details in README:** zero platform
  fee and works once accounts exist, but publishing personal payment
  details invites fraud/chargeback confusion, looks unprofessional, and
  gives supporters no receipt/recurring option. At most a quiet interim
  line for people who ask — not the public channel.
- **Local BD rails (bKash/Nagad personal):** fine for Bangladeshi
  supporters who ask privately; not an international donation channel,
  and publishing a personal mobile-money number publicly is a spam/fraud
  magnet. Do not put it in the README.
- **Crypto:** possible but tiny audience for this user base, volatility +
  record-keeping pain, and conversion to BDT still needs an off-ramp.
  Skip unless supporters demand it.

## Recommendation

1. **This week (owner, 15 min):** check GitHub Sponsors eligibility for a
   Bangladesh-based developer on GitHub's own Sponsors/Stripe Connect
   pages. If BD payout is supported → **GitHub Sponsors is the primary
   channel** (0% fee, repo-native). If not, do not force it.
2. **In parallel:** finish the pending **Wise/Payoneer** setup — every
   viable route gets easier with USD/EUR receiving details in hand.
3. **If Sponsors is blocked:** open **Open Collective** under a fiscal
   host that confirms Bangladesh payouts in writing, framed honestly as
   the TypeMova project fund (store fees, test devices, domains). This is
   the recommended fallback and may even be worth running alongside
   Sponsors later for transparency.
4. **Skip Ko-fi/Liberapay for now** purely on payout rails; re-check
   yearly or when Stripe/PayPal BD status changes.
5. **Interim (until a channel is live):** README and release notes say
   exactly what they say today — donations channel being set up, best
   support is bug reports/language packs/sharing. No placeholder links,
   no personal payment details, no dead buttons. The repo's sponsor
   button (`.github/FUNDING.yml`) is added only when a real channel
   exists — an empty/broken funding link costs more trust than none.

## Owner decisions needed

- Sponsors eligibility check result (step 1) — then approve primary
  channel.
- Wise/Payoneer details completion (already an open owner-hand item).
- If Open Collective: approve fiscal-host choice + fee stack after their
  written BD-payout confirmation.
- Donation framing: personal support vs project fund (affects platform
  choice and tax treatment — accountant's word if amounts grow).


## Decision (2026-12-19)

Owner delegated the choice. Decided order: (1) check GitHub Sponsors eligibility for Bangladesh; if eligible, Sponsors is primary (0% fee). (2) Finish Wise/Payoneer details (owner-hand, already open). (3) Open Collective as fallback/alongside. Until a channel is live and verified, no donation links, no FUNDING.yml, no personal payment details anywhere. Account creation itself is owner-hand.
