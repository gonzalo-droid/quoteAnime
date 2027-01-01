package com.gondroid.quoteanime.data.remote

import android.app.Activity
import android.content.Context
import com.gondroid.quoteanime.BuildConfig
import com.gondroid.quoteanime.di.PremiumGate
import com.gondroid.quoteanime.domain.model.SubscriptionOffer
import com.revenuecat.purchases.CacheFetchPolicy
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.PurchaseParams
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import com.revenuecat.purchases.PurchasesErrorCode
import com.revenuecat.purchases.PurchasesException
import com.revenuecat.purchases.PurchasesTransactionException
import com.revenuecat.purchases.awaitCustomerInfo
import com.revenuecat.purchases.awaitOfferings
import com.revenuecat.purchases.awaitPurchase
import com.revenuecat.purchases.awaitRestore
import com.revenuecat.purchases.interfaces.UpdatedCustomerInfoListener
import com.revenuecat.purchases.models.Period
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlin.math.roundToInt
import javax.inject.Inject
import javax.inject.Singleton

class RevenueCatException(val failure: Failure, message: String) : Exception(message) {
    enum class Failure { CANCELLED, PENDING, ALREADY_OWNED, NETWORK, STORE_UNAVAILABLE, OTHER }
}

/** Thin seam over the SDK's singleton, so the entitlement rules can be unit tested. */
interface RevenueCatClient {
    /** @return `false` when purchases are off or there is no key: nothing else may be called. */
    fun start(onCustomerChanged: () -> Unit): Boolean

    /** These throw [RevenueCatException]; a Boolean is whether `premium` is active. */
    /** [fresh] asks the server and fails offline; otherwise the SDK may answer from a stale cache. */
    suspend fun isPremium(fresh: Boolean): Boolean
    suspend fun offers(): List<SubscriptionOffer>
    suspend fun purchase(activity: Activity, offerId: String): Boolean
    suspend fun restore(): Boolean
}

@Singleton
class RevenueCatSdkClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val premiumGate: PremiumGate
) : RevenueCatClient {

    private var packages: Map<String, Package> = emptyMap()

    override fun start(onCustomerChanged: () -> Unit): Boolean {
        if (!premiumGate.paymentsEnabled || BuildConfig.REVENUECAT_KEY.isBlank()) return false
        Purchases.configure(
            PurchasesConfiguration.Builder(context, BuildConfig.REVENUECAT_KEY)
                .automaticDeviceIdentifierCollectionEnabled(false)
                .build()
        )
        Purchases.sharedInstance.updatedCustomerInfoListener =
            UpdatedCustomerInfoListener { onCustomerChanged() }
        return true
    }

    override suspend fun isPremium(fresh: Boolean): Boolean = translateErrors {
        val policy = if (fresh) CacheFetchPolicy.FETCH_CURRENT else CacheFetchPolicy.CACHED_OR_FETCHED
        Purchases.sharedInstance.awaitCustomerInfo(policy).hasPremium
    }

    override suspend fun offers(): List<SubscriptionOffer> = translateErrors {
        val available = Purchases.sharedInstance.awaitOfferings().current?.availablePackages.orEmpty()
        packages = available.associateBy { it.identifier }
        available.mapNotNull { pkg ->
            val period = pkg.product.period ?: return@mapNotNull null
            SubscriptionOffer(
                id = pkg.identifier,
                formattedPrice = pkg.product.price.formatted,
                billingPeriod = period.iso8601,
                freeTrialDays = pkg.product.subscriptionOptions?.freeTrial?.freePhase?.billingPeriod?.days
            )
        }
    }

    override suspend fun purchase(activity: Activity, offerId: String): Boolean = translateErrors {
        val pkg = packages[offerId]
            ?: throw RevenueCatException(RevenueCatException.Failure.OTHER, "unknown package $offerId")
        Purchases.sharedInstance.awaitPurchase(PurchaseParams.Builder(activity, pkg).build()).customerInfo.hasPremium
    }

    override suspend fun restore(): Boolean =
        translateErrors { Purchases.sharedInstance.awaitRestore().hasPremium }

    private inline fun <T> translateErrors(block: () -> T): T = try {
        block()
    } catch (e: PurchasesException) {
        throw RevenueCatException(
            when {
                e is PurchasesTransactionException && e.userCancelled -> RevenueCatException.Failure.CANCELLED
                else -> when (e.code) {
                    PurchasesErrorCode.PurchaseCancelledError -> RevenueCatException.Failure.CANCELLED
                    PurchasesErrorCode.PaymentPendingError -> RevenueCatException.Failure.PENDING
                    PurchasesErrorCode.ProductAlreadyPurchasedError -> RevenueCatException.Failure.ALREADY_OWNED
                    PurchasesErrorCode.NetworkError -> RevenueCatException.Failure.NETWORK
                    PurchasesErrorCode.StoreProblemError,
                    PurchasesErrorCode.PurchaseNotAllowedError -> RevenueCatException.Failure.STORE_UNAVAILABLE
                    else -> RevenueCatException.Failure.OTHER
                }
            },
            "${e.code}: ${e.underlyingErrorMessage ?: e.message}"
        )
    }

    private val CustomerInfo.hasPremium: Boolean get() = entitlements[ENTITLEMENT]?.isActive == true

    private val Period.days: Int
        get() = when (unit) {
            Period.Unit.DAY -> value
            Period.Unit.WEEK -> value * 7
            Period.Unit.MONTH -> value * 30
            Period.Unit.YEAR -> value * 365
            Period.Unit.UNKNOWN -> valueInMonths.times(30).roundToInt()
        }

    private companion object {
        const val ENTITLEMENT = "premium"
    }
}
