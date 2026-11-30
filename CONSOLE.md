# Russia Radio — Console State (2026-11-30)

App: **Радио Россия FM Live** · package `com.rs.russiaradio` ·
version 1.0.0 (versionCode 1) · Android (Kotlin/Compose, com.rs.* fleet
template). Status: **BUILT + gate-passed, READY-HELD — NO store submission**
(submission hold, owner's order 2026-11-30).

## ⚠️⚠️ DIASPORA-ONLY — DISTRIBUTION EXCLUSION (owner's hard order)

**RUSSIA MUST BE EXCLUDED as a distribution country on BOTH stores at
submission time** (Google Play AND Apple). This app targets the
Russian-speaking DIASPORA only. Whoever runs the future submission:
set the country list to diaspora markets and EXCLUDE Russia explicitly —
do not ship with "all countries" defaults.

## Firebase — 🔴 BLOCKED ON THE 30-APP PROJECT CAP (owner decision)

Project **sleep-fan-v2** (589528106336) is AT its limit: the console
shows verbatim "You've reached the limit of 30 apps in this project"
(observed live 2026-11-30). Count observed in Project settings →
General: **26 Android apps + 4 Apple apps = 30/30** (the 26 Android
include Romania Radio, registered the same evening). com.rs.russiaradio
could NOT be registered. Owner's call pending: (a) Blaze upgrade +
limit-increase request, (b) permanently delete a genuinely unused app,
(c) a second Firebase project for new apps.
UNTIL THEN: the build ships WITHOUT google-services.json (guarded
no-config path — Analytics/Crashlytics/FCM dark, everything else
works; logcat shows the expected "FirebaseApp initialization
unsuccessful" info line, no crash, no registrar exception). On the
owner's decision: register the app, drop google-services.json in,
rebuild, re-run the registrar/Firebase-init logcat gate + the
resources.pb app-id proof (Ukraine incident rule: verify the config
binds the LIVE app id, not a stale soft-deleted one), bump nothing
else. ~30 min follow-up.

## AdMob — DONE (2026-11-30, ChromeASA on xServer 1)

Publisher **ca-app-pub-8563560653288486** (AppSavvy). App "Радио Россия
FM Live" (internal id 7367285203, Android, not store-linked yet):
**App ID ca-app-pub-8563560653288486~7367285203**.

| Format | Unit ID (…/…) |
|---|---|
| App Open | ca-app-pub-8563560653288486/4655033944 |
| Banner | ca-app-pub-8563560653288486/7496819707 |
| Interstitial | ca-app-pub-8563560653288486/8402707264 |
| Native | ca-app-pub-8563560653288486/5667577768 |
| Rewarded | ca-app-pub-8563560653288486/2090907797 |

Interstitial frequency cap **1 per 5 minutes** set in the console at
creation. All five production IDs wired into AppConfig release slots;
debug slots keep Google's public TEST units; manifest APPLICATION_ID
meta-data set. All five IDs + the app ID verified present in the
release dex; Ukraine's IDs verified absent.

## RevenueCat — DONE + PROBE-PROVEN (2026-11-30)

Full record in RC-KEY.md. App **app987d85fd37**, public key
goog_ombkQxgSUfTrcuBRRIRTufsqbTT, products premium_monthly:p1m +
premium_annual:p1y on the shared "premium" entitlement, offering
"russia premium" (ofrngce43ce49fd), audience aud34b0611a84704da7,
targeting rule **60f3ec4bab ACTIVATED**, SDK probe proves
current_offering_id = "russia premium" with both packages resolving.

## Signing

Keystore `signing/russia-upload.jks` (alias russia-upload) +
signing.properties, generated locally, backed up to Drive folder
"Signing Keys — Android" (1lYMuB30o3bSZkB205ToTNKTsYEb_8LKG):
russia-upload.jks id 1fWlyXmvjyq32G9Hv9N9HQ_iXeRjEbk99,
russia-signing.properties id 15vvScsljnfoS1kuVEXuisysQN3wFi6g_.

## Store records (at the owner's submission turn, on the NEW account)

- Play record for com.rs.russiaradio + subscription products
  premium_monthly / premium_annual (RevenueCat ids p1m / p1y).
- **Country list: diaspora markets, RUSSIA EXCLUDED (see banner above).**
- Listing text: listing/STORE-TEXT.md (RU primary + EN); icon +
  feature graphic in listing/.
- iOS: not built (fleet FM clones are Android-first; iOS follows the
  owner's pacing on the new account).
