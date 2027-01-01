package com.gondroid.quoteanime.domain.usecase

import com.gondroid.quoteanime.di.PremiumGate
import com.gondroid.quoteanime.domain.repository.HabitRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Restores an archived habit back into the active "Mi rutina" list. */
class UnarchiveHabitUseCase @Inject constructor(
    private val repository: HabitRepository,
    private val premiumGate: PremiumGate,
    private val observePremiumStatus: ObservePremiumStatusUseCase
) {
    /** @return `false`, restoring nothing, when the plan's limit of active habits is reached. */
    suspend operator fun invoke(habitId: String): Boolean {
        val max = premiumGate.maxActiveHabits(observePremiumStatus().first())
        if (repository.countActiveHabits() >= max) return false
        repository.unarchiveHabit(habitId)
        return true
    }
}
