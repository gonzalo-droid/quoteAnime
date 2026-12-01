package com.gondroid.quoteanime.domain.usecase

import com.gondroid.quoteanime.domain.model.Habit
import com.gondroid.quoteanime.domain.model.RoutineStats
import com.gondroid.quoteanime.domain.model.StatsPeriod
import com.gondroid.quoteanime.domain.repository.HabitRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class GetRoutineStatsUseCaseTest {

    private val wednesday = LocalDate.parse("2026-07-22")
    private val repository = mockk<HabitRepository>()
    private val useCase = GetRoutineStatsUseCase(repository, CalculateStreakUseCase())

    private fun given(vararg habits: Pair<Habit, List<String>>) {
        every { repository.getActiveHabits() } returns flowOf(habits.map { it.first })
        habits.forEach { (habit, dates) ->
            every { repository.getCompletions(habit.id) } returns flowOf(dates.map(LocalDate::parse))
        }
    }

    private fun habit(id: String, start: String, end: String? = null) = Habit(
        id = id, title = id, iconKey = "book", colorIndex = 0,
        startDate = LocalDate.parse(start), endDate = end?.let(LocalDate::parse)
    )

    private suspend fun stats(period: StatsPeriod) = useCase(period, wednesday).first()

    @Test
    fun `a week counts monday to today and compares with the same days of the previous one`() = runTest {
        // Previous week: Mon-Wed has 1 of 3; its Friday must not count.
        given(habit("a", "2026-01-01") to listOf("2026-07-20", "2026-07-21", "2026-07-13", "2026-07-17"))

        assertEquals(RoutineStats(completed = 2, expected = 3, bestStreak = 2, previousPercent = 33), stats(StatsPeriod.WEEK))
        assertEquals(66, stats(StatsPeriod.WEEK).percent)
    }

    @Test
    fun `days before a habit started or after it ended are not expected`() = runTest {
        given(
            habit("new", "2026-07-21") to listOf("2026-07-22"),
            habit("ended", "2026-07-01", "2026-07-20") to listOf("2026-07-20")
        )

        assertEquals(2, stats(StatsPeriod.WEEK).completed)
        assertEquals(3, stats(StatsPeriod.WEEK).expected)
    }

    @Test
    fun `no habits, or none started yet, is zero percent with nothing to compare`() = runTest {
        given()
        assertEquals(RoutineStats(0, 0, 0, null), stats(StatsPeriod.MONTH))
        given(habit("future", "2026-08-01") to emptyList())
        assertEquals(0, stats(StatsPeriod.MONTH).percent)
        assertEquals(0, stats(StatsPeriod.MONTH).expected)
    }

    @Test
    fun `month and year start on their first day`() = runTest {
        given(habit("a", "2026-01-01") to listOf("2026-06-30", "2026-07-01"))

        assertEquals(22, stats(StatsPeriod.MONTH).expected)
        assertEquals(1, stats(StatsPeriod.MONTH).completed)
        assertEquals(203, stats(StatsPeriod.YEAR).expected)
        assertEquals(2, stats(StatsPeriod.YEAR).bestStreak)
    }

    @Test
    fun `the previous month is clamped to its last day`() = runTest {
        // 31 March compares with the 28 days of February, 7 of them done.
        given(habit("a", "2026-01-01") to (1..7).map { "2026-02-0$it" })

        assertEquals(25, useCase(StatsPeriod.MONTH, LocalDate.parse("2026-03-31")).first().previousPercent)
    }
}
