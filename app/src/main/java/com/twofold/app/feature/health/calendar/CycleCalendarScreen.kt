package com.twofold.app.feature.health.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.Dates
import com.twofold.app.domain.cycle.CycleCalendar
import com.twofold.app.domain.cycle.CycleSummary
import com.twofold.app.domain.cycle.DayMarks
import com.twofold.app.domain.cycle.FertilityView
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.Phase
import com.twofold.app.feature.health.period.HistoryItem
import com.twofold.app.ui.components.LegendBar
import com.twofold.app.feature.health.period.labelRes
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields

/**
 * The cycle calendar: a month grid with her logged periods, the expected next ones and the estimated ovulation day, a thin
 * phase bar under each day, and (only if she switches it on) estimated safe days. Everything except logged periods is an
 * estimate and is labelled as one. Tapping a day shows what is known about it and lets her log or remove its flow.
 */
@Composable
fun CycleCalendarScreen(readOnly: Boolean = false, viewModel: CycleCalendarViewModel = hiltViewModel()) {
    // His view of her cycle: nothing can be logged. Safe days follow her switch, so he sees them when she turns them on.
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }

    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) } }

    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(state.today).toString()) }
    val month = YearMonth.parse(monthText)
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmSafe by rememberSaveable { mutableStateOf(false) }

    val weeks = remember(state, month, firstDay) {
        CycleCalendar.month(month, firstDay, state.periods, state.settings, state.today, state.safeDays)
    }
    val summary = remember(state) { CycleCalendar.summary(state.periods, state.settings, state.today, state.safeDays) }
    val format = remember(locale) { Dates.medium(locale) }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MonthHeader(
                title = month.format(Dates.monthYear(locale)),
                onPrevious = { monthText = month.minusMonths(1).toString() },
                onNext = { monthText = month.plusMonths(1).toString() },
            )
            WeekdayRow(firstDay, locale)
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        DayCell(
                            marks = day,
                            description = dayDescription(day, day.date.format(format)),
                            onClick = { selected = day.date.toString() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Legend(safeDays = state.safeDays)
            NextPeriodCard(summary, format)
            if (readOnly) {
                Text(
                    stringResource(R.string.cal_view_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Her past periods, the same cards she sees but without the delete button, and not tappable.
                Text(stringResource(R.string.period_history), style = MaterialTheme.typography.titleMedium)
                val history = state.periods.sortedByDescending { it.start }
                if (history.isEmpty()) {
                    Text(
                        stringResource(R.string.period_history_view_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                history.forEach { HistoryItem(it, state.today, format, onClick = null, onDelete = null) }
                // Read-only: no switch, just the estimate while she has it on.
                if (state.safeDays) SafeDaysCard(enabled = true, fertility = summary.fertility, format = format, onToggle = null)
            } else {
                SafeDaysCard(
                    enabled = state.safeDays,
                    fertility = summary.fertility,
                    format = format,
                    onToggle = { wantOn -> if (wantOn) confirmSafe = true else viewModel.setSafeDays(false) },
                )
            }
        }
    }

    selected?.let { text ->
        val date = LocalDate.parse(text)
        val marks = remember(state, date, firstDay) {
            CycleCalendar.month(YearMonth.from(date), firstDay, state.periods, state.settings, state.today, state.safeDays)
                .flatten().first { it.date == date }
        }
        DayDialog(
            marks = marks,
            today = state.today,
            readOnly = readOnly,
            format = Dates.full(locale),
            onFlow = { viewModel.setFlow(date, it) },
            onRemove = { viewModel.clearDay(date) },
            onDismiss = { selected = null },
        )
    }

    if (confirmSafe) {
        AlertDialog(
            onDismissRequest = { confirmSafe = false },
            title = { Text(stringResource(R.string.safe_confirm_title)) },
            text = { Text(stringResource(R.string.safe_confirm_body)) },
            confirmButton = {
                Button(onClick = { confirmSafe = false; viewModel.setSafeDays(true) }) { Text(stringResource(R.string.safe_confirm_yes)) }
            },
            dismissButton = { TextButton(onClick = { confirmSafe = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun MonthHeader(title: String, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(R.string.cal_prev_month))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(R.string.cal_next_month))
        }
    }
}

@Composable
private fun WeekdayRow(firstDay: java.time.DayOfWeek, locale: java.util.Locale) {
    Row(Modifier.fillMaxWidth()) {
        (0..6).forEach { i ->
            val day = firstDay.plus(i.toLong())
            Text(
                text = day.getDisplayName(java.time.format.TextStyle.NARROW, locale),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(safeDays: Boolean) {
    val scheme = MaterialTheme.colorScheme
    // Folded by default like every calendar legend; the preview shows the main marks without words.
    LegendBar(
        preview = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Swatch(fill = scheme.primary.copy(alpha = 0.75f))
                Swatch(fill = scheme.primary.copy(alpha = 0.12f), border = scheme.primary.copy(alpha = 0.7f))
                Swatch(fill = scheme.secondaryContainer, border = scheme.secondary)
                Swatch(fill = Color.Transparent, border = scheme.onSurface)
                Phase.entries.forEach { phase ->
                    Box(Modifier.width(12.dp).height(4.dp).background(phaseColor(phase), RoundedCornerShape(2.dp)))
                }
            }
        },
    ) {
    Column(modifier = Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LegendItem(stringResource(R.string.cal_legend_period)) { Swatch(fill = scheme.primary.copy(alpha = 0.75f)) }
            LegendItem(stringResource(R.string.cal_legend_predicted)) {
                Swatch(fill = scheme.primary.copy(alpha = 0.12f), border = scheme.primary.copy(alpha = 0.7f))
            }
            LegendItem(stringResource(R.string.cal_legend_ovulation)) { Swatch(fill = scheme.secondaryContainer, border = scheme.secondary) }
            LegendItem(stringResource(R.string.cal_legend_today)) { Swatch(fill = Color.Transparent, border = scheme.onSurface) }
            if (safeDays) {
                LegendItem(stringResource(R.string.cal_legend_fertile)) { Box(Modifier.size(10.dp).background(scheme.tertiary, CircleShape)) }
                LegendItem(stringResource(R.string.cal_legend_safe)) { Box(Modifier.size(10.dp).border(1.5.dp, scheme.tertiary, CircleShape)) }
            }
        }
        Text(stringResource(R.string.cal_legend_phase), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Phase.entries.forEach { phase ->
                LegendItem(stringResource(phase.labelRes())) {
                    Box(Modifier.width(18.dp).height(4.dp).background(phaseColor(phase), RoundedCornerShape(2.dp)))
                }
            }
        }
    }
    }
}

@Composable
private fun LegendItem(label: String, mark: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        mark()
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Swatch(fill: Color, border: Color? = null) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .size(14.dp)
            .background(fill, shape)
            .then(if (border != null) Modifier.border(1.5.dp, border, shape) else Modifier),
    )
}

@Composable
private fun NextPeriodCard(summary: CycleSummary, format: DateTimeFormatter) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.cal_next_title), style = MaterialTheme.typography.titleMedium)
            val start = summary.nextStart
            val end = summary.nextEnd
            val days = summary.daysUntil
            if (!summary.hasHistory || start == null || end == null || days == null) {
                Text(stringResource(R.string.cal_next_none), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    stringResource(
                        R.string.cal_next_expected,
                        if (start == end) start.format(format) else stringResource(R.string.period_item_range, start.format(format), end.format(format)),
                    ),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    when {
                        days > 0 -> pluralStringResource(R.plurals.cal_next_in_days, days, days)
                        days == 0 -> stringResource(R.string.cal_next_today)
                        else -> pluralStringResource(R.plurals.cal_next_overdue, -days, -days)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(if (summary.usingDefaults) R.string.cal_next_defaults else R.string.cal_next_based, summary.avgCycle),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(stringResource(summary.confidence.labelRes()), style = MaterialTheme.typography.labelLarge)
            }
            summary.todayPhase?.let {
                Text(
                    stringResource(R.string.cal_phase_today, stringResource(it.phase.labelRes()), it.cycleDay),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/**
 * Optional safe days: she owns the switch (off until she turns it on); while it is on both of them see the estimate. A
 * null [onToggle] is his read-only view, with no switch.
 */
@Composable
private fun SafeDaysCard(enabled: Boolean, fertility: FertilityView?, format: DateTimeFormatter, onToggle: ((Boolean) -> Unit)?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.safe_title), style = MaterialTheme.typography.titleMedium)
                    if (onToggle != null) Text(stringResource(R.string.safe_intro), style = MaterialTheme.typography.bodySmall)
                }
                if (onToggle != null) Switch(checked = enabled, onCheckedChange = onToggle)
            }
            if (enabled && fertility != null) FertilityStatus(fertility, format)
        }
    }
}

@Composable
private fun FertilityStatus(f: FertilityView, format: DateTimeFormatter) {
    val unavailable = f.availability.unavailableRes()
    if (unavailable != null) {
        Text(stringResource(unavailable), style = MaterialTheme.typography.bodyMedium)
        return
    }
    Text(
        stringResource(if (f.todaySafe) R.string.safe_today_safe else R.string.safe_today_not),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    if (!f.todaySafe) {
        Text(
            stringResource(
                when {
                    f.todayIsPeriod -> R.string.safe_today_why_period
                    f.todayFertile -> R.string.safe_today_why_fertile
                    else -> R.string.safe_today_why_unknown
                },
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    val start = f.nextSafeStart
    val end = f.nextSafeEnd
    Text(
        when {
            start == null || end == null -> stringResource(R.string.safe_none_ahead)
            f.todaySafe -> stringResource(R.string.safe_until, end.format(format))
            start == end -> stringResource(R.string.safe_next_day, start.format(format))
            else -> stringResource(R.string.safe_next_range, start.format(format), end.format(format))
        },
        style = MaterialTheme.typography.bodyMedium,
    )
    f.method?.let { Text(stringResource(it.labelRes()), style = MaterialTheme.typography.labelSmall) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayDialog(
    marks: DayMarks,
    today: LocalDate,
    readOnly: Boolean,
    format: DateTimeFormatter,
    onFlow: (DailyFlow) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(marks.date.format(format)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val flowName = marks.flow
                if (marks.logged) {
                    Text(
                        if (flowName != null) {
                            stringResource(R.string.cal_day_logged_flow, stringResource(flowName.labelRes()))
                        } else {
                            stringResource(R.string.cal_day_logged)
                        },
                    )
                } else {
                    Text(stringResource(R.string.cal_day_nothing))
                }
                if (marks.predicted) Text(stringResource(R.string.cal_day_predicted))
                if (marks.ovulation) Text(stringResource(R.string.cal_day_ovulation))
                marks.phase?.let { Text(stringResource(R.string.cal_day_phase, stringResource(it.labelRes()))) }
                if (marks.fertile) Text(stringResource(R.string.cal_day_fertile))
                if (marks.safe) Text(stringResource(R.string.cal_day_safe))
                if (!readOnly && !marks.date.isAfter(today)) {
                    Text(stringResource(R.string.cal_day_log_flow), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DailyFlow.entries.forEach { flow ->
                            FilterChip(
                                selected = marks.logged && marks.flow == flow,
                                onClick = { onFlow(flow) },
                                label = { Text(stringResource(flow.labelRes())) },
                            )
                        }
                    }
                    if (marks.logged) {
                        TextButton(onClick = { onRemove(); onDismiss() }) {
                            Text(stringResource(R.string.cal_day_remove), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cal_day_close)) } },
    )
}
