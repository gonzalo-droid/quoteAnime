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
import com.gondroid.quoteanime.notification.RoutineWidgetScheduler
import com.gondroid.quoteanime.util.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class BillingRepositoryImplTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val client = mockk<RevenueCatClient>()
    private val dataStore = mockk<UserPreferencesDataStore>(relaxed = true)
    private val crashReporter = mockk<CrashReporter>(relaxed = true)
    private val widgets = mockk<RoutineWidgetScheduler>(relaxed = true)
    private val storedPremium = MutableStateFlow(false)
    private val activity = mockk<Activity>()
    private val offer = SubscriptionOffer("\$rc_monthly", "$2.99", "P1M", freeTrialDays = 7)
    private val repository by lazy { BillingRepositoryImpl(client, dataStore, crashReporter, widgets) }
    private val onCustomerChanged = slot<() -> Unit>()

    @Before
    fun setup() {
        every { client.start(capture(onCustomerChanged)) } returns true
        every { dataStore.isPremium } returns storedPremium
        coEvery { dataStore.setPremium(any()) } answers { storedPremium.value = firstArg() }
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
        coVerify(exactly = 0) { client.isPremium(any()) }
    }

    @Test
    fun `a sync writes what RevenueCat answers`() = runTest {
        coEvery { client.isPremium(fresh = false) } returnsMany listOf(true, false)
        coEvery { client.isPremium(fresh = true) } returns false

        repository.syncEntitlement()
        repository.syncEntitlement()

        coVerifyOrder { dataStore.setPremium(true); dataStore.setPremium(false) }
    }

    @Test
    fun `a failed sync never touches the entitlement`() = runTest {
        Failure.entries.forEach { failure ->
            coEvery { client.isPremium(any()) } throws error(failure)
            repository.syncEntitlement()
        }

        coVerify(exactly = 0) { dataStore.setPremium(any()) }
    }

    @Test
    fun `a customer change reported by the SDK re-reads the entitlement`() = runTest {
        coEvery { client.isPremium(any()) } returnsMany listOf(false, true)
        repository.syncEntitlement()

        onCustomerChanged.captured()
        advanceUntilIdle()

        coVerifyOrder { dataStore.setPremium(false); dataStore.setPremium(true) }
    }

    @Test
    fun `a sync that started before the purchase cannot overwrite it`() = runTest {
        val staleRead = CompletableDeferred<Boolean>()
        coEvery { client.isPremium(any()) } coAnswers { staleRead.await() }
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

    @Test
    fun `a paying user keeps premium offline when the cache has expired`() = runTest {
        storedPremium.value = true
        coEvery { client.isPremium(fresh = false) } returns false
        coEvery { client.isPremium(fresh = true) } throws error(Failure.NETWORK)

        repository.syncEntitlement()

        assertTrue(storedPremium.value)
    }

    @Test
    fun `a free user is never fetched from the server on every sync`() = runTest {
        coEvery { client.isPremium(fresh = false) } returns false

        repository.syncEntitlement()

        coVerify(exactly = 0) { client.isPremium(fresh = true) }
    }

    @Test
    fun `a double tap opens the store once and a later tap works`() = runTest {
        val sheet = CompletableDeferred<Boolean>()
        coEvery { client.purchase(any(), any()) } coAnswers { sheet.await() }

        repository.launchPurchaseFlow(activity, offer)
        repository.launchPurchaseFlow(activity, offer)
        sheet.complete(true)
        advanceUntilIdle()
        coVerify(exactly = 1) { client.purchase(any(), any()) }

        repository.launchPurchaseFlow(activity, offer)
        advanceUntilIdle()
        coVerify(exactly = 2) { client.purchase(any(), any()) }
    }

    @Test
    fun `an already owned plan is recovered instead of failing`() = runTest {
        coEvery { client.purchase(any(), any()) } throws error(Failure.ALREADY_OWNED)
        coEvery { client.restore() } returns true

        repository.purchaseEvents.test {
            repository.launchPurchaseFlow(activity, offer)
            assertEquals(BillingPurchaseResult.Success, awaitItem())
        }
        assertTrue(storedPremium.value)
    }

    @Test
    fun `an open store sheet does not block a sync`() = runTest {
        coEvery { client.purchase(any(), any()) } coAnswers { CompletableDeferred<Boolean>().await() }
        coEvery { client.isPremium(any()) } returns false
        repository.launchPurchaseFlow(activity, offer)

        repository.syncEntitlement()

        coVerify(exactly = 1) { client.isPremium(fresh = false) }
    }

    @Test
    fun `the widgets are redrawn only when the entitlement changes`() = runTest {
        coEvery { client.isPremium(any()) } returns true

        repository.syncEntitlement()
        repository.syncEntitlement()

        verify(exactly = 1) { widgets.triggerImmediateUpdate() }
    }

    @Test
    fun `a full disk or an SDK that cannot start never crashes`() = runTest {
        coEvery { client.isPremium(any()) } returns true
        coEvery { dataStore.setPremium(any()) } throws IOException()
        repository.syncEntitlement()

        every { client.start(any()) } throws IllegalStateException()
        assertTrue(BillingRepositoryImpl(client, dataStore, crashReporter, widgets).queryOffers().isEmpty())
        verify(exactly = 2) { crashReporter.recordNonFatal(any(), any()) }
    }
}
