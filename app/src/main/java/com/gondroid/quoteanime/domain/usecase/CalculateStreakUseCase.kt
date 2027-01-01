package com.gondroid.quoteanime.domain.usecase

import com.gondroid.quoteanime.domain.model.StreakState
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * Pure function: given the dates a habit was completed, returns the streak state.
 * A streak stays alive while the most recent completion is today or yesterday.
 *
 * The streak protector bridges up to `protectedGapsPerMonth` single missed days per calendar
 * month. A bridged day keeps the streak but doesn't add to it; two missed days in a row break it.
 */
class CalculateStreakUseCase @Inject constructor() {

    operator fun invoke(dates: List<LocalDate>, today: LocalDate, protectedGapsPerMonth: Int = 0): StreakState {
        val sorted = dates.distinct().sorted()
        if (sorted.isEmpty()) return StreakState()

        val usedGaps = mutableMapOf<YearMonth, Int>()
        fun protect(missed: LocalDate): Boolean {
            val month = YearMonth.from(missed)
            val used = usedGaps[month] ?: 0
            if (used >= protectedGapsPerMonth) return false
            usedGaps[month] = used + 1
            return true
        }

        var run = 1
        var best = 1
        for (index in 1 until sorted.size) {
            val continues = when (ChronoUnit.DAYS.between(sorted[index - 1], sorted[index])) {
                1L -> true
                2L -> protect(sorted[index].minusDays(1))
                else -> false
            }
            run = if (continues) run + 1 else 1
            best = maxOf(best, run)
        }

        val last = sorted.last()
        val isAlive = when (ChronoUnit.DAYS.between(last, today)) {
            0L, 1L -> true
            2L -> protect(today.minusDays(1))
            else -> false
        }

        return StreakState(
            current = if (isAlive) run else 0,
            best = best,
            lastCompletedDate = last,
            completedToday = last == today
        )
    }
}
