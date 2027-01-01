package com.twofold.app.feature.office

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.PatternPeriodEdit
import com.twofold.app.domain.model.WeekLetters
import com.twofold.app.domain.model.WeeklyPattern
import com.twofold.app.domain.model.WorkMode
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.feature.trips.formatTripDate
import com.twofold.app.ui.components.ClickableField
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private fun messageText(context: Context, messageRes: Int): String = context.getString(messageRes)

/** Which quarter-schedule dialog is open: none, a new schedule, or an existing one (by its start date). */
private sealed interface ScheduleTarget {
    data object New : ScheduleTarget
    data class Existing(val startDate: LocalDate) : ScheduleTarget
}

/**
 * My usual week (for each weekday, office, home or off) and my quarter schedules: a usual week that starts on a date and can
 * alternate over several weeks, added each time the office gives new days. Holidays, leave and one-off changes are added on
 * top of whatever applies.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatternScreen(
    onClose: () -> Unit,
    viewModel: PatternViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var target by remember { mutableStateOf<ScheduleTarget?>(null) }

    LaunchedEffect(state.finished) { if (state.finished) onClose() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.office_my_week), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        val modes = state.modes
        if (modes == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(if (state.hasSaved) R.string.office_week_hint else R.string.office_week_hint_new),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val firstDay = WeekFields.of(locale).firstDayOfWeek
            val options = WorkMode.entries
            for (i in 0 until 7) {
                val day = DayOfWeek.of(((firstDay.value - 1 + i) % 7) + 1)
                Text(day.getDisplayName(TextStyle.FULL, locale), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = modes[day] == option,
                            onClick = { viewModel.setMode(day, option) },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        ) { Text(stringResource(option.labelRes()), maxLines = 1) }
                    }
                }
            }
            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.common_save))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(stringResource(R.string.office_schedules_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.office_schedules_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.office_schedules_legend),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.myPeriods.isEmpty()) {
                Text(stringResource(R.string.office_schedules_empty), style = MaterialTheme.typography.bodyMedium)
            }
            state.myPeriods.forEach { period ->
                ScheduleCard(
                    period = period,
                    locale = locale,
                    inUse = period.startDate == state.inUseStart,
                    onClick = { target = ScheduleTarget.Existing(period.startDate) },
                    onDelete = { viewModel.deleteSchedule(period.startDate) },
                )
            }
            OutlinedButton(onClick = { target = ScheduleTarget.New }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.office_schedule_add))
            }

            PartnerWeekCard(state.partnerName, state.partnerPattern, state.partnerPeriods, locale)
        }
    }

    val current = target
    if (current != null) {
        val existing = (current as? ScheduleTarget.Existing)?.let { t -> state.myPeriods.firstOrNull { it.startDate == t.startDate } }
        if (current is ScheduleTarget.Existing && existing == null) {
            target = null // removed while the dialog was open
        } else {
            ScheduleDialog(
                initial = existing,
                today = state.today,
                onSave = { edit -> viewModel.saveSchedule(edit, existing?.startDate) { target = null } },
                onDelete = existing?.let { p -> { viewModel.deleteSchedule(p.startDate) { target = null } } },
                onDismiss = { target = null },
            )
        }
    }
}

/** One quarter schedule: when it starts, how many weeks it repeats over, and every week on a line of marks. */
@Composable
private fun ScheduleCard(period: PatternPeriod, locale: Locale, inUse: Boolean, onClick: (() -> Unit)?, onDelete: (() -> Unit)?) {
    Card(
        modifier = Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        val from = stringResource(R.string.office_schedule_from, period.startDate.formatTripDate())
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(from, style = MaterialTheme.typography.titleMedium)
                if (inUse) {
                    Text(
                        stringResource(R.string.office_schedule_in_use),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    pluralStringResource(R.plurals.office_schedule_repeats, period.repeatWeeks, period.repeatWeeks),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                period.weeks.forEachIndexed { index, week ->
                    Text(
                        stringResource(R.string.office_schedule_week_line, index + 1, weekMarks(week, locale)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (onDelete != null) {
                // A quarter schedule belongs to one person, so deleting it only asks "Are you sure?".
                com.twofold.app.ui.components.DeleteIconButton(itemName = from, needsPartner = false, onConfirm = onDelete)
            }
        }
    }
}

/** "Mon O · Tue O · Wed H · Thu – ..." for one week, Monday first. */
private fun weekMarks(week: Map<DayOfWeek, WorkMode>, locale: Locale): String =
    DayOfWeek.entries.joinToString(" · ") { day -> "${day.getDisplayName(TextStyle.SHORT, locale)} ${(week[day] ?: WorkMode.OFF).mark()}" }

/**
 * Add or edit a quarter schedule: the date it starts, how many weeks it repeats over (1 to 4), each week's days, and which
 * week of the repeat the start date falls in. When the repeat grows, the new week starts as a copy of the one before it.
 */
@Composable
private fun ScheduleDialog(
    initial: PatternPeriod?,
    today: LocalDate,
    onSave: (PatternPeriodEdit) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    var startText by rememberSaveable { mutableStateOf((initial?.startDate ?: today).toString()) }
    var repeat by rememberSaveable { mutableIntStateOf(initial?.repeatWeeks ?: 1) }
    var anchor by rememberSaveable { mutableIntStateOf(initial?.anchorWeek ?: 0) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // Each week is kept as its seven letters (see WeekLetters), so it survives a rotation of the phone.
    val defaultWeek = "oooooxx" // Monday to Friday at the office, the weekend off
    val weekTexts = (0 until PatternPeriod.MAX_WEEKS).map { i ->
        rememberSaveable("week$i") { mutableStateOf(initial?.weeks?.getOrNull(i)?.let(WeekLetters::encode) ?: defaultWeek) }
    }
    val start = LocalDate.parse(startText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.office_schedule_add else R.string.office_schedule_edit)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.office_schedule_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ClickableField(
                    label = stringResource(R.string.office_schedule_starts),
                    value = start.formatTripDate(),
                    onClick = { picking = true },
                )
                Text(stringResource(R.string.office_schedule_repeat_label), style = MaterialTheme.typography.labelLarge)
                val counts = (1..PatternPeriod.MAX_WEEKS).toList()
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    counts.forEachIndexed { index, count ->
                        SegmentedButton(
                            selected = repeat == count,
                            onClick = {
                                // A week that appears now starts as a copy of the last one, so only the differences need typing.
                                for (i in repeat until count) weekTexts[i].value = weekTexts[repeat - 1].value
                                repeat = count
                                anchor = anchor.coerceAtMost(count - 1)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, counts.size),
                            icon = {},
                        ) { Text(count.toString(), maxLines = 1) }
                    }
                }
                for (week in 0 until repeat) {
                    Text(
                        stringResource(R.string.office_schedule_week_heading, week + 1),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    val letters = weekTexts[week].value
                    val modes = WeekLetters.decode(letters) ?: WeekLetters.decode(defaultWeek)!!
                    DayOfWeek.entries.forEach { day ->
                        Text(day.getDisplayName(TextStyle.FULL, locale), style = MaterialTheme.typography.labelMedium)
                        val options = WorkMode.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            options.forEachIndexed { index, option ->
                                SegmentedButton(
                                    selected = modes[day] == option,
                                    onClick = { weekTexts[week].value = WeekLetters.encode(modes + (day to option)) },
                                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                                    icon = {},
                                    contentPadding = PaddingValues(horizontal = 2.dp),
                                ) { Text(stringResource(option.labelRes()), maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                            }
                        }
                    }
                }
                if (repeat > 1) {
                    Text(
                        stringResource(R.string.office_schedule_anchor),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    val anchors = (0 until repeat).toList()
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        anchors.forEachIndexed { index, option ->
                            SegmentedButton(
                                selected = anchor == option,
                                onClick = { anchor = option },
                                shape = SegmentedButtonDefaults.itemShape(index, anchors.size),
                                icon = {},
                            ) { Text(stringResource(R.string.office_schedule_week_heading, option + 1), maxLines = 1) }
                        }
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val weeks = (0 until repeat).map { WeekLetters.decode(weekTexts[it].value) ?: WeekLetters.decode(defaultWeek)!! }
                    onSave(PatternPeriodEdit(start, weeks, anchor))
                },
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )

    if (picking) {
        TripDatePickerDialog(
            initial = start,
            onPick = {
                startText = it.toString()
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/** A read-only summary of my partner's usual week and their quarter schedules. */
@Composable
private fun PartnerWeekCard(name: String?, pattern: WeeklyPattern?, periods: List<PatternPeriod>, locale: Locale) {
    val label = name ?: stringResource(R.string.budget_partner_fallback)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.office_partner_week_title, label), style = MaterialTheme.typography.titleSmall)
            if (pattern == null) {
                Text(
                    stringResource(R.string.office_partner_week_unset, label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val firstDay = WeekFields.of(locale).firstDayOfWeek
                for (i in 0 until 7) {
                    val day = DayOfWeek.of(((firstDay.value - 1 + i) % 7) + 1)
                    Text(
                        text = stringResource(
                            R.string.office_week_line,
                            day.getDisplayName(TextStyle.FULL, locale),
                            stringResource(pattern.modeOn(day).labelRes()),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (periods.isNotEmpty()) {
                Text(
                    stringResource(R.string.office_partner_schedules, label),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                periods.forEach { period ->
                    ScheduleCard(period = period, locale = locale, inUse = false, onClick = null, onDelete = null)
                }
            }
        }
    }
}
