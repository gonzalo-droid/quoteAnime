package com.gondroid.quoteanime.presentation.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gondroid.quoteanime.domain.model.RoutineStats
import com.gondroid.quoteanime.domain.model.StatsPeriod
import com.gondroid.quoteanime.domain.usecase.GetRoutineStatsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** [stats] is null while loading. */
data class StatsUiState(
    val period: StatsPeriod = StatsPeriod.WEEK,
    val stats: RoutineStats? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatsViewModel @Inject constructor(
    getRoutineStats: GetRoutineStatsUseCase,
    clock: Clock
) : ViewModel() {

    private val period = MutableStateFlow(StatsPeriod.WEEK)

    val uiState: StateFlow<StatsUiState> = period
        .flatMapLatest { period ->
            getRoutineStats(period, LocalDate.now(clock)).map { StatsUiState(period, it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun onPeriodSelected(selected: StatsPeriod) {
        period.value = selected
    }
}
