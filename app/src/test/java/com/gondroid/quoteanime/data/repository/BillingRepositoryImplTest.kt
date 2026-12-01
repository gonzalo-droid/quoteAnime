package com.gondroid.quoteanime.data.repository

import android.app.Activity
import app.cash.turbine.test
import com.gondroid.quoteanime.data.analytics.CrashReporter
import com.gondroid.quoteanime.data.local.datastore.UserPreferencesDataStore
import com.gondroid.quoteanime.data.remote.RevenueCatClient
import com.gondroid.quoteanime.data.remote.RevenueCatException
import com.gondroid.quoteanime.data.remote.RevenueCatException.Failure
import com.gondroid.quoteanime.domain.model.BillingErrorReason
import com.gondroid.quoteanime.domain.model.BillingPurchaseResult
import com.gondroid.quoteanime.domain.model.SubscriptionOffer
import com.gondroid.quoteanime.domain.repository.RestoreResult
import com.gondroid.quoteanime.util.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class BillingRepositoryImplTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val client = mockk<RevenueCatClient>()
    private val dataStore = mockk<UserPreferencesDataStore>(relaxed = true)
    private val crashReporter = mockk<CrashReporter>(relaxed = true)
    private val activity = mockk<Activity>()
    private val offer = SubscriptionOffer("\$rc_monthly", "$2.99", "P1M", freeTrialDays = 7)
    private val repository by lazy { BillingRepositoryImpl(client, dataStore, crashReporter) }
    private val onCustomerChanged = slot<() -> Unit>()

    @Before
    fun setup() {
        every { client.start(capture(onCustomerChanged)) } returns true
    }

    private fun error(failure: Failure) = RevenueCatException(failure, failure.name)

    @Test
    fun `given purchases are off, then nothing reaches the SDK nor the entitlement`() = runTest {
        every { client.start(any()) } returns false

        repository.syncEntitlement()
        repository.launchPurchaseFlow(activity, offer)

        assertTrue(repository.queryOffers().isEmpty())
        assertEquals(RestoreResult.FAILED, repository.restorePurchases())
        coVerify(exactly = 0) { dataStore.setPremium(any()) }
        coVerify(exactly = 0) { client.isPremium() }
    }

    @Test
    fun `a sync writes what RevenueCat answers`() = runTest {
        coEvery { client.isPremium() } returnsMany listOf(true, false)

        repository.syncEntitlement()
        repository.syncEntitlement()

        coVerifyOrder { dataStore.setPremium(true); dataStore.setPremium(false) }
    }

    @Test
    fun `a failed sync never touches the entitlement`() = runTest {
        Failure.entries.forEach { failure ->
            coEvery { client.isPremium() } throws error(failure)
            repository.syncEntitlement()
        }

        coVerify(exactly = 0) { dataStore.setPremium(any()) }
    }

    @Test
    fun `a customer change reported by the SDK re-reads the entitlement`() = runTest {
        coEvery { client.isPremium() } returnsMany listOf(false, true)
        repository.syncEntitlement()

        onCustomerChanged.captured()
        advanceUntilIdle()

        coVerifyOrder { dataStore.setPremium(false); dataStore.setPremium(true) }
    }

    @Test
    fun `a sync that started before the purchase cannot overwrite it`() = runTest {
        val staleRead = CompletableDeferred<Boolean>()
        coEvery { client.isPremium() } coAnswers { staleRead.await() }
        coEvery { client.purchase(activity, offer.id) } returns true

        val sync = launch(mainDispatcherRule.testDispatcher) { repository.syncEntitlement() }
        repository.launchPurchaseFlow(activity, offer)
        staleRead.complete(false)
        sync.join()
        advanceUntilIdle()

        coVerifyOrder { dataStore.setPremium(false); dataStore.setPremium(true) }
    }

    @Test
    fun `a purchase grants premium and says so`() = runTest {
        coEvery { client.purchase(activity, offer.id) } returns true

        repository.purchaseEvents.test {
            repository.launchPurchaseFlow(activity, offer)
            assertEquals(BillingPurchaseResult.Success, awaitItem())
        }
        coVerify(exactly = 1) { dataStore.setPremium(true) }
    }

    @Test
    fun `pending and cancelled purchases grant nothing and are not reported`() = runTest {
        repository.purchaseEvents.test {
            coEvery { client.purchase(any(), any()) } throws error(Failure.PENDING)
            repository.launchPurchaseFlow(activity, offer)
            assertEquals(BillingPurchaseResult.Pending, awaitItem())

            coEvery { client.purchase(any(), any()) } throws error(Failure.CANCELLED)
            repository.launchPurchaseFlow(activity, offer)
            assertEquals(BillingPurchaseResult.UserCancelled, awaitItem())
        }
        coVerify(exactly = 0) { dataStore.setPremium(any()) }
        verify(exactly = 0) { crashReporter.recordNonFatal(any(), any()) }
    }

    @Test
    fun `purchase failures reach the user with their reason`() = runTest {
        val reasons = mapOf(
            Failure.NETWORK to BillingErrorReason.NETWORK,
            Failure.STORE_UNAVAILABLE to BillingErrorReason.PLAY_UNAVAILABLE,
            Failure.OTHER to BillingErrorReason.UNKNOWN
        )
        repository.purchaseEvents.test {
            reasons.forEach { (failure, reason) ->
                coEvery { client.purchase(any(), any()) } throws error(failure)
                repository.launchPurchaseFlow(activity, offer)
                assertEquals(reason, (awaitItem() as BillingPurchaseResult.Error).reason)
            }
        }
        coVerify(exactly = 0) { dataStore.setPremium(any()) }
        verify(exactly = 2) { crashReporter.recordNonFatal(any(), any()) }
    }

    @Test
    fun `restore tells apart restored, nothing to restore, offline and failed`() = runTest {
        coEvery { client.restore() } returns true
        assertEquals(RestoreResult.RESTORED, repository.restorePurchases())
        coEvery { client.restore() } returns false
        assertEquals(RestoreResult.NOTHING_TO_RESTORE, repository.restorePurchases())
        coEvery { client.restore() } throws error(Failure.NETWORK)
        assertEquals(RestoreResult.NETWORK, repository.restorePurchases())
        coEvery { client.restore() } throws error(Failure.OTHER)
        assertEquals(RestoreResult.FAILED, repository.restorePurchases())

        coVerify(exactly = 2) { dataStore.setPremium(any()) }
    }

    @Test
    fun `plans that cannot be loaded are an empty list`() = runTest {
        coEvery { client.offers() } throws error(Failure.OTHER)

        assertTrue(repository.queryOffers().isEmpty())
    }
}
