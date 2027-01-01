package com.twofold.app.feature.health.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.insights.InsightNote
import com.twofold.app.domain.insights.InsightRange
import com.twofold.app.domain.insights.SeriesPoint
import com.twofold.app.domain.insights.YearlyHighlight
import com.twofold.app.domain.insights.YearlyReportData
import com.twofold.app.feature.health.period.flowOfName
import com.twofold.app.feature.health.period.labelRes
import com.twofold.app.ui.components.SegmentLabel
import java.time.Month
import java.time.format.TextStyle as MonthStyle

/** Cycle and period trends. Both partners see the same numbers; nothing here can be edited. */
@Composable
fun InsightsScreen(modifier: Modifier = Modifier, viewModel: InsightsViewModel = hiltViewModel()) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isLoading) return@Column
        if (!state.hasAnyPeriod) {
            InfoCard(R.string.ins_empty_title, R.string.ins_empty_body)
            return@Column
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            InsightsMode.entries.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = state.mode == m,
                    onClick = { viewModel.setMode(m) },
                    shape = SegmentedButtonDefaults.itemShape(i, InsightsMode.entries.size),
                ) { SegmentLabel(if (m == InsightsMode.TRENDS) R.string.ins_mode_trends else R.string.ins_mode_yearly) }
            }
        }
        when (state.mode) {
            InsightsMode.TRENDS -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(InsightRange.entries) { r ->
                        FilterChip(selected = state.range == r, onClick = { viewModel.setRange(r) }, label = { Text(stringResource(r.rangeLabelRes())) })
                    }
                }
                state.trends?.let { t ->
                    t.notes.forEach { NoteCard(it) }
                    if (t.avgCycle != null || t.avgPeriod != null) {
                        StatGroup(R.string.ins_group_cycle) {
                            StatLine(R.string.ins_stat_avg_cycle, R.string.ins_meaning_avg_cycle, t.avgCycle)
                            StatLine(R.string.ins_stat_shortest, R.string.ins_meaning_shortest, t.shortest)
                            StatLine(R.string.ins_stat_longest, R.string.ins_meaning_longest, t.longest)
                        }
                        StatGroup(R.string.ins_group_period) {
                            StatLine(R.string.ins_stat_avg_period, R.string.ins_meaning_avg_period, t.avgPeriod)
                        }
                    }
                    BarChart(R.string.ins_chart_cycles, R.string.ins_chart_cycles_hint, t.cycleLengths, ChartUnit.DAYS)
                    BarChart(R.string.ins_chart_periods, R.string.ins_chart_periods_hint, t.periodDurations, ChartUnit.DAYS)
                    BarChart(R.string.ins_chart_months, R.string.ins_chart_months_hint, t.monthlyActivity, ChartUnit.PERIODS)
                    FlowCard(t.flowPattern)
                }
                Text(stringResource(R.string.ins_estimate_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            InsightsMode.YEARLY -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.years) { y ->
                        FilterChip(selected = state.year == y, onClick = { viewModel.setYear(y) }, label = { Text(y.toString()) })
                    }
                }
                state.yearly?.let { YearlyCard(it) }
                Text(stringResource(R.string.ins_estimate_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun InsightRange.rangeLabelRes() = when (this) {
    InsightRange.ONE_MONTH -> R.string.ins_range_1m
    InsightRange.THREE_MONTHS -> R.string.ins_range_3m
    InsightRange.SIX_MONTHS -> R.string.ins_range_6m
    InsightRange.ONE_YEAR -> R.string.ins_range_1y
    InsightRange.ALL -> R.string.ins_range_all
}

@Composable
private fun InfoCard(titleRes: Int, bodyRes: Int) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(bodyRes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NoteCard(note: InsightNote) {
    val text = when (note) {
        is InsightNote.NeedMorePeriods -> stringResource(R.string.ins_note_need_more, note.needed)
        is InsightNote.FewCycles -> stringResource(R.string.ins_note_few_cycles, note.have, note.needed)
        is InsightNote.AverageCycle -> stringResource(R.string.ins_note_average, note.average, note.shortest, note.longest)
        is InsightNote.Consistent -> stringResource(R.string.ins_note_consistent, note.spreadDays)
        is InsightNote.Varies -> stringResource(R.string.ins_note_varies, note.spreadDays)
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** A titled card that holds a few [StatLine]s. */
@Composable
private fun StatGroup(titleRes: Int, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

/**
 * One statistic that explains itself: the name, the value with its unit ("28 days") and, underneath, one plain sentence
 * saying what the number means.
 */
@Composable
private fun StatLine(labelRes: Int, meaningRes: Int, days: Int?) {
    val value = if (days == null) stringResource(R.string.ins_days_none) else pluralStringResource(R.plurals.ins_days, days, days)
    val label = stringResource(labelRes)
    val meaning = stringResource(meaningRes)
    Column(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$label: $value. $meaning" },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        Text(meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What a chart's bars count, so the words under the chart carry a unit. */
private enum class ChartUnit { DAYS, PERIODS }

/** A simple bar chart drawn on a canvas, with a text description for screen readers. */
@Composable
private fun BarChart(titleRes: Int, hintRes: Int, points: List<SeriesPoint>, unit: ChartUnit) {
    val title = stringResource(titleRes)
    val bar = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            // What each bar stands for, in one sentence.
            Text(stringResource(hintRes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (points.isEmpty()) {
                Text(stringResource(R.string.ins_chart_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            // Every value carries its unit ("28 days", "2 periods") so no number stands alone.
            val resources = androidx.compose.ui.platform.LocalResources.current
            val description = points.joinToString { point ->
                val n = point.value.toInt()
                val amount = resources.getQuantityString(if (unit == ChartUnit.DAYS) R.plurals.ins_days else R.plurals.ins_periods, n, n)
                "${point.label}: $amount"
            }
            val max = points.maxOf { it.value }.coerceAtLeast(1f)
            Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = "$title. $description" }) {
                val slot = size.width / points.size
                val barWidth = (slot * 0.6f).coerceAtMost(28.dp.toPx())
                points.forEachIndexed { i, p ->
                    val h = size.height * (p.value / max)
                    val x = i * slot + (slot - barWidth) / 2
                    drawRoundRect(track, Offset(x, 0f), Size(barWidth, size.height), CornerRadius(4.dp.toPx()))
                    drawRoundRect(bar, Offset(x, size.height - h), Size(barWidth, h), CornerRadius(4.dp.toPx()))
                }
            }
            // Labels in text, so they stay readable at large text sizes.
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FlowCard(flows: List<Pair<String, Int>>) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.ins_chart_flow), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.ins_chart_flow_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (flows.isEmpty()) {
                Text(stringResource(R.string.ins_chart_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            flows.forEach { (name, count) ->
                val flow = flowOfName(name)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (flow != null) stringResource(flow.labelRes()) else name)
                    Text(pluralStringResource(R.plurals.ins_periods, count, count), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun YearlyCard(data: YearlyReportData) {
    val locale = LocalConfiguration.current.locales[0]
    if (!data.hasData) {
        InfoCard(R.string.ins_year_title, R.string.ins_empty_body)
        return
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.ins_year_title, data.year), style = MaterialTheme.typography.titleMedium)
            data.highlights.forEach { h ->
                Text(
                    when (h) {
                        is YearlyHighlight.PeriodsLogged -> pluralStringResource(R.plurals.ins_year_periods, h.count, h.count)
                        is YearlyHighlight.CycleRange -> stringResource(R.string.ins_year_range, h.shortest, h.longest)
                        is YearlyHighlight.MostActiveMonth -> stringResource(R.string.ins_year_busiest, Month.of(h.month).getDisplayName(MonthStyle.FULL, locale))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    StatGroup(R.string.ins_group_year_averages) {
        StatLine(R.string.ins_stat_avg_cycle, R.string.ins_meaning_avg_cycle, data.avgCycle)
        StatLine(R.string.ins_stat_avg_period, R.string.ins_meaning_avg_period, data.avgPeriod)
    }
    BarChart(
        R.string.ins_chart_months,
        R.string.ins_chart_months_hint,
        data.monthlyOverview.map { SeriesPoint(Month.of(it.month).getDisplayName(MonthStyle.SHORT, locale), it.count.toFloat()) },
        ChartUnit.PERIODS,
    )
}
