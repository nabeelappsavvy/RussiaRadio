# Changelog — RussiaRadio

Detailed change history for every build/version of this app.
Repo: nabeelappsavvy/RussiaRadio · package com.rs.russiaradio.

## v1.0.0 (versionCode 2) — 2026-12-01 — Subscriptions-policy paywall price fix, READY-HELD

- **Paywall prices FIXED** (Google Play Subscriptions policy — "Currency differences
  with prominent display price", the Pakistan Radio 21.1 rejection; fleet audit
  `PAYWALL-PRICE-AUDIT-2026-12-01.md`): every hardcoded/local fallback price is
  removed from the purchase flow. `AppConfig.FALLBACK_*_PRICE` constants deleted;
  PremiumManager monthly/annual `priceText` is now the store product's own
  formatted localized price (`product.price.formatted`) or blank; the annual
  per-month figure is derived only from the real price, its symbol resolved from
  the product's currency code (never a "$" default), null while the price is
  unavailable; `fallbackOffers()` are price-free and the paywall renders no
  amount while the store price is unavailable.
- versionCode 1 → 2. Not submitted (submission hold) — ready-held.
  Diaspora-only note stands: Russia stays EXCLUDED as a distribution country.

## v1.0.0 (versionCode 1) — 2026-11-30 — FIRST BUILD, ready-held (no submission)

Built by the GQ 1 build lane from the fleet com.rs.* native Kotlin/Compose
template as shipped in Ukraine Radio (freshest sibling), inheriting its fixed
template state: the D1 paywall-Dialog fix, the analytics §3 radio delta
(listening_session / station_switch / paywall_dismissed / rating prompts),
the owned-audience favourites-sync card, the retention scaffolding
(Remote Config, OFF by default), and the guarded no-Firebase-config path.

### Added
- Full Russian catalogue: **70 stations** in 8 Russian sections (Новости и
  разговоры 6 · Поп и хиты 18 · Русские хиты 9 · Рок 8 · Танцевальная 11 ·
  Релакс и джаз 7 · Региональные 8 · Духовные 3), every stream verified from
  qa-box-1 with ICY name checks; mirrors + per-URL bitrates carried.
- Compliance screen applied to the whole bench (prep/compliance-screen.md):
  all Russian state-network / state-propaganda outlets dropped pre-build
  (VGTRK family, Sputnik, Zvezda, Moscow city media, and borderline cases
  under the fleet "if it might be tagged, remove it" rule); commercial
  entertainment music networks kept with reasoning logged.
- Russia identity: package com.rs.russiaradio, app name «Радио Россия FM
  Live», Russian UI throughout, PaywallStrings Russian table (device-locale
  first, Russian market fallback), tricolor flag ribbon + flag-blue
  (#0039A6) / flag-red (#D52B1E) palette, new launcher icon set + listing
  graphics (flat, no gradients).
- DFM partner rail (filter startsWith "DFM"): DFM, DFM Дискач 90-х, DFM
  Russian Dance.
- Console wiring: AdMob app ca-app-pub-8563560653288486~7367285203 with all
  5 production units in the release slots (interstitial console cap
  1/5 min); RevenueCat app app987d85fd37 (key
  goog_ombkQxgSUfTrcuBRRIRTufsqbTT), products premium_monthly:p1m +
  premium_annual:p1y on the shared premium entitlement, offering
  "russia premium", targeting rule 60f3ec4bab ACTIVATED + SDK-probe
  verified; upload keystore generated + backed up to Drive "Signing Keys —
  Android".
- Remote catalogue: primary https://www.appsavvy.ca/radio/ru/stations.json,
  fallback repo nabeelappsavvy/russia-radio-stations (raw stations.json).
- Records: CONSOLE.md (with the prominent DIASPORA-ONLY / RUSSIA-EXCLUDED
  distribution banner), BUILD-REPORT.md, QA-REPORT.md, RC-KEY.md,
  DATA-PLAN.md, listing/STORE-TEXT.md (RU + EN).

### Known open item (not a defect)
- **Firebase not registered**: sleep-fan-v2 is at its 30-app cap
  (26 Android + 4 iOS, observed live). The build ships without
  google-services.json on the template's guarded path (Analytics /
  Crashlytics / FCM dark; no crash; no registrar exception in logcat).
  Registration + rebuild follow the owner's cap decision — see
  CONSOLE.md. The registrar/Firebase-init logcat gate is therefore
  recorded as BLOCKED (not passed, not faked) in QA-REPORT.md.

### Distribution note
DIASPORA-ONLY: Russia is EXCLUDED as a distribution country on both
stores at submission time (owner's hard order). No submission was made —
the AAB is parked ready-held for the owner's new store account.
