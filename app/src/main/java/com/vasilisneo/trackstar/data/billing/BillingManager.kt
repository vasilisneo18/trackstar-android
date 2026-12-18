package com.vasilisneo.trackstar.data.billing

import android.app.Activity
import android.content.Context
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Offering
import com.revenuecat.purchases.Offerings
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import com.revenuecat.purchases.PurchasesErrorCode
import com.revenuecat.purchases.PurchasesException
import com.revenuecat.purchases.awaitCustomerInfo
import com.revenuecat.purchases.awaitLogIn
import com.revenuecat.purchases.awaitLogOut
import com.revenuecat.purchases.awaitOfferings
import com.revenuecat.purchases.awaitPurchase
import com.revenuecat.purchases.awaitRestore
import com.revenuecat.purchases.interfaces.UpdatedCustomerInfoListener
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.PurchaseParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Currency
import java.util.Date
import kotlin.math.roundToInt

// Android analogue of iOS's RevenueCatManager: the single owner of RevenueCat state. Configured
// once at launch, identified with the backend userId after auth (so purchases attribute to the
// right account and the backend's RC webhook updates the correct user's plan), and queried for the
// current plan + live prices.
//
// Offering layout (shared with iOS): a single offering (the "current" one) whose packages are named
// "{tier}_{monthly|annual}" — bronze_monthly, bronze_annual, silver_monthly, … gold_annual. Each
// package carries both the iOS and the Google Play product; RevenueCat serves the right one here.
// currentPlan is derived from active *entitlements* (bronze/silver/gold), matching the backend.
//
// Until a RevenueCat Android key is set (BuildConfig.REVENUECAT_API_KEY blank), isConfigured stays
// false and every method is a graceful no-op: currentPlan = FREE, no prices, purchases fail
// cleanly. So the app runs fully before RevenueCat/Play are wired up.
object BillingManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _currentPlan = MutableStateFlow(AppPlan.FREE)
    val currentPlan: StateFlow<AppPlan> = _currentPlan.asStateFlow()

    // RevenueCat's management URL for the active subscription — points at whichever store actually
    // bills it (Google Play, or the App Store for a cross-platform purchase), or null when there's
    // nothing store-managed to manage (e.g. a promotional/comped grant). Drives "Manage Subscription".
    private val _managementUrl = MutableStateFlow<String?>(null)
    val managementUrl: StateFlow<String?> = _managementUrl.asStateFlow()

    // Expiry of the current plan's active entitlement (null on Free). Used to tell a comped-grant
    // user when their free access ends before they can purchase.
    private val _currentPlanExpiry = MutableStateFlow<Date?>(null)
    val currentPlanExpiry: StateFlow<Date?> = _currentPlanExpiry.asStateFlow()

    private val _pricing = MutableStateFlow<Map<AppPlan, PlanPricing>>(emptyMap())
    val pricing: StateFlow<Map<AppPlan, PlanPricing>> = _pricing.asStateFlow()

    private val _isPurchasing = MutableStateFlow(false)
    val isPurchasing: StateFlow<Boolean> = _isPurchasing.asStateFlow()

    var isConfigured: Boolean = false
        private set

    // Debug builds only: a plan forced for store screenshots (adb … --es demoPlan GOLD), kept even
    // when RevenueCat reports the demo account's real (free) entitlements.
    private var demoPlan: AppPlan? = null
    fun forceDemoPlan(name: String) {
        if (!com.vasilisneo.trackstar.BuildConfig.DEBUG) return
        demoPlan = AppPlan.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return
        _currentPlan.value = demoPlan!!
    }

    /** The plan seen last time, so the launch splash has its colour before RevenueCat answers. */
    private var prefs: android.content.SharedPreferences? = null
    val lastKnownPlan: AppPlan
        get() = prefs?.getString("lastKnownPlan", null)?.let { raw -> AppPlan.entries.firstOrNull { it.name == raw } } ?: AppPlan.FREE

    // Call once from Application.onCreate. Fail-safe: if the RevenueCat SDK can't initialize (bad
    // config, or a non-device runtime like a JVM/Robolectric test), leave isConfigured=false and
    // degrade to the free tier rather than crashing app launch.
    fun configure(context: Context, apiKey: String) {
        prefs = context.applicationContext.getSharedPreferences("trackstar_prefs", Context.MODE_PRIVATE)
        if (isConfigured || apiKey.isBlank()) return
        val configured = runCatching {
            Purchases.logLevel = LogLevel.ERROR
            Purchases.configure(PurchasesConfiguration.Builder(context.applicationContext, apiKey).build())
        }.isSuccess
        if (!configured) return
        isConfigured = true
        // Live entitlement updates: RevenueCat refetches CustomerInfo when the app returns to the
        // foreground and fires this whenever entitlements change (e.g. a dashboard-granted upgrade),
        // so the plan updates without needing to kill/relaunch the app (mirrors iOS's PurchasesDelegate).
        Purchases.sharedInstance.updatedCustomerInfoListener = UpdatedCustomerInfoListener { info ->
            applyCustomerInfo(info)
        }
        scope.launch {
            refresh()
            fetchOfferings()
        }
    }

    // Attribute the RevenueCat customer to the signed-in backend user. Safe to call repeatedly.
    fun logIn(userId: String) {
        if (!isConfigured || userId.isBlank()) return
        scope.launch {
            runCatching { Purchases.sharedInstance.awaitLogIn(userId) }
            refresh()
            fetchOfferings()
        }
    }

    /** The plan of the account just signed out, for the logout launch logo's colour. */
    var planAtLogOut: AppPlan = AppPlan.FREE
        private set

    /** Clears the remembered plan, so the launch logo goes back to the Free colour. */
    fun forgetLastKnownPlan() { prefs?.edit()?.remove("lastKnownPlan")?.apply() }

    // On sign-out, detach so the next user starts anonymous.
    // keepPlan: the account is still offered as "Continue as", so the launch logo keeps its colour.
    fun logOut(keepPlan: Boolean = false) {
        planAtLogOut = lastKnownPlan
        if (!keepPlan) forgetLastKnownPlan()
        if (!isConfigured) return
        scope.launch {
            runCatching { Purchases.sharedInstance.awaitLogOut() }
            _currentPlan.value = AppPlan.FREE
            _managementUrl.value = null
            _currentPlanExpiry.value = null
        }
    }

    private suspend fun refresh() {
        if (!isConfigured) return
        runCatching { Purchases.sharedInstance.awaitCustomerInfo() }
            .onSuccess { info -> applyCustomerInfo(info) }
    }

    // Force a fresh entitlement fetch from the network — call on app foreground so a just-granted
    // upgrade (or an expiry) is reflected immediately, without waiting for RevenueCat's own refresh.
    fun refreshEntitlements() {
        if (!isConfigured) return
        scope.launch {
            runCatching { Purchases.sharedInstance.invalidateCustomerInfoCache() }
            refresh()
        }
    }

    // Push the plan, its store-management URL, and its expiry from a CustomerInfo into the flows.
    private fun applyCustomerInfo(info: CustomerInfo) {
        val plan = demoPlan ?: planFrom(info)
        _currentPlan.value = plan
        // Signed out (anonymous), keep the last account's plan: the launch logo keeps its colour.
        if (!Purchases.sharedInstance.isAnonymous) prefs?.edit()?.putString("lastKnownPlan", plan.name)?.apply()
        _managementUrl.value = info.managementURL?.toString()
        _currentPlanExpiry.value = plan.entitlementId?.let { info.getExpirationDateForEntitlement(it) }
    }

    private suspend fun fetchOfferings() {
        if (!isConfigured) return
        val offerings = runCatching { Purchases.sharedInstance.awaitOfferings() }.getOrNull() ?: return
        val offering = currentOffering(offerings) ?: return
        val map = mutableMapOf<AppPlan, PlanPricing>()
        for (plan in listOf(AppPlan.BRONZE, AppPlan.SILVER, AppPlan.GOLD)) {
            val monthlyPkg = packageFor(offering, plan, BillingPeriod.MONTHLY)
            val monthlyPrice = monthlyPkg?.product?.price
            val annualPrice = packageFor(offering, plan, BillingPeriod.ANNUAL)?.product?.price
            if (monthlyPrice == null && annualPrice == null) continue

            // Real free-trial length from the product's free-trial offer (ISO-8601 period like "P7D").
            val trialDays = monthlyPkg?.product?.subscriptionOptions?.freeTrial
                ?.freePhase?.billingPeriod?.let { isoPeriodToDays(it.iso8601) } ?: 0

            // Derive the "/month" equivalent and savings % from the raw store amounts (amountMicros)
            // rather than the display strings, so they're exact and carry the store's own currency.
            val currency = annualPrice?.currencyCode ?: monthlyPrice?.currencyCode
            val annualMonthly = annualPrice?.let { formatMicros(it.amountMicros / 12.0, currency) }
            val savings = if (monthlyPrice != null && annualPrice != null) {
                val fullYear = monthlyPrice.amountMicros * 12.0
                val pct = if (fullYear > 0) ((fullYear - annualPrice.amountMicros) / fullYear * 100).roundToInt() else 0
                if (pct > 0) "Save $pct%" else null
            } else null

            map[plan] = PlanPricing(
                monthlyPrice = monthlyPrice?.formatted,
                annualPrice = annualPrice?.formatted,
                annualMonthlyEquivalent = annualMonthly,
                savings = savings,
                trialDays = trialDays,
            )
        }
        _pricing.value = map
    }

    // Rough ISO-8601 billing period → days ("P7D" → 7, "P1W" → 7, "P1M" → 30). Enough to show the
    // trial length; the store enforces the exact period.
    private fun isoPeriodToDays(iso: String): Int = runCatching {
        val m = Regex("P(?:(\\d+)W)?(?:(\\d+)D)?(?:(\\d+)M)?").find(iso)?.groupValues ?: return 0
        val weeks = m.getOrNull(1)?.toIntOrNull() ?: 0
        val days = m.getOrNull(2)?.toIntOrNull() ?: 0
        val months = m.getOrNull(3)?.toIntOrNull() ?: 0
        weeks * 7 + days + months * 30
    }.getOrDefault(0)

    // Formats a micro-denominated amount in the store's currency (e.g. 5_830_000 in "EUR" → "€5.83"),
    // matching how the store itself formats its prices. Null if we don't know the currency.
    private fun formatMicros(micros: Double, currencyCode: String?): String? {
        if (currencyCode == null) return null
        return runCatching {
            NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance(currencyCode) }
                .format(micros / 1_000_000.0)
        }.getOrNull()
    }

    // Launches the Play purchase sheet for the given tier/cadence. Returns:
    //   Result.success(true)  — purchased,
    //   Result.success(false) — user cancelled,
    //   Result.failure(...)   — not configured, package missing, or a store error.
    suspend fun purchase(activity: Activity, plan: AppPlan, billing: BillingPeriod): Result<Boolean> {
        if (!isConfigured) return Result.failure(IllegalStateException("Subscriptions aren't available yet."))
        val offerings = runCatching { Purchases.sharedInstance.awaitOfferings() }.getOrNull()
        val offering = offerings?.let(::currentOffering)
            ?: return Result.failure(IllegalStateException("This plan isn't available right now."))
        val pkg: Package = packageFor(offering, plan, billing)
            ?: return Result.failure(IllegalStateException("This plan isn't available right now."))

        _isPurchasing.value = true
        return try {
            // Prefer the free-trial offer explicitly. Purchasing a Package can resolve to the base
            // plan (charges immediately); selecting the free-trial SubscriptionOption ensures the
            // trial is applied when the product has one and the user is eligible.
            val trialOption = pkg.product.subscriptionOptions?.freeTrial
            val params = if (trialOption != null) {
                PurchaseParams.Builder(activity, trialOption).build()
            } else {
                PurchaseParams.Builder(activity, pkg).build()
            }
            val result = Purchases.sharedInstance.awaitPurchase(params)
            applyCustomerInfo(result.customerInfo)
            Result.success(true)
        } catch (e: PurchasesException) {
            if (e.code == PurchasesErrorCode.PurchaseCancelledError) Result.success(false)
            else Result.failure(e)
        } finally {
            _isPurchasing.value = false
        }
    }

    // Restore entitlements after a reinstall / new device.
    suspend fun restore(): Result<AppPlan> {
        if (!isConfigured) return Result.failure(IllegalStateException("Subscriptions aren't available yet."))
        _isPurchasing.value = true
        return try {
            val info = Purchases.sharedInstance.awaitRestore()
            applyCustomerInfo(info)
            Result.success(_currentPlan.value)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isPurchasing.value = false
        }
    }

    // The single shared offering — the "current" one, else the only one in the project.
    private fun currentOffering(offerings: Offerings): Offering? =
        offerings.current ?: offerings.all.values.firstOrNull()

    // Packages are named "{tier}_{monthly|annual}" (bronze_monthly … gold_annual), shared with iOS.
    private fun packageFor(offering: Offering, plan: AppPlan, billing: BillingPeriod): Package? {
        val period = if (billing == BillingPeriod.ANNUAL) "annual" else "monthly"
        val id = "${plan.name.lowercase()}_$period"
        return offering.availablePackages.firstOrNull { it.identifier == id }
    }

    private fun planFrom(info: CustomerInfo): AppPlan = AppPlan.fromEntitlements(info.entitlements.active.keys)
}
