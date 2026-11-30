# Радио Россия FM Live (Android)

Russian live radio app for Android, built for the Russian-speaking
**diaspora**. Package **`com.rs.russiaradio`**. Built from the fleet
radio template (Philippines/Morocco/Ukraine lineage, 2026-11-30) —
same player, premium and ads architecture, fully rebranded and
localised in Russian, with Russia's own home design (DFM dance-network
rail + «Станции твоего города» regional rail). **ANDROID-FIRST** — no
iOS variant in this pass.

> **DISTRIBUTION: DIASPORA-ONLY.** Russia is EXCLUDED as a
> distribution country on both stores at submission time (owner's
> hard order). See CONSOLE.md.

- **Stations**: 70 at launch (Новости и разговоры 6 · Поп и хиты 18 ·
  Русские хиты 9 · Рок 8 · Танцевальная 11 · Релакс и джаз 7 ·
  Региональные 8 · Духовные 3), served live from the companion
  neutral-host bundle (`https://www.appsavvy.ca/radio/ru/stations.json`);
  the app caches last-good and bundles a snapshot in
  `app/src/main/assets/stations.json`. Fallback feed:
  `nabeelappsavvy/russia-radio-stations`. Every stream was verified
  from a QA box with ICY name checks; the catalogue passed the fleet
  compliance screen (state-network propaganda outlets dropped — see
  BUILD-REPORT.md + prep/compliance-screen.md in the build tree).
- **Monetisation**: AdMob (banner, native card + native square,
  interstitial, app open, rewarded) with production units wired;
  RevenueCat premium (monthly/annual) with the targeting rule ACTIVE
  and probe-verified. Firebase registration is pending the
  sleep-fan-v2 30-app cap decision (CONSOLE.md) — the build runs the
  template's guarded no-config path until then.
- **Status**: v1.0.0 built + gate-passed 2026-11-30, **ready-held** —
  no store submission (submission hold). Records: CONSOLE.md,
  BUILD-REPORT.md, QA-REPORT.md, RC-KEY.md, DATA-PLAN.md,
  CHANGELOG.md; listing drafts in `listing/`.
