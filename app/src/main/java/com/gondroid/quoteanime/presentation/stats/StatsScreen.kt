package com.gondroid.quoteanime.presentation.stats

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gondroid.quoteanime.R
import com.gondroid.quoteanime.domain.model.RoutineStats
import com.gondroid.quoteanime.domain.model.StatsPeriod
import com.gondroid.quoteanime.ui.theme.QuoteAnimeTheme

@Composable
fun StatsScreen(onNavigateBack: () -> Unit, viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StatsContent(state, onNavigateBack, viewModel::onPeriodSelected)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsContent(state: StatsUiState, onNavigateBack: () -> Unit, onPeriodSelected: (StatsPeriod) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                StatsPeriod.entries.forEachIndexed { index, period ->
                    SegmentedButton(
                        selected = period == state.period,
                        onClick = { onPeriodSelected(period) },
                        shape = SegmentedButtonDefaults.itemShape(index, StatsPeriod.entries.size)
                    ) { Text(stringResource(period.label)) }
                }
            }
            val stats = state.stats
            when {
                stats == null -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
                    CircularProgressIndicator()
                }
                stats.expected == 0 -> Text(
                    text = stringResource(R.string.stats_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp)
                )
                else -> StatsCards(stats)
            }
        }
    }
}

@Composable
private fun StatsCards(stats: RoutineStats) {
    StatCard(stringResource(R.string.stats_percent_title), stringResource(R.string.stats_percent, stats.percent)) {
        LinearProgressIndicator(
            progress = { stats.percent / 100f },
            // The percentage next to it already says this.
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}
        )
        Text(
            text = comparison(stats),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    StatCard(
        stringResource(R.string.stats_completed_title),
        stringResource(R.string.stats_completed, stats.completed, stats.expected)
    )
    StatCard(
        stringResource(R.string.stats_streak_title),
        pluralStringResource(R.plurals.stats_days, stats.bestStreak, stats.bestStreak)
    )
}

@Composable
private fun comparison(stats: RoutineStats): String {
    val change = stats.percent - (stats.previousPercent ?: return stringResource(R.string.stats_no_previous))
    return when {
        change > 0 -> stringResource(R.string.stats_up, change)
        change < 0 -> stringResource(R.string.stats_down, -change)
        else -> stringResource(R.string.stats_same)
    }
}

@Composable
private fun StatCard(title: String, value: String, extra: @Composable () -> Unit = {}) {
    Card(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium)
            extra()
        }
    }
}

@get:StringRes
private val StatsPeriod.label: Int
    get() = when (this) {
        StatsPeriod.WEEK -> R.string.stats_week
        StatsPeriod.MONTH -> R.string.stats_month
        StatsPeriod.YEAR -> R.string.stats_year
    }

@Preview(showBackground = true, backgroundColor = 0xFF0C0C1E, fontScale = 1.5f)
@Composable
private fun StatsContentPreview() {
    QuoteAnimeTheme {
        StatsContent(StatsUiState(stats = RoutineStats(9, 12, 4, previousPercent = 60)), {}, {})
    }
}
