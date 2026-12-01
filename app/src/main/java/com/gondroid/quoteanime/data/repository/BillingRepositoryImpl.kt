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
import com.gondroid.quoteanime.notification.RoutineWidgetScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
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
    private val crashReporter: CrashReporter,
    private val routineWidgetScheduler: RoutineWidgetScheduler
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
    private val isAvailable: Boolean by lazy {
        try {
            // Dispatched, not immediate: the SDK may call this while the lazy is still initializing.
            client.start { scope.launch(Dispatchers.Main) { syncEntitlement() } }
        } catch (e: Exception) {
            crashReporter.recordNonFatal(e, mapOf("billing_stage" to "start"))
            false
        }
    }

    /** Main thread only. Keeps a double tap from opening the store twice. */
    private var isPurchasing = false

    override suspend fun queryOffers(): List<SubscriptionOffer> {
        if (!isAvailable) return emptyList()
        return try {
            client.offers()
        } catch (e: RevenueCatException) {
            report("query_offers", e)
            emptyList()
        }
    }

    /** Outside [entitlementMutex]: the store's sheet can stay open for as long as the user wants. */
    override fun launchPurchaseFlow(activity: Activity, offer: SubscriptionOffer) {
        if (!isAvailable || isPurchasing) return
        isPurchasing = true
        scope.launch {
            try {
                _purchaseEvents.emit(purchase(activity, offer))
            } finally {
                isPurchasing = false
            }
        }
    }

    private suspend fun purchase(activity: Activity, offer: SubscriptionOffer): BillingPurchaseResult =
        try {
            val isPremium = try {
                client.purchase(activity, offer.id)
            } catch (e: RevenueCatException) {
                // Bought on another device, or Play completed it under the other plan.
                if (e.failure == Failure.ALREADY_OWNED) client.restore() else throw e
            }
            entitlementMutex.withLock { setPremium(isPremium) }
            if (isPremium) BillingPurchaseResult.Success
            else BillingPurchaseResult.Error(BillingErrorReason.UNKNOWN, "purchased without entitlement")
        } catch (e: RevenueCatException) {
            e.toPurchaseResult()
        }

    /**
     * Premium is only taken away by a fresh answer from the server: the SDK's cache turns inactive
     * on its own when a renewal happened offline. A failed read writes nothing. A user who isn't
     * Premium has nothing to lose, so their cached answer is enough.
     */
    override suspend fun syncEntitlement() {
        if (!isAvailable) return
        entitlementMutex.withLock {
            try {
                val cached = client.isPremium(fresh = false)
                val losesPremium = !cached && dataStore.isPremium.first()
                setPremium(if (losesPremium) client.isPremium(fresh = true) else cached)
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
                setPremium(isPremium)
                if (isPremium) RestoreResult.RESTORED else RestoreResult.NOTHING_TO_RESTORE
            } catch (e: RevenueCatException) {
                report("restore", e)
                if (e.failure == Failure.NETWORK) RestoreResult.NETWORK else RestoreResult.FAILED
            }
        }
    }

    /** The routine widgets draw protected streaks, so they follow the entitlement. A full disk must
     *  not crash the app right after paying: the next sync writes it again. */
    private suspend fun setPremium(isPremium: Boolean) {
        try {
            val changed = dataStore.isPremium.first() != isPremium
            dataStore.setPremium(isPremium)
            if (changed) routineWidgetScheduler.triggerImmediateUpdate()
        } catch (e: IOException) {
            crashReporter.recordNonFatal(e, mapOf("billing_stage" to "save_entitlement"))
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
