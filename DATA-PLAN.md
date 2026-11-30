# Russia Radio — Data Plan (written before the analytics/capture code, per brief)

App: **Радио Россия FM Live** · package `com.rs.russiaradio` · Android, fleet FM clone.
Standard: `~/workspace/apps/ANALYTICS-STANDARD.md` (base set §1–§2 + radio delta §3).
Staging state: Russia ships with real AdMob app + units in release slots (Google
TEST units in debug) and RevenueCat app + offering live with the targeting rule
ACTIVE and probe-proven. **Firebase is the one open item**: the sleep-fan-v2
project is AT its 30-app cap (26 Android + 4 iOS, observed live 2026-11-30), so
com.rs.russiaradio could not be registered — the build ships WITHOUT
google-services.json (the template's guarded no-config path: Analytics,
Crashlytics and FCM stay dark, everything else works). Registration + a rebuild
follow the owner's cap decision (Blaze + limit increase / remove an unused app /
second project). The §3 radio delta was inherited from the Ukraine/Morocco
template at build time, so the event wiring is complete from v1.0.

## 1. Event map (what fires, where, with which params)

Base set (inherited from the template, already wired):
`app_open` (MainActivity) · `station_play` (name, category) · `station_favourite_add` /
`station_favourite_remove` · `sleep_timer_set` (minutes) · `stream_error` (station, language,
outcome: recovered_same_url / recovered_mirror / station_failed, attempts) · `ad_loaded` /
`ad_shown` (format) · `rewarded_watch` / `rewarded_unlock` · `paywall_view` · `plan_selected`
· `subscribe_tap` · `purchase_result` · `restore_tap` · `custom_station_add` ·
`feedback_submit`.

Radio delta §3 — inherited from the Morocco/Ukraine template:
- `listening_session` — station_name, minutes_listened, switches. Fired by RadioService
  when a continuous listening stretch ends (user pause/stop, station abandoned, service
  destroy) after ≥ 30 s of actual playing time. Switches = station changes inside the
  stretch. This is the retention/engagement truth event for radio.
- `station_switch` — from_station, to_station. Fired on every queue transition where the
  station identity changes (skip, tap, failover-skip). Powers the "what do people skip
  away from / toward" read.
- `paywall_dismissed` — source, seconds_on_screen. Paywall.kt records open time on
  `paywall_view`; dismiss (close, back, scrim) fires this. Funnel completion for the
  paywall: view → plan_selected → subscribe_tap → purchase_result / dismissed.
- `rating_prompt_shown` / `rating_prompt_answered` (answered = rated / later / dismissed).
- Audience card events (see §4): `audience_card_shown`, `audience_email_submit`
  (no email value in params — ever), `audience_card_dismissed`.

User properties (set once / on change): `lifetime_opens` (incremented per app_open
session), `install_cohort_week` (ISO week of first open, set once), `favourite_count`,
`is_premium`, `country` = "RU" (static per clone — fixed for Russia; the template
carried Morocco's "MA"), `ui_language` = "ru".

## 2. Remote Config keys (baked defaults in remote_config_defaults.xml)

- `interstitial_min_interval_seconds` = **180** (standing ads rule 2026-11-29:
  1 interstitial per 3 minutes default; Grant tunes per app from data). Enforced in
  AdsManager.tryShowInterstitial with logged skips.
- `retention_enabled` = **false** + per-stage retention copy keys (day-2/5/10) —
  Russian DRAFT copy only; push copy never sends without Nabeel's approval
  (retention launch gate).
- Template keys inherited unchanged (paywall/placement switches).

## 3. Ads measurement

Formats shipped (inventory also in BUILD-REPORT.md): anchored-adaptive **banner** (Home,
above mini player), **native card** (station list flow), **native square** (full-bleed
in the player — the template's square surface; no separate standard MREC banner unit
exists in the template, flagged in BUILD-REPORT), **interstitial** (station-tap hook,
180 s RC-gated cadence; console frequency cap 1/5 min also set), **app open** (cold
start), **rewarded** (Premium Hour hook: watch → 60 min ads off). Full-screen formats
+ app-open are PRELOADED at SDK init (post-consent) and re-preloaded after every
show/dismiss/failure; banner/native load into their reserved slots at composition
(slot space reserved before load, no layout jump). `ad_loaded`/`ad_shown` per format
give the fill/show truth for the pre-submission test-ad gate.

## 4. Owned-audience lever — design note (Nabeel, 2026-11-29)

Goal: an owned email list (tips + our other apps) built from inside the app,
**effortless and never blocking use**.

Design (as implemented in this build — the template made it cheap):
- A single dismissible card on Home, below the favourites rail: headline frames it as
  **favourites sync**, one email field, one button. Optional contact only — no name
  required, no account, no password.
- Shows only after the user has ≥ 1 favourite (the sync framing is then true) and
  never again after submit or dismiss (local flag). Never a dialog, never a gate:
  playback, favourites and every feature work identically without it.
- Consent line under the field (Russian): consent covers tips + our other apps,
  per Nabeel's wording rule.
- Storage: Firestore collection `audience`, write-only client access (same pattern
  as the feedback sender): fields `app` = "russia_radio", `email`, `consent` = true,
  `source` = "favourites_sync_card", `created_at`. No read-back, no email value in
  analytics params. While Firebase is dark (this build), submissions queue locally
  and the card thanks the user identically — registration lights it up.
- Grant (CRO) owns lever research/rollout decisions; this build ships the Russia
  instance behind the same guarded pattern as feedback.

## 5. Language scope call

Fleet clones ship ONE UI language. Russia ships **Russian-primary UI**
(every Compose string translated at build time; section names in Russian
per prep). The paywall follows the DEVICE-LANGUAGE RULE via PaywallStrings
(Russian + English tables, device locale first, Russian market fallback).
Station names stay as published.

## 6. Privacy

In-app **Privacy** and **Terms** rows (Home footer, tappable) →
https://www.appsavvy.ca/privacy.html and /terms.html — fleet audit fix.
No recording feature exists anywhere in the app (standing rule; bundle-checked).
Catalogue: bundled stations.json is the runtime source; remote refresh +
fallback both point at Russia's own catalogue locations only
(appsavvy.ca/radio/ru + nabeelappsavvy/russia-radio-stations).
