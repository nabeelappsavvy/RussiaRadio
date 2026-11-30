# Russia Radio — Emulator QA Report (qa-box-1: qa_pixel + qa_tablet)

- **Date:** 2026-11-30 (Asia/Qatar)
- **Build under test:** the shipped AAB
  (`release/russia-radio-1.0.0.aab`, md5
  `32318993b53972c04cc44e9f4bc72914`, versionCode 1) converted with
  bundletool to a universal APK and installed fresh on both AVDs.
- **Devices:** qa_pixel (phone, 1080×2400) for the first session;
  qa_tablet (2560×1600) for the main session — qa_pixel was under the
  Product Scanner agent's active QA session mid-run (the brief's
  dedicated-AVD rule), so the remaining gates moved to the tablet,
  which also covers the tablet form factor.
- **Method:** fresh install, cold start, real taps; playback proven
  by the Media3 media session (active=true) + LIVE badge + EQ
  animation, not by screenshots alone.

## Gates

1. **Cold first-open — PASS.** Fresh install → the complete Russian
   home UI is the first frame (header, search, tricolor ribbon, DFM
   rail, regional rail); no gate, no error, no blocking dialog
   (qa/r1-cold-open.png). Warm cold-starts: 4.2 s (phone) / 3.4 s
   (tablet) to MainActivity on the shared box.
2. **Playback, both codecs — PASS.** DFM (AAC) plays: Media3 session
   active, LIVE badge, pause state (qa/r2, qa/s1). Наше Радио (MP3)
   plays the same way (qa/t14-nashe-player.png). Station groups were
   walked on device: DFM rail, regional rail, and the «Все станции»
   list through Новости / Поп и хиты / Русские хиты / Рок /
   Танцевальная / Духовные; the in-app catalogue badge reads **70**.
3. **Favourites survive force-stop — PASS.** DFM favourited in the
   player → force-stop → relaunch: «Избранное» still lists DFM
   (count 1, red heart) and «Недавно слушали» carries it
   (qa/t5-tablet-persistence.png).
4. **Owned-audience card — PASS.** After the first favourite the
   favourites-sync card renders in full Russian (headline, email
   field, «Синхронизировать» button, the tips + our-apps consent
   line, dismiss ×) and never blocks use (qa/t5, qa/t16).
5. **Paywall localization — PASS (en + ru).** en-US device locale →
   the full English table (benefits, Annual $19.99/yr, Monthly
   $2.99/mo, SUBSCRIBE, renewal + restore lines —
   qa/t6-paywall-en.png). ru-RU app locale → the full Russian table,
   word-for-word the shipped PaywallStrings RUSSIAN table
   (qa/t7-paywall-ru.png). Clean presentation, no stray template
   text. The phone-form Dialog presentation is the template's D1 fix,
   inherited unchanged (gate-proven on the Ukraine sibling); it was
   not re-run on qa_pixel because that AVD was in another agent's
   active session.
6. **Ads SHOW in the release build — PASS for banner, native (list
   card + player surface), interstitial, rewarded.** Banner renders
   real creatives anchored on Home (phone + tablet). Native card
   renders in the station-list flow and the native surface renders
   in the player with video creative (qa/t4). Interstitial shows on
   the station-tap hook three times (qa/r2-player-dfm.png, qa/s2,
   qa/t13). Rewarded shows from the «Слушайте 1 час без рекламы»
   card at the bottom of Home (qa/t19-end.png → qa/t20-rewarded.png).
   Creatives carry the "Test Ad / Тестовое объявление" label because
   the AdMob app is not store-linked yet — the standard ready-held
   state; all five production unit IDs are in the release dex
   (bundle proof) and the formats load + show end-to-end.
   **App Open — not isolated:** the unit is created, wired and
   preloaded by the template, and full-screen AdActivity shows were
   observed repeatedly, but each was attributable to the
   interstitial/rewarded hooks; no cold start in this session
   presented an app-open ad. Re-verify at submission QA, when the
   app is store-linked and fill is real.
7. **Registrar / Firebase logcat gate — BLOCKED (by the project
   cap, not by the build).** The build ships without
   google-services.json because sleep-fan-v2 is at its 30-app limit
   (CONSOLE.md), so the positive-Firebase-init half of the gate
   cannot run. What the logcat DOES prove for this AAB: **zero**
   FATAL / AndroidRuntime crashes, **zero** registrar
   NoSuchMethodException across both sessions; the only Firebase
   line is the expected guarded "FirebaseApp initialization
   unsuccessful" info. The full gate (0 exceptions + positive
   Crashlytics/Firebase init + resources.pb app-id proof) runs on
   the rebuild that follows the owner's cap decision.
8. **Bundle proofs — PASS.** stations.json inside the AAB = 70;
   manifest has NO RECORD_AUDIO (no recording feature exists);
   package com.rs.russiaradio, versionCode 1, targetSdk 36; all five
   Russia ad unit IDs + the RC key + the AdMob app ID present in
   dex; Ukraine's IDs/key absent. R8 mapping assertions are N/A —
   the fleet template builds with minify off (same as the shipped
   siblings); the registrar risk class is covered by gate 7's
   logcat read once Firebase lands.
9. **Tablet layout — PASS.** Home, rails, list, player, native
   surface and paywall all render correctly at 2560×1600 landscape;
   the regional rail shows all 8 stations in one row; nothing is a
   stretched phone UI (qa/t1–t20 set).
10. **Retention push — OFF as shipped.** Remote Config default
    retention_enabled=false with Russian DRAFT copy only; nothing
    can send without the owner's approval (fleet launch gate).

## Notes

- The emulator's own System UI threw one ANR dialog during the
  tablet cold boot (box load >13 with two emulators + a sibling
  build running) — an environment artifact, dismissed with Wait;
  the app itself never ANR'd or crashed in either session.
- Screenshots: qa/r1–r4 (phone session), qa/s1–s3, qa/t1–t22
  (tablet session) in this tree's qa/ folder.
