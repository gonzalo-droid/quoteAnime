package com.gondroid.quoteanime.domain.usecase

import com.gondroid.quoteanime.di.PremiumGate
import com.gondroid.quoteanime.domain.repository.HabitRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class UnarchiveHabitUseCaseTest {

    private val repository = mockk<HabitRepository>(relaxed = true)

    private fun useCase(paymentsEnabled: Boolean, isPremium: Boolean = false) = UnarchiveHabitUseCase(
        repository, PremiumGate(paymentsEnabled), mockk { every { this@mockk.invoke() } returns flowOf(isPremium) }
    )

    @Test
    fun `the free limit also applies to restoring`() = runTest {
        coEvery { repository.countActiveHabits() } returns 3

        assertEquals(false, useCase(paymentsEnabled = true)("h1"))
        coVerify(exactly = 0) { repository.unarchiveHabit(any()) }
    }

    @Test
    fun `premium, payments off or room left restore it`() = runTest {
        coEvery { repository.countActiveHabits() } returns 3
        assertEquals(true, useCase(paymentsEnabled = true, isPremium = true)("h1"))
        assertEquals(true, useCase(paymentsEnabled = false)("h1"))
        coEvery { repository.countActiveHabits() } returns 2
        assertEquals(true, useCase(paymentsEnabled = true)("h1"))

        coVerify(exactly = 3) { repository.unarchiveHabit("h1") }
    }
}
