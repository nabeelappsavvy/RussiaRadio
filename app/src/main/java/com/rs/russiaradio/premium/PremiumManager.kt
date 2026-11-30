package com.rs.russiaradio.premium

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Offerings
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import com.revenuecat.purchases.getCustomerInfoWith
import com.revenuecat.purchases.getOfferingsWith
import com.revenuecat.purchases.purchasePackageWith
import com.revenuecat.purchases.restorePurchasesWith
import com.rs.russiaradio.BuildConfig
import com.rs.russiaradio.ads.AdsGate
import com.rs.russiaradio.config.AppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Plan { MONTHLY, ANNUAL }

/** Terminal state of a purchase attempt — kept distinct for funnel analytics. */
enum class PurchaseResult { SUCCESS, CANCELLED, FAILURE, NOT_CONFIGURED }

/** Everything the paywall renders for one plan.
 *  [priceText] is ALWAYS the store product's own formatted, localized
 *  price — or BLANK while the store product is unavailable. No price is
 *  ever invented locally: a hardcoded amount next to the Play cart's
 *  localized price is a Subscriptions-policy violation (the Pakistan
 *  Radio 21.1 rejection, 2026-12-01). */
data class PlanOffer(
    val plan: Plan,
    val priceText: String,          // store-formatted price, "" while unavailable
    val periodText: String,         // "/month" / "/year"
    val perMonthText: String?,      // per-month equivalent for annual, from the real price
    val badge: String?,             // "Best Value — save 44%" for annual
    val trialText: String?,         // "Try free for 3 days" when a real trial exists
    val pkg: Package?               // null until the store products exist
) {
    /** The price/trial line under the paywall title, for the selected plan. */
    val headlineLine: String
        get() {
            val s = PaywallStrings.current()
            return when {
                trialText != null && priceText.isNotBlank() ->
                    s.headlineTrial(trialText, "$priceText$periodText")
                priceText.isNotBlank() -> s.headlineSubscribe("$priceText$periodText")
                trialText != null -> trialText
                else -> s.headlinePlain
            }
        }

    val buttonText: String
        get() = if (trialText != null) PaywallStrings.current().buttonTrial
        else PaywallStrings.current().buttonPlain
}

/**
 * RevenueCat wrapper — the same shape as Sleep Fan's PremiumManager.
 * The Russia app's public API key lives in
 * [AppConfig.REVENUECAT_API_KEY] (RC app appfdf84966bb, wired
 * 2026-11-30), so the SDK configures on launch and purchases/restores
 * run live. Safety net: if the key were
 * ever blank the SDK is NEVER configured (configuring with a blank key
 * crashes), purchases answer [PurchaseResult.NOT_CONFIGURED], restores
 * answer "not set up yet", and the paywall renders its price-free state
 * (plan cards without amounts — never an invented price) and the whole
 * premium surface stays alive and testable (via the
 * debug QA unlock) with zero dead ends.
 *
 * The entitlement drives [AdsGate.setPremium] — premium = every ad
 * format off, through the one gate, no parallel logic anywhere.
 */
class PremiumManager(context: Context) {

    private val appContext = context.applicationContext

    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium

    private val _offers = MutableStateFlow(fallbackOffers())
    val offers: StateFlow<List<PlanOffer>> = _offers

    /** DEBUG-ONLY QA unlock (compiled out of release: see [debugOverride]). */
    private val _debugOverride = MutableStateFlow(false)
    val debugOverride: StateFlow<Boolean> = _debugOverride

    /** True once a real RevenueCat key exists and the SDK is configured. */
    val configured: Boolean get() = AppConfig.REVENUECAT_API_KEY.isNotBlank()

    @Volatile
    private var sdkReady = false

    fun init() {
        if (BuildConfig.DEBUG) {
            _debugOverride.value = prefsDebugOverride()
        }
        if (!configured) {
            // No key yet: premium state = QA override only; push it into
            // the ads gate so a QA-unlocked build is ad-free from frame 1.
            applyPremium(_debugOverride.value)
            return
        }
        try {
            if (BuildConfig.DEBUG) Purchases.logLevel = LogLevel.DEBUG
            Purchases.configure(
                PurchasesConfiguration.Builder(appContext, AppConfig.REVENUECAT_API_KEY).build()
            )
            sdkReady = true
            Purchases.sharedInstance.updatedCustomerInfoListener = { info -> updatePremium(info) }
            refresh()
        } catch (e: Exception) {
            sdkReady = false
            applyPremium(_debugOverride.value)
        }
    }

    @Volatile
    private var offeringsLoaded = false

    fun refresh() {
        if (!sdkReady) return
        Purchases.sharedInstance.getCustomerInfoWith(
            onError = { /* keep last known state */ },
            onSuccess = { info -> updatePremium(info) }
        )
        offeringsLoaded = false
        Purchases.sharedInstance.getOfferingsWith(
            onError = {
                // Billing unavailable / no network / products not created yet:
                // the paywall renders its price-free state, never a spinner.
                _offers.value = fallbackOffers()
            },
            onSuccess = { offerings ->
                offeringsLoaded = true
                _offers.value = mapOffers(offerings)
            }
        )
        // Watchdog: if the offerings call never answers (hung billing
        // connection), publish the fallbacks so the paywall can never sit
        // on a loading state forever.
        Handler(Looper.getMainLooper()).postDelayed({
            if (!offeringsLoaded) _offers.value = fallbackOffers()
        }, OFFERINGS_TIMEOUT_MS)
    }

    private fun updatePremium(info: CustomerInfo) {
        val entitled = info.entitlements[AppConfig.PREMIUM_ENTITLEMENT]?.isActive == true
        lastEntitled = entitled
        applyPremium(entitled || _debugOverride.value)
    }

    /** Single funnel for every premium-state change: state flow + ads gate. */
    private fun applyPremium(premium: Boolean) {
        _isPremium.value = premium
        AdsGate.setPremium(appContext, premium)
    }

    fun purchase(
        activity: Activity,
        offer: PlanOffer,
        onResult: (result: PurchaseResult, message: String?) -> Unit
    ) {
        val pkg = offer.pkg
        if (!sdkReady || pkg == null) {
            onResult(
                PurchaseResult.NOT_CONFIGURED,
                PaywallStrings.current().notReadyMsg
            )
            return
        }
        Purchases.sharedInstance.purchasePackageWith(
            activity = activity,
            packageToPurchase = pkg,
            onError = { error, userCancelled ->
                if (userCancelled) {
                    onResult(PurchaseResult.CANCELLED, null)
                } else {
                    onResult(PurchaseResult.FAILURE, error.message)
                }
            },
            onSuccess = { _, info ->
                updatePremium(info)
                onResult(PurchaseResult.SUCCESS, null)
            }
        )
    }

    fun restore(onResult: (success: Boolean, message: String?) -> Unit) {
        if (!sdkReady) {
            onResult(false, PaywallStrings.current().notConfiguredMsg)
            return
        }
        Purchases.sharedInstance.restorePurchasesWith(
            onError = { error -> onResult(false, error.message) },
            onSuccess = { info ->
                updatePremium(info)
                onResult(_isPremium.value, if (_isPremium.value) null else PaywallStrings.current().noPurchaseFoundMsg)
            }
        )
    }

    // ---- debug QA unlock (release builds: hard-compiled out) ----

    private fun prefsDebugOverride(): Boolean =
        appContext.getSharedPreferences("debug_qa", Context.MODE_PRIVATE)
            .getBoolean("premium_override", false)

    /** Toggles the QA premium override. No-op in release builds. */
    fun toggleDebugOverride() {
        if (!BuildConfig.DEBUG) return
        val next = !_debugOverride.value
        _debugOverride.value = next
        appContext.getSharedPreferences("debug_qa", Context.MODE_PRIVATE)
            .edit().putBoolean("premium_override", next).apply()
        applyPremium(next || realEntitlementCached())
        if (!next) refresh() // re-derive from the real entitlement
    }

    @Volatile
    private var lastEntitled = false

    private fun realEntitlementCached(): Boolean = lastEntitled

    // ---- offering mapping ----

    private fun mapOffers(offerings: Offerings): List<PlanOffer> {
        val current = offerings.current ?: return fallbackOffers()
        val monthlyPkg = current.monthly ?: current.availablePackages
            .firstOrNull { it.product.id == AppConfig.PRODUCT_MONTHLY }
        val annualPkg = current.annual ?: current.availablePackages
            .firstOrNull { it.product.id == AppConfig.PRODUCT_ANNUAL }
        val annual = annualOffer(annualPkg)
        val monthly = monthlyOffer(monthlyPkg)
        // Savings badge computed from the REAL store prices (never a
        // hard-coded percentage that could drift from the actual offer):
        // annual vs paying monthly for a year. Falls back to the config
        // badge when either price is unavailable.
        val monthlyMicros = monthlyPkg?.product?.price?.amountMicros
        val annualMicros = annualPkg?.product?.price?.amountMicros
        val computedBadge = if (monthlyMicros != null && annualMicros != null &&
            monthlyMicros > 0 && annualMicros > 0 && annualMicros < monthlyMicros * 12
        ) {
            val pct = Math.round((1.0 - annualMicros.toDouble() / (monthlyMicros.toDouble() * 12.0)) * 100.0)
            if (pct > 0) PaywallStrings.current().badgeComputed(pct) else null
        } else {
            null
        }
        return listOf(
            if (computedBadge != null) annual.copy(badge = computedBadge) else annual,
            monthly
        )
    }

    private fun monthlyOffer(pkg: Package?): PlanOffer {
        val product = pkg?.product
        val trial = trialTextOf(pkg)
        return PlanOffer(
            plan = Plan.MONTHLY,
            // The store's own formatted price or NOTHING — never a
            // hardcoded amount (Subscriptions policy: the displayed
            // currency must match the payment cart's, localized).
            priceText = product?.price?.formatted ?: "",
            periodText = PaywallStrings.current().periodMonth,
            perMonthText = null,
            badge = null,
            trialText = trial,
            pkg = pkg
        )
    }

    private fun annualOffer(pkg: Package?): PlanOffer {
        val product = pkg?.product
        val strings = PaywallStrings.current()
        // Per-month equivalent derived ONLY from the real store price,
        // in the product's OWN currency — the symbol is resolved from
        // the product's currency code (never scraped from the formatted
        // string, never a hardcoded fallback). Null while the store
        // price is unavailable: the card then shows no amount at all.
        val perMonth = product?.price?.let { price ->
            val per = price.amountMicros / 12.0 / 1_000_000.0
            val symbol = runCatching {
                java.util.Currency.getInstance(price.currencyCode)
                    .getSymbol(java.util.Locale.getDefault())
            }.getOrNull() ?: ""
            strings.perMonth(symbol, per)
        }
        return PlanOffer(
            plan = Plan.ANNUAL,
            priceText = product?.price?.formatted ?: "",
            periodText = strings.periodYear,
            perMonthText = perMonth,
            badge = strings.annualBadge,
            trialText = trialTextOf(pkg),
            pkg = pkg
        )
    }

    /**
     * Real free-trial length from the Play offer's pricing phases, e.g.
     * "Try free for 3 days" / "Try free for 1 week". Null when the product
     * has no free trial — the paywall then shows subscribe copy instead
     * (never a "null null" line like the old iOS bug).
     */
    private fun trialTextOf(pkg: Package?): String? {
        val phases = pkg?.product?.subscriptionOptions?.defaultOffer?.pricingPhases ?: return null
        val free = phases.firstOrNull { it.price.amountMicros == 0L } ?: return null
        val period = free.billingPeriod ?: return null
        val value = period.value
        if (value <= 0) return null
        val unit = when (period.unit) {
            com.revenuecat.purchases.models.Period.Unit.DAY -> PaywallStrings.TrialUnit.DAY
            com.revenuecat.purchases.models.Period.Unit.WEEK -> PaywallStrings.TrialUnit.WEEK
            com.revenuecat.purchases.models.Period.Unit.MONTH -> PaywallStrings.TrialUnit.MONTH
            com.revenuecat.purchases.models.Period.Unit.YEAR -> PaywallStrings.TrialUnit.YEAR
            else -> PaywallStrings.TrialUnit.DAY
        }
        return PaywallStrings.current().trial(value, unit)
    }

    /** Price-free fallback offers (annual first, pre-selected in the UI). */
    fun fallbackOffers(): List<PlanOffer> = listOf(
        annualOffer(null),
        monthlyOffer(null)
    )

    companion object {
        private const val OFFERINGS_TIMEOUT_MS = 8_000L
    }
}
