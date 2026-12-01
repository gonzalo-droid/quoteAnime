package com.gondroid.quoteanime.data.repository

import android.app.Activity
import com.gondroid.quoteanime.data.analytics.BillingFailure
import com.gondroid.quoteanime.data.analytics.CrashReporter
import com.gondroid.quoteanime.data.local.datastore.UserPreferencesDataStore
import com.gondroid.quoteanime.data.remote.RevenueCatClient
import com.gondroid.quoteanime.data.remote.RevenueCatException
import com.gondroid.quoteanime.data.remote.RevenueCatException.Failure
import com.gondroid.quoteanime.domain.model.BillingErrorReason
import com.gondroid.quoteanime.domain.model.BillingPurchaseResult
import com.gondroid.quoteanime.domain.model.SubscriptionOffer
import com.gondroid.quoteanime.domain.repository.BillingRepository
import com.gondroid.quoteanime.domain.repository.RestoreResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Purchases through RevenueCat, which validates them on its server and acknowledges them.
 * [UserPreferencesDataStore.setPremium] stays the local cache every reader depends on
 * (`ObservePremiumStatusUseCase`): it is what keeps Premium while offline.
 */
@Singleton
class BillingRepositoryImpl @Inject constructor(
    private val client: RevenueCatClient,
    private val dataStore: UserPreferencesDataStore,
    private val crashReporter: CrashReporter
) : BillingRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _purchaseEvents = MutableSharedFlow<BillingPurchaseResult>(extraBufferCapacity = 1)
    override val purchaseEvents: SharedFlow<BillingPurchaseResult> = _purchaseEvents.asSharedFlow()

    /**
     * Serialises every read-then-write of the entitlement: otherwise a sync that read *before* a
     * purchase completed could land its stale `false` on top of the purchase's `true`.
     */
    private val entitlementMutex = Mutex()

    /** The listener re-reads instead of writing what it was handed, for the same reason. */
    private val isAvailable: Boolean by lazy { client.start { scope.launch { syncEntitlement() } } }

    override suspend fun queryOffers(): List<SubscriptionOffer> {
        if (!isAvailable) return emptyList()
        return try {
            client.offers()
        } catch (e: RevenueCatException) {
            report("query_offers", e)
            emptyList()
        }
    }

    override fun launchPurchaseFlow(activity: Activity, offer: SubscriptionOffer) {
        if (!isAvailable) return
        scope.launch {
            entitlementMutex.withLock {
                val result = try {
                    val isPremium = client.purchase(activity, offer.id)
                    dataStore.setPremium(isPremium)
                    if (isPremium) BillingPurchaseResult.Success
                    else BillingPurchaseResult.Error(BillingErrorReason.UNKNOWN, "purchased without entitlement")
                } catch (e: RevenueCatException) {
                    e.toPurchaseResult()
                }
                _purchaseEvents.emit(result)
            }
        }
    }

    /** A failed read must *not* write the flag: a start without network would revoke a paid Premium. */
    override suspend fun syncEntitlement() {
        if (!isAvailable) return
        entitlementMutex.withLock {
            try {
                dataStore.setPremium(client.isPremium())
            } catch (e: RevenueCatException) {
                report("sync_entitlement", e)
            }
        }
    }

    override suspend fun restorePurchases(): RestoreResult {
        if (!isAvailable) return RestoreResult.FAILED
        return entitlementMutex.withLock {
            try {
                val isPremium = client.restore()
                dataStore.setPremium(isPremium)
                if (isPremium) RestoreResult.RESTORED else RestoreResult.NOTHING_TO_RESTORE
            } catch (e: RevenueCatException) {
                report("restore", e)
                if (e.failure == Failure.NETWORK) RestoreResult.NETWORK else RestoreResult.FAILED
            }
        }
    }

    private fun RevenueCatException.toPurchaseResult(): BillingPurchaseResult = when (failure) {
        Failure.CANCELLED -> BillingPurchaseResult.UserCancelled
        Failure.PENDING -> BillingPurchaseResult.Pending
        else -> {
            report("purchase", this)
            BillingPurchaseResult.Error(
                reason = when (failure) {
                    Failure.NETWORK -> BillingErrorReason.NETWORK
                    Failure.STORE_UNAVAILABLE -> BillingErrorReason.PLAY_UNAVAILABLE
                    else -> BillingErrorReason.UNKNOWN
                },
                diagnostic = message.orEmpty()
            )
        }
    }

    /** Being offline is normal, not a defect. */
    private fun report(stage: String, error: RevenueCatException) {
        if (error.failure == Failure.NETWORK) return
        crashReporter.recordNonFatal(
            BillingFailure("$stage: ${error.message}"),
            mapOf("billing_stage" to stage)
        )
    }
}
