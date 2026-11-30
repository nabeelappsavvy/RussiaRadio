# Russia Radio (Радио Россия FM Live) — Build Report

Package: com.rs.russiaradio · Built 2026-11-30 on qa-box-1
(GCP QA box) · Status: **READY-HELD — no store submission**
(submission hold). **DIASPORA-ONLY: Russia is EXCLUDED as a
distribution country on both stores at submission time** (owner's
hard order — see CONSOLE.md banner).

## Deliverable

- **AAB**: `release/russia-radio-1.0.0.aab`
- **md5**: `32318993b53972c04cc44e9f4bc72914`
- versionName **1.0.0** · versionCode **1** · minSdk 26 · targetSdk **36**
- Signed with the app upload key (`signing/russia-upload.jks`, backed
  up to Drive "Signing Keys — Android").
- Template: the fleet com.rs.* native Kotlin/Compose radio template as
  shipped in Ukraine Radio (freshest sibling) — D1 paywall-Dialog fix,
  analytics §3 delta, audience card, retention scaffolding inherited.

## Catalogue — 70 stations, every stream box-verified

Bench built from radio-browser (country pull, 1,000 entries + targeted
name searches); candidates carried in prep/candidates.json. **Every
stream verified from qa-box-1** (never from the VM — fleet rule):
single-shot curl, alive = audio content-type + bytes, redirect targets
probed and adopted, **ICY name check** on every included feed
(prep/verification-results.json + verification-results2.json).
70 stations ship in 8 Russian sections: Новости и разговоры 6 ·
Поп и хиты 18 · Русские хиты 9 · Рок 8 · Танцевальная 11 · Релакс и
джаз 7 · Региональные 8 · Духовные 3. Mirrors + per-URL bitrates
carried in stations.json. DFM rail (DFM, DFM Дискач 90-х, DFM Russian
Dance) uses the template partner-rail slot.

Verification drops: Love Radio (all feeds dead/403 from the box, no
verified replacement), Шансон Плюс (ICY identifies as "Radio Sfera
Music" — name mismatch), Радио Мегаполис Moscow entry (ICY = Samara
feed; the Samara identity ships once, in Региональные).

## Compliance screen (mandatory fleet rule) — prep/compliance-screen.md

Every candidate screened in English + Russian script +
transliterations for extremist/designated risk and for state-network
propaganda (the fleet's Ukraine-bench precedent). **Dropped
pre-verification, with reasons logged**: the whole VGTRK family
(Вести FM, Радио России, Радио Маяк, Радио Культура, Радио Юность,
Радио Орфей), Радио Sputnik, Радио Звезда (MoD), Москва FM / Радио
Москвы, Известия ТВ, Радио МИР, Говорит Москва (borderline), Радио
«Комсомольская правда» (borderline), Радио Крым (occupation media).
Kept with reasoning: commercial ENTERTAINMENT music networks
(Gazprom-Media / EMG / RMG music formats — music, not news
propaganda), mainstream Orthodox stations (Вера, Радонеж, Образ),
independent online talk (Эхо). Borderline test applied throughout:
"if you think the name is going to be tagged then remove them."

## Identity / design

Russian UI throughout (PaywallStrings Russian table, device-locale
first → Russian market fallback). Palette: flag blue #0039A6 + flag
red #D52B1E, gold reserved for Premium; tricolor flag ribbon; new
launcher icon (broadcast arcs + red centre dot on flag blue) in all
densities + adaptive; listing icon-512 + 1024×500 feature graphic
(flat, no gradients) in listing/.

## Ads inventory (fleet standard)

Release slots carry the production units (CONSOLE.md): anchored
banner (Home, above mini player), native card in the station flow +
native square in the player (the template's square surface — no
separate standard MREC banner unit exists in the template; standing
flag, same as siblings), interstitial (station-tap hook; RC cadence
default 180 s + console cap 1/5 min), app open (cold start), rewarded
(Premium Hour). Full-screen formats + app-open PRELOADED after the
first frame; interstitial SHOW proven on device (QA-REPORT.md).
Recording: **no recording feature exists; RECORD_AUDIO absent from
the shipped manifest (bundle-checked).**

## Console state

AdMob DONE, RevenueCat DONE + probe-proven, keystore backed up —
CONSOLE.md / RC-KEY.md. **Firebase BLOCKED**: sleep-fan-v2 at its
30-app cap (26 Android + 4 iOS observed live) — build ships without
google-services.json on the guarded path; registration + rebuild
follow the owner's cap decision (CONSOLE.md has the options).

## Source of truth

Repo **nabeelappsavvy/RussiaRadio**, tag **v1.0.0** (final source +
configs + this record set). Fallback feed:
**nabeelappsavvy/russia-radio-stations** (stations.json live at the
exact FALLBACK_URL wired in the app).
