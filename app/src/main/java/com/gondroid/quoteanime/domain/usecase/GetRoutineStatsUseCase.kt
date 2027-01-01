package com.gondroid.quoteanime.domain.usecase

import com.gondroid.quoteanime.domain.model.Habit
import com.gondroid.quoteanime.domain.model.RoutineStats
import com.gondroid.quoteanime.domain.model.StatsPeriod
import com.gondroid.quoteanime.domain.repository.HabitRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

/** Active habits only: an archived one doesn't store when it stopped being expected. */
@OptIn(ExperimentalCoroutinesApi::class)
class GetRoutineStatsUseCase @Inject constructor(
    private val repository: HabitRepository,
    private val calculateStreak: CalculateStreakUseCase
) {
    operator fun invoke(period: StatsPeriod, today: LocalDate): Flow<RoutineStats> =
        repository.getActiveHabits().flatMapLatest { habits ->
            if (habits.isEmpty()) flowOf(emptyList())
            else combine(habits.map { habit -> repository.getCompletions(habit.id).map { habit to it } }) { it.toList() }
        }.map { history -> stats(history, period, today) }

    private fun stats(history: List<Pair<Habit, List<LocalDate>>>, period: StatsPeriod, today: LocalDate): RoutineStats {
        val start = when (period) {
            StatsPeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            StatsPeriod.MONTH -> today.withDayOfMonth(1)
            StatsPeriod.YEAR -> today.withDayOfYear(1)
        }
        val unit = when (period) {
            StatsPeriod.WEEK -> ChronoUnit.WEEKS
            StatsPeriod.MONTH -> ChronoUnit.MONTHS
            StatsPeriod.YEAR -> ChronoUnit.YEARS
        }
        val done = completed(history, start, today)
        val previousStart = start.minus(1, unit)
        val previousEnd = today.minus(1, unit)
        val previousExpected = expected(history, previousStart, previousEnd)
        return RoutineStats(
            completed = done.size,
            expected = expected(history, start, today),
            bestStreak = calculateStreak(done, today).best,
            previousPercent = if (previousExpected == 0) null else RoutineStats.percentOf(
                completed(history, previousStart, previousEnd).size, previousExpected
            )
        )
    }

    private fun completed(history: List<Pair<Habit, List<LocalDate>>>, start: LocalDate, end: LocalDate) =
        history.flatMap { (habit, dates) -> dates.filter { it in start..end && habit.isActiveOn(it) } }

    private fun expected(history: List<Pair<Habit, List<LocalDate>>>, start: LocalDate, end: LocalDate): Int =
        history.sumOf { (habit, _) ->
            val from = maxOf(start, habit.startDate)
            val to = habit.endDate?.let { minOf(end, it) } ?: end
            (ChronoUnit.DAYS.between(from, to) + 1).coerceAtLeast(0).toInt()
        }
}
