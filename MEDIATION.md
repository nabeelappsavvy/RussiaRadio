# AdMob Mediation — integration record

**Status (2026-11-26):** adapters integrated into the template, per
Nabeel's order ("build it in now, signups later"). The network
**account signups have NOT happened yet** — until each network is
signed up and mapped in the AdMob console, it never bids and the app
behaves exactly as AdMob-only. This file is the single record of what
was integrated, the placeholder IDs to fill, and the exact remaining
steps per network.

## What is integrated

All six partners are **bidding** integrations via Google's official
mediation adapters (`com.google.ads.mediation:*`). Bidding adapters
are configured **server-side** (AdMob console → Mediation groups) —
there is no per-network init code in the app; `MobileAds.initialize`
initializes every adapter whose mediation mapping exists. To make
signup-time verification easy, `AdsManager.startSdk` logs one line
per adapter after init (logcat tag `AdsManager`):
`adapter <class>: READY/NOT_READY (<latency/description>)`.

| Network | Adapter artifact | Adapter ver. | Network SDK | SDK ver. | SDK source |
|---|---|---|---|---|---|
| AppLovin | `com.google.ads.mediation:applovin` | 13.7.0.0 | `com.applovin:applovin-sdk` | 13.7.0 | Maven Central (transitive) |
| Unity Ads | `com.google.ads.mediation:unity` | 4.21.0.0 | `com.unity3d.ads:unity-ads` | 4.21.0 | Maven Central (**explicit dep** — Google's Unity adapter POM states "This build does not contain the UnityAds SDK") |
| Liftoff Monetize | `com.google.ads.mediation:vungle` | 7.8.0.0 | `com.vungle:vungle-ads` | 7.8.0 | Maven Central (transitive) |
| Meta Audience Network | `com.google.ads.mediation:facebook` | 6.22.1.0 | `com.facebook.android:audience-network-sdk` | 6.22.1 | Maven Central (transitive) |
| Pangle | `com.google.ads.mediation:pangle` | 8.4.0.5.0 | `com.pangle.global:pag-sdk` | 8.4.0.5 | ByteDance repo (transitive) |
| Mintegral | `com.google.ads.mediation:mintegral` | 17.2.21.0 | `com.mbridge.msdk.oversea:mbridge_android_sdk` | 17.2.21 | Mintegral repo (transitive) |

Extra Maven repositories (in `settings.gradle.kts`, needed only by
the two SDKs that are not on Maven Central):

- Pangle: `https://artifact.bytedance.com/repository/pangle`
- Mintegral: `https://dl-maven-android.mintegral.com/repository/mbridge_android_sdk_oversea`

### GMA SDK version note

`play-services-ads` moved **25.3.0 → 25.5.0** in the same change.
Reason: no current adapter generation was built against 25.3.0
(adapter POMs jump 25.0/25.2 → 25.4.0 → 25.5.0); the adapters above
are built/tested against 25.5.0, and Google's tested pairing is
latest adapters + latest GMA SDK. Same major line, no API changes
in app code.

### Manifest

No network requires publisher-added manifest metadata for the
mediated (AdMob) integration — every network's app ID / key is
entered in the AdMob console's mediation mapping and passed to the
adapter at init. Each SDK's own activities/providers arrive via its
AAR manifest and are merged automatically (verified in the merged
manifest of the verification build — see BUILD-REPORT addendum).

## Placeholder IDs (AppConfig)

`app/src/main/java/com/rs/greeceradio/config/AppConfig.kt`, all
currently `""` (= network inactive):

| Constant | Filled from |
|---|---|
| `MEDIATION_APPLOVIN_SDK_KEY` | AppLovin dashboard → Account → General (SDK Key) |
| `MEDIATION_UNITY_GAME_ID` | Unity Monetization dashboard → the Android game's Game ID |
| `MEDIATION_VUNGLE_APP_ID` | Liftoff Monetize dashboard → Application ID |
| `MEDIATION_META_APP_ID` | Meta Business → Audience Network property / app ID |
| `MEDIATION_PANGLE_APP_ID` | Pangle dashboard → App ID |
| `MEDIATION_MINTEGRAL_APP_ID` | Mintegral dashboard → App ID |
| `MEDIATION_MINTEGRAL_APP_KEY` | Mintegral dashboard → App Key |

`AppConfig.mediationConfigured` flips true once any ID is filled in.
The constants are the in-repo record of what was entered in the
console (and the hook for any future direct-init path); the app does
not gate behaviour on them.

## Signup-time steps (per network — do in this order per app)

Common flow for every network and every fleet app:

1. Create the publisher account + register the app (package
   `com.rs.ukraineradio`; each clone registers its own
   package) and create one ad placement per format we run
   (banner / interstitial / native / rewarded / app-open where the
   network supports it).
2. In the **AdMob console**: Mediation → create/edit the mediation
   group for this app → add the network as a **bidding** source →
   paste the network IDs (app ID / key, placement IDs per format).
3. Record the IDs in `AppConfig` (table above) in the same pass —
   record only, no behaviour change.
4. Append the network's seller lines to `app-ads.txt` on
   appsavvy.ca — see `docs/app-ads-mediation.md` for the exact
   planned lines (the live file is updated only at this step,
   never before the account exists).
5. Ship a build (adapters are already in — nothing to rebuild for
   activation itself) and verify on a real device: AdMob's
   **Ad Inspector** shows the mediation sources per ad unit, and
   logcat shows each adapter `READY` (see above).
6. Repeat per app (Pakistan / FM / UAE inherit the same code via
   the template; each needs its own network-side app registration
   + AdMob mediation group).

Per-network notes:

- **AppLovin** — needs the account **SDK Key** (entered in the
  AdMob mapping) + an AppLovin ad unit per format mapped in the
  console. Business details + payment info at signup.
- **Unity Ads** — needs a Unity organization + project; use the
  **Android Game ID** in the mapping. Test mode stays ON in the
  Unity dashboard until the app is live.
- **Liftoff (Vungle)** — needs the **App ID** + placement reference
  IDs per format.
- **Meta Audience Network** — needs a Meta Business account
  (**business verification is Nabeel's step**) + a FAN property for
  the app; mapping uses placement IDs per format. Meta also
  requires the app to be live on Play for full approval.
- **Pangle** — needs a Pangle account + app (package) approved;
  mapping uses the App ID + slot IDs per format. Pangle demand is
  strongest outside the US/EU — a good fit for the radio fleet's
  geos.
- **Mintegral** — needs the **App ID + App Key** in the mapping +
  placement/unit IDs per format.

## What did NOT change

- Ad formats, slots, frequency rules, AdsGate (premium / rewarded
  window) — untouched. Mediation only adds bidders *behind* the
  same AdMob ad units.
- No network account was created; no live file (app-ads.txt on
  appsavvy.ca) was touched.
- The staged v1.1 AAB was not rebuilt in this pass — final staging
  consolidates mediation + the full-bleed player change together.
