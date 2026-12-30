package com.twofold.app.feature.office

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle as ComposeTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.CalendarFilter
import com.twofold.app.domain.model.CalendarLogic
import com.twofold.app.domain.model.CalendarView
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.DaySource
import com.twofold.app.domain.model.FreeStretch
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeValidation
import com.twofold.app.domain.model.WorkMode
import com.twofold.app.feature.trips.formatDayLabel
import com.twofold.app.feature.trips.formatTripDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private fun messageText(context: Context, messageRes: Int): String = context.getString(messageRes)

/**
 * The combined office calendar: a month grid where each day shows my status (top) and my partner's (bottom), a card
 * with the days we are both free, and links to the usual week, holidays and leave.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficeScreen(
    onBack: () -> Unit,
    onOpenPattern: () -> Unit,
    onOpenHolidays: () -> Unit,
    onOpenLeave: () -> Unit,
    viewModel: OfficeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reminderSettings by viewModel.reminderSettings.collectAsStateWithLifecycle()
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.office_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val board = state.board
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!board.hasPattern(board.meUid)) {
                item(key = "setup") { SetupCard(onOpenPattern) }
            }
            item(key = "controls") {
                CalendarControls(
                    state = state,
                    onView = viewModel::setView,
                    onPeople = viewModel::setPeople,
                    onKind = viewModel::toggleKind,
                    onClear = viewModel::clearFilter,
                )
            }
            item(key = "calendar") {
                when (state.view) {
                    CalendarView.MONTH -> MonthCard(
                        state = state,
                        onPrevious = viewModel::previousMonth,
                        onNext = viewModel::nextMonth,
                        onToday = viewModel::goToToday,
                        onSelect = viewModel::selectDay,
                    )
                    CalendarView.WEEK -> WeekCard(
                        state = state,
                        onPrevious = viewModel::previousWeek,
                        onNext = viewModel::nextWeek,
                        onThisWeek = viewModel::thisWeek,
                        onSelect = viewModel::selectDay,
                    )
                    CalendarView.AGENDA -> AgendaCard(
                        state = state,
                        onSelect = viewModel::selectDay,
                        onShowMore = viewModel::showMoreAgenda,
                    )
                }
            }
            item(key = "free") { FreeTogetherCard(board, state.freeStretches) }
            item(key = "links") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenPattern, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.office_my_week))
                    }
                    OutlinedButton(onClick = onOpenHolidays, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.office_holidays))
                    }
                    OutlinedButton(onClick = onOpenLeave, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.office_leave))
                    }
                    OutlinedButton(onClick = { showNotifications = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.office_notifications))
                    }
                }
            }
        }
    }

    if (showNotifications) {
        OfficeNotificationsDialog(
            settings = reminderSettings,
            onLeaveReminders = viewModel::setLeaveReminders,
            onMorningReminder = viewModel::setMorningReminder,
            onMorningTime = viewModel::setMorningTime,
            onHolidayReminders = viewModel::setHolidayReminders,
            onScheduleChangeAlerts = viewModel::setScheduleChangeAlerts,
            onDismiss = { showNotifications = false },
        )
    }

    state.selected?.let { date ->
        DaySheet(
            date = date,
            board = state.board,
            onSave = { mode, note -> viewModel.setMyDay(date, mode, note) },
            onClear = { viewModel.clearMyDay(date) },
            onDismiss = viewModel::dismissDay,
        )
    }
}

@Composable
private fun SetupCard(onOpenPattern: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.office_setup_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                stringResource(R.string.office_setup_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            TextButton(onClick = onOpenPattern) { Text(stringResource(R.string.office_setup_action)) }
        }
    }
}

// ---------------------------------------------------------------------------------------------- month grid

@Composable
private fun MonthCard(
    state: OfficeUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val board = state.board
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(R.string.office_prev_month))
                }
                Text(
                    text = "${state.month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)} ${state.month.year}",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onNext) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(R.string.office_next_month))
                }
            }
            if (state.month != YearMonth.from(state.today)) {
                TextButton(onClick = onToday, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.office_today))
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val day = DayOfWeek.of(((firstDay.value - 1 + i) % 7) + 1)
                    Text(
                        text = day.getDisplayName(TextStyle.SHORT, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val leading = (state.month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
            val total = leading + state.month.lengthOfMonth()
            val weeks = (total + 6) / 7
            for (week in 0 until weeks) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (col in 0 until 7) {
                        val dayNumber = week * 7 + col - leading + 1
                        if (dayNumber < 1 || dayNumber > state.month.lengthOfMonth()) {
                            Box(Modifier.weight(1f))
                        } else {
                            val date = state.month.atDay(dayNumber)
                            val mine = board.mine(date)
                            val partners = board.partners(date)
                            DayCell(
                                date = date,
                                isToday = date == state.today,
                                mine = mine,
                                partners = partners,
                                filter = state.filter,
                                dimmed = !CalendarLogic.matches(state.filter, mine, partners),
                                onClick = { onSelect(date) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            Legend(board)
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    isToday: Boolean,
    mine: DayStatus,
    partners: DayStatus,
    filter: CalendarFilter,
    dimmed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(
        R.string.office_cell_description,
        date.formatDayLabel(),
        mine.describe(),
        partners.describe(),
    )
    Column(
        modifier = modifier
            .alpha(if (dimmed) 0.35f else 1f)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = if (isToday) {
                Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(50)).padding(horizontal = 6.dp)
            } else {
                Modifier
            },
        )
        if (filter.showsMe) Mark(mine.kind)
        if (filter.showsPartner) Mark(partners.kind)
    }
}

/** Tiny letters in calendar tags: a fixed line height with no extra font padding, so they sit centred in the tag. */
private val MarkTextStyle = ComposeTextStyle(
    fontSize = 10.sp,
    lineHeight = 10.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/** A small coloured tag with a letter, one per person per day. */
@Composable
internal fun Mark(kind: DayKind, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(16.dp)
            .background(kind.container(), RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = kind.mark(), style = MarkTextStyle, color = kind.onContainer(), maxLines = 1)
    }
}

@Composable
private fun Legend(board: OfficeBoard) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.office_legend_rows, board.partnerLabel()),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val kinds = listOf(DayKind.OFFICE, DayKind.HOME, DayKind.OFF, DayKind.LEAVE, DayKind.HOLIDAY)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            kinds.forEach { kind ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(kind.container(), RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(kind.mark(), style = MarkTextStyle, color = kind.onContainer())
                    }
                    Text(stringResource(kind.labelRes()), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------------------- free together

@Composable
private fun FreeTogetherCard(board: OfficeBoard, stretches: List<FreeStretch>) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.office_free_title), style = MaterialTheme.typography.titleMedium)
            when {
                !board.hasPattern(board.meUid) ->
                    FreeNote(stringResource(R.string.office_free_need_mine))
                !board.hasPattern(board.partnerUid) ->
                    FreeNote(stringResource(R.string.office_free_need_partner, board.partnerLabel()))
                stretches.isEmpty() -> FreeNote(stringResource(R.string.office_free_none))
                else -> {
                    stretches.take(MAX_STRETCHES).forEach { stretch ->
                        val range = if (stretch.start == stretch.end) {
                            stretch.start.formatDayLabel()
                        } else {
                            stringResource(R.string.office_free_range, stretch.start.formatDayLabel(), stretch.end.formatDayLabel())
                        }
                        Text(range, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            pluralStringResource(R.plurals.office_free_days, stretch.days, stretch.days),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FreeNote(stringResource(R.string.office_free_footer))
                }
            }
        }
    }
}

@Composable
private fun FreeNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val MAX_STRETCHES = 5

// ------------------------------------------------------------------------------------------------ day dialog

/** One day, both people: what each is doing and, for me, a way to change just this day. */
@Composable
private fun DaySheet(
    date: LocalDate,
    board: OfficeBoard,
    onSave: (WorkMode, String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val mine = board.mine(date)
    val partners = board.partners(date)
    val existing = board.exceptionOf(board.meUid, date)
    var mode by rememberSaveable(date) { mutableStateOf(existing?.mode) }
    var note by rememberSaveable(date) { mutableStateOf(existing?.note.orEmpty()) }
    val noteTooLong = note.trim().length > OfficeValidation.MAX_NOTE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(date.formatTripDate()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PersonLine(stringResource(R.string.office_you), mine)
                PersonLine(board.partnerLabel(), partners)
                Text(stringResource(R.string.office_change_my_day), style = MaterialTheme.typography.labelLarge)
                val modes = WorkMode.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = mode == option,
                            onClick = { mode = option },
                            shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                        ) { Text(stringResource(option.labelRes()), maxLines = 1) }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.office_note_optional)) },
                    isError = noteTooLong,
                    supportingText = if (noteTooLong) {
                        { Text(stringResource(R.string.office_err_note_long)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existing != null || mine.source == DaySource.EXCEPTION) {
                    TextButton(onClick = onClear) { Text(stringResource(R.string.office_back_to_usual)) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = mode != null && !noteTooLong, onClick = { mode?.let { onSave(it, note) } }) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun PersonLine(name: String, status: DayStatus) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(status.kind, Modifier.width(28.dp))
        Column {
            Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(status.describe(), style = MaterialTheme.typography.bodyLarge)
            if (status.source == DaySource.EXCEPTION && status.label.isNotBlank()) {
                Text(status.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
