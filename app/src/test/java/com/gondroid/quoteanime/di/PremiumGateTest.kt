package com.gondroid.quoteanime.di

import com.gondroid.quoteanime.domain.model.DefaultHabitTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumGateTest {

    private val paid = PremiumGate(paymentsEnabled = true)
    private val free = PremiumGate(paymentsEnabled = false)

    @Test
    fun `given payments on, when the user is not premium, then the free limit applies`() {
        assertEquals(PremiumGate.FREE_HABIT_LIMIT, paid.maxActiveHabits(isPremium = false))
        assertEquals(PremiumGate.UNLIMITED_HABITS, paid.maxActiveHabits(isPremium = true))
    }

    @Test
    fun `given payments off, when the user is not premium, then habits are unlimited`() {
        assertEquals(PremiumGate.UNLIMITED_HABITS, free.maxActiveHabits(isPremium = false))
    }

    @Test
    fun `given payments on, when the remote list locks a theme, then it is free anyway`() {
        val locked = DefaultHabitTemplates.ALL.map { it.copy(isPremiumOnly = true) }

        assertEquals(DefaultHabitTemplates.ALL, paid.availableTemplates(locked))
    }

    @Test
    fun `given payments off, when templates are filtered, then none stays premium-only`() {
        val templates = free.availableTemplates(DefaultHabitTemplates.ALL)

        assertEquals(DefaultHabitTemplates.ALL.map { it.id }, templates.map { it.id })
        assertTrue(templates.none { it.isPremiumOnly })
    }

    @Test
    fun `the shipped build keeps payments off`() {
        // Flip this test together with PAYMENTS_ENABLED once the subscription exists in Play Console.
        // The constant, not PAYMENTS_ON: a debug run with -PquoteAnime.payments=true may turn that on.
        assertEquals(false, PremiumGate.PAYMENTS_ENABLED)
    }

    @Test
    fun `premium features need payments on and premium`() {
        assertTrue(paid.hasPremiumFeatures(isPremium = true))
        assertEquals(false, paid.hasPremiumFeatures(isPremium = false))
        assertEquals(false, free.hasPremiumFeatures(isPremium = true))
        assertEquals(2, paid.protectedGapsPerMonth(isPremium = true))
        assertEquals(0, paid.protectedGapsPerMonth(isPremium = false))
    }

    @Test
    fun `the habit widget is locked only when it can be bought`() {
        assertTrue(free.canAddHabitWidget(isPremium = false))
        assertTrue(paid.canAddHabitWidget(isPremium = true))
        assertEquals(false, paid.canAddHabitWidget(isPremium = false))
    }

    @Test
    fun `no bundled theme is sold`() {
        assertTrue(DefaultHabitTemplates.ALL.none { it.isPremiumOnly })
    }
}
