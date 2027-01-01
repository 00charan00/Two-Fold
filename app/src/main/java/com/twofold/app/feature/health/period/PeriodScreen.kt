package com.twofold.app.feature.health.period

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.Dates
import com.twofold.app.domain.cycle.PeriodDays
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** An open period lists at most this many days in the history card. */
private const val OPEN_PERIOD_DAYS_SHOWN = 14

/**
 * The girl's Health tab: say when a period starts and ends, record each day's flow, and fix the history. Only the
 * person whose profile says Girl sees this (the server rules enforce it too). Predictions and the calendar come in the
 * next step, so nothing here is an estimate.
 */
@Composable
fun PeriodScreen(viewModel: PeriodViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dialogError by viewModel.dialogError.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val format = Dates.medium(locale)

    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) } }

    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var addingNextId by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "title") {
                Text(
                    text = stringResource(R.string.period_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            item(key = "status") { StatusCard(state, format) }
            item(key = "actions") {
                if (state.inProgress != null) {
                    Button(onClick = viewModel::endToday, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.period_btn_ended))
                    }
                } else if (state.coveringToday == null) {
                    Button(onClick = viewModel::startToday, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.period_btn_started))
                    }
                }
            }
            if (state.coveringToday != null) {
                item(key = "flow") { TodayFlowCard(state.todayFlow, onPick = { viewModel.setFlow(state.today, it) }) }
            }
            state.staleOpen?.let { stale ->
                item(key = "stale") {
                    val since = LocalDate.parse(stale.start).format(format)
                    Text(
                        stringResource(R.string.period_stale_open, since),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            item(key = "historyTitle") {
                Text(stringResource(R.string.period_history), style = MaterialTheme.typography.titleMedium)
            }
            if (state.periods.isEmpty() && !state.isLoading) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.period_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.periods, key = { it.id }) { period ->
                HistoryItem(
                    period, state.today, format,
                    onClick = { editingId = period.id },
                    onDelete = { deletingId = period.id },
                    onAddNextDay = { addingNextId = period.id },
                )
            }
            item(key = "add") {
                OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.period_add_past))
                }
            }
        }
    }

    val addingNext = state.periods.firstOrNull { it.id == addingNextId }
    val nextDate = addingNext?.let { PeriodDays.nextDayToAdd(it, state.today) }
    if (addingNext != null && nextDate != null) {
        AddNextDayDialog(
            date = nextDate,
            format = format,
            onPick = { flow ->
                viewModel.setFlow(nextDate, flow)
                addingNextId = null
            },
            onDismiss = { addingNextId = null },
        )
    }

    val deleting = state.periods.firstOrNull { it.id == deletingId }
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deletingId = null },
            title = { Text(stringResource(R.string.period_delete_title)) },
            text = {
                val startText = LocalDate.parse(deleting.start).format(format)
                Text(
                    // A one-day period reads "on 1 Jan", not "from 1 Jan to 1 Jan".
                    if (deleting.end == deleting.start) {
                        stringResource(R.string.period_delete_named_one_day, startText)
                    } else {
                        stringResource(
                            R.string.period_delete_named,
                            startText,
                            deleting.end?.let { LocalDate.parse(it).format(format) } ?: stringResource(R.string.period_still_going),
                        )
                    },
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.delete(deleting.id, onDeleted = { deletingId = null }) }) {
                    Text(stringResource(R.string.period_delete))
                }
            },
            dismissButton = { TextButton(onClick = { deletingId = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    val editing = state.periods.firstOrNull { it.id == editingId }
    if (editing != null || adding) {
        val close = {
            editingId = null
            adding = false
            viewModel.clearDialogError()
        }
        PeriodEditDialog(
            initial = editing,
            today = state.today,
            errorRes = dialogError,
            onSave = { viewModel.save(it, onSaved = close) },
            onDelete = editing?.let { { viewModel.delete(it.id, onDeleted = close) } },
            onDismiss = close,
        )
    }
}

@Composable
private fun StatusCard(state: PeriodUiState, format: java.time.format.DateTimeFormatter) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val running = state.inProgress
            if (running != null && state.dayNumber != null) {
                Text(stringResource(R.string.period_status_in_progress, state.dayNumber), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.period_status_started, LocalDate.parse(running.start).format(format)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    stringResource(if (state.lastStart == null) R.string.period_status_never else R.string.period_status_none),
                    style = MaterialTheme.typography.titleLarge,
                )
                state.lastStart?.let {
                    Text(stringResource(R.string.period_status_last, it.format(format)), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayFlowCard(selected: DailyFlow?, onPick: (DailyFlow) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.period_today_flow), style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DailyFlow.entries.forEach { flow ->
                    FilterChip(
                        selected = selected == flow,
                        onClick = { onPick(flow) },
                        label = { Text(stringResource(flow.labelRes())) },
                    )
                }
            }
        }
    }
}

/** "Add next day": the day after the period's end, and how heavy the flow was on it. "None" is not offered: it is not a period day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddNextDayDialog(
    date: LocalDate,
    format: java.time.format.DateTimeFormatter,
    onPick: (DailyFlow) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.period_add_next_day)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(date.format(format), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.period_add_next_day_ask), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DailyFlow.entries.filter { it != DailyFlow.NONE }.forEach { flow ->
                        FilterChip(selected = false, onClick = { onPick(flow) }, label = { Text(stringResource(flow.labelRes())) })
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun HistoryItem(
    period: PeriodRecord,
    today: LocalDate,
    format: java.time.format.DateTimeFormatter,
    /** Null on the read-only view (his view of her cycle): the card is then not tappable and has no delete button. */
    onClick: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    /** Null on the read-only view. Otherwise tapping "Add next day" asks for the flow of the day after the period's end. */
    onAddNextDay: (() -> Unit)? = null,
) {
    val start = LocalDate.parse(period.start)
    val end = period.end?.let { LocalDate.parse(it) }
    Card(
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (end == null) {
                        stringResource(R.string.period_item_open, start.format(format))
                    } else if (end == start) {
                        start.format(format)
                    } else {
                        stringResource(R.string.period_item_range, start.format(format), end.format(format))
                    },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).padding(top = 8.dp),
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.period_delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (onAddNextDay != null && PeriodDays.nextDayToAdd(period, today) != null) {
                TextButton(onClick = onAddNextDay) { Text(stringResource(R.string.period_add_next_day)) }
            }
            // A week-style strip: one calendar cell per day with the flow as drops. It wraps after seven or so days.
            // A period still going lists the days up to today.
            val last = end ?: minOf(today, start.plusDays(OPEN_PERIOD_DAYS_SHOWN - 1L))
            if (period.dailyFlow.isEmpty()) {
                Text(
                    stringResource(if (onClick != null) R.string.period_history_no_flow else R.string.period_history_no_flow_view),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    var day = start
                    while (!day.isAfter(last)) {
                        // A day recorded as "none" is not shown (no date, no cell); days not recorded at all show a dash.
                        val flow = PeriodDays.flowOn(period, day)
                        if (flow != DailyFlow.NONE) DayFlowCell(day, flow)
                        day = day.plusDays(1)
                    }
                }
            }
        }
    }
}
