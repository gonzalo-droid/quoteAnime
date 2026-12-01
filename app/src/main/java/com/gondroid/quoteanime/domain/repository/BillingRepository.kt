package com.gondroid.quoteanime.domain.repository

import android.app.Activity
import com.gondroid.quoteanime.domain.model.BillingPurchaseResult
import com.gondroid.quoteanime.domain.model.SubscriptionOffer
import kotlinx.coroutines.flow.SharedFlow

enum class RestoreResult { RESTORED, NOTHING_TO_RESTORE, NETWORK, FAILED }

/**
 * The store needs an [Activity] to launch its purchase UI — the one Android-framework
 * type this domain interface can't avoid, since there's no purely abstract equivalent.
 */
interface BillingRepository {
    val purchaseEvents: SharedFlow<BillingPurchaseResult>

    suspend fun queryOffers(): List<SubscriptionOffer>
    fun launchPurchaseFlow(activity: Activity, offer: SubscriptionOffer)

    /** Syncs the local entitlement flag. Called on app start and on every return to the
     *  foreground; RevenueCat caches the answer, so calling it often is cheap. */
    suspend fun syncEntitlement()

    /** The paywall's "Restore purchases", asked for by the user. */
    suspend fun restorePurchases(): RestoreResult

    companion object {
        const val PREMIUM_PRODUCT_ID = "premium_subscription"
    }
}
