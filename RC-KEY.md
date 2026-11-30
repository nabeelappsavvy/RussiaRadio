# Russia Radio — RevenueCat (DONE 2026-11-30)

Project projc51ffe9f (shared AppSavvy project).

- **App**: "Russia Radio" — **app987d85fd37** (play_store,
  com.rs.russiaradio)
- **Public SDK key**: `goog_ombkQxgSUfTrcuBRRIRTufsqbTT`
  (wired in AppConfig.REVENUECAT_API_KEY)
- **Products** (both ACTIVE):
  - **prod2fd2bea07c** = `premium_monthly:p1m`
  - **prodfd8594cb6d** = `premium_annual:p1y`
- **Entitlement**: shared "premium" (**entlf11f42ec5a**) — both
  products attached (POST attach_products → 200, verified).
- **Offering**: "russia premium" (**ofrngce43ce49fd**, display
  "Russia Premium")
  - $rc_monthly = **pkge82f83015fc** (position 1) → premium_monthly:p1m
  - $rc_annual = **pkge915aadbc64** (position 2) → premium_annual:p1y
  - Package attach used the v2 body {"products": [{"product_id",
    "eligibility_criteria": "all"}]} → 200, verified by GET.
- **Audience**: "Russia Radio" (**aud34b0611a84704da7**) —
  appConfigName is "Russia Radio".
- **Targeting rule**: **60f3ec4bab** ("Russia Radio - russia
  premium", legacy type, fallback offering ofrngce43ce49fd) —
  created INACTIVE by the API (fleet rule), then **ACTIVATED**
  (POST {"state":"active"} → state "active" verified).
- **SDK probe proof** (2026-11-30): GET
  /v1/subscribers/russia-probe-20261130/offerings with the app's
  public key + X-Platform: android →
  `current_offering_id = "russia premium"`, packages resolve
  $rc_monthly → premium_monthly / p1m, $rc_annual → premium_annual /
  p1y. ✅

Play-side products (premium_monthly / premium_annual in Play
Console) are created at submission time on the owner's new account;
until then the paywall renders with the $2.99 / $19.99 fallback
prices and purchases stay inert — the standard ready-held state.
