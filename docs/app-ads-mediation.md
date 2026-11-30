# app-ads.txt — mediation additions (PLAN — not live)

The live file is https://appsavvy.ca/app-ads.txt (Hostinger). It
currently carries the Google line only. **Do not publish any line
below until the matching network account exists** — an app-ads.txt
line for an account that doesn't exist (or with a placeholder ID)
authorizes nothing and can break the network's verification crawl.

At each network's signup (see MEDIATION.md), append that network's
block. Field 2 is always the account-specific ID — every network's
dashboard hands you the exact lines to paste; the templates below
show the shape + where the exact text comes from. Lines marked
RESELLER blocks are published by the networks themselves and change
over time — always copy the current block from the dashboard rather
than retyping from this file.

Already live (keep, do not duplicate):

```
google.com, pub-8563560653288486, DIRECT, f08c47fec0942fa0
```

## AppLovin — domain `applovin.com`

Copy the exact block from: AppLovin dashboard → Account → General →
App-ads.txt Info. Shape:

```
applovin.com, <AppLovin publisher ID>, DIRECT, f5ab79cb980f11d1
```

(plus any RESELLER lines AppLovin lists in that dashboard block.)

## Unity Ads — domain `unity3d.com`

Copy the seller list from: Unity Monetization dashboard → Setup →
Organization Settings. Shape:

```
unity3d.com, <Unity organization / game ID>, DIRECT, 96cabb5fbdde37a7
```

## Meta Audience Network — domain `facebook.com`

Meta documents its line with the **Business Manager ID** as a
RESELLER relationship; copy the exact line from Meta Business
Settings → Audience Network. Shape:

```
facebook.com, <Meta Business ID>, RESELLER, c3e20eee3f780d68
```

## Liftoff Monetize (Vungle) — domain `vungle.com`

Copy from: Liftoff Monetize dashboard → the app's app-ads.txt /
setup page. Shape:

```
vungle.com, <Liftoff publisher ID>, DIRECT
```

(plus the RESELLER block Liftoff publishes there.)

## Pangle — domain `pangleglobal.com`

Copy from: Pangle dashboard → App → app-ads.txt info. Shape:

```
pangleglobal.com, <Pangle account ID>, DIRECT
```

(plus the partner RESELLER blocks Pangle publishes there.)

## Mintegral — domain `mintegral.com`

Copy from: Mintegral dashboard → App → app-ads.txt page. Shape:

```
mintegral.com, <Mintegral publisher ID>, DIRECT
```

(plus Mintegral's published RESELLER list — it is long; paste the
whole current block.)

## After publishing

1. Re-fetch https://appsavvy.ca/app-ads.txt and confirm the new
   lines are byte-exact (no smart quotes, no trailing spaces).
2. Each network's dashboard re-crawls within ~24h; confirm the
   "app-ads.txt verified" state per network.
3. One file serves the whole fleet (all apps share the appsavvy.ca
   developer domain) — the per-network publisher IDs above are
   account-level, so the same lines authorize every fleet app
   registered under the same network accounts.
