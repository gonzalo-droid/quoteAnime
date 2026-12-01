package com.gondroid.quoteanime.domain.model

enum class StatsPeriod { WEEK, MONTH, YEAR }

data class RoutineStats(
    /** Habit-days completed and possible in the period, up to today. */
    val completed: Int,
    val expected: Int,
    /** Longest run of days with at least one habit completed, inside the period. */
    val bestStreak: Int,
    /** Same stretch of the previous period; null when no habit existed then. */
    val previousPercent: Int?
) {
    val percent: Int get() = percentOf(completed, expected)

    companion object {
        fun percentOf(completed: Int, expected: Int): Int =
            if (expected == 0) 0 else completed * 100 / expected
    }
}
