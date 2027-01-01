package com.gondroid.quoteanime.di

import com.gondroid.quoteanime.BuildConfig
import com.gondroid.quoteanime.domain.model.HabitTemplate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single place where plan-based limits live. Pure computation over the caller's current
 * entitlement (see [com.gondroid.quoteanime.domain.usecase.ObservePremiumStatusUseCase])
 * rather than owning that state itself, so it stays trivial to test and doesn't care
 * whether the entitlement comes from the local mock flag or, later, a verified Play
 * Billing purchase.
 *
 * While [paymentsEnabled] is false the subscription is not for sale: every entry to the
 * paywall is hidden, so the free plan has no limits to sell against — unlimited habits and
 * every template unlocked. Ads still follow the real entitlement, so they keep showing.
 */
@Singleton
class PremiumGate(val paymentsEnabled: Boolean) {

    @Inject constructor() : this(PAYMENTS_ON)

    fun maxActiveHabits(isPremium: Boolean): Int =
        if (isPremium || !paymentsEnabled) UNLIMITED_HABITS else FREE_HABIT_LIMIT

    /** Statistics and the streak protector stay hidden while nothing is for sale. */
    fun hasPremiumFeatures(isPremium: Boolean): Boolean = isPremium && paymentsEnabled

    fun protectedGapsPerMonth(isPremium: Boolean): Int =
        if (hasPremiumFeatures(isPremium)) PROTECTED_GAPS_PER_MONTH else 0

    /** Only for adding one: a widget already on the home screen keeps working. */
    fun canAddHabitWidget(isPremium: Boolean): Boolean = isPremium || !paymentsEnabled

    /** No theme is sold, whatever the remote list says: they belong to other brands. */
    fun availableTemplates(templates: List<HabitTemplate>): List<HabitTemplate> =
        templates.map { if (it.isPremiumOnly) it.copy(isPremiumOnly = false) else it }

    companion object {
        /**
         * Off until `premium_subscription` exists in Play Console. Flipping it back shows the
         * paywall entries and restores the free-plan limits; the billing code never left.
         */
        const val PAYMENTS_ENABLED = false

        /** What the app uses: [PAYMENTS_ENABLED], or a debug build run with `-PquoteAnime.payments=true`. */
        val PAYMENTS_ON: Boolean = PAYMENTS_ENABLED || BuildConfig.PAYMENTS_DEBUG
        const val PROTECTED_GAPS_PER_MONTH = 2
        const val FREE_HABIT_LIMIT = 3
        const val UNLIMITED_HABITS = Int.MAX_VALUE
    }
}
