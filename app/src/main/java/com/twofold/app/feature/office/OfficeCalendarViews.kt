package com.twofold.app.feature.office

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.model.AgendaDay
import com.twofold.app.domain.model.CalendarFilter
import com.twofold.app.domain.model.CalendarLogic
import com.twofold.app.domain.model.CalendarView
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.PeopleFilter
import com.twofold.app.feature.trips.formatDayLabel
import com.twofold.app.feature.trips.formatTripDate
import java.time.LocalDate

/** Days that do not match the chosen kinds are faded rather than hidden, so the calendar keeps its shape. */
private const val DIMMED_ALPHA = 0.35f

private val FilterableKinds = listOf(DayKind.OFFICE, DayKind.HOME, DayKind.OFF, DayKind.LEAVE, DayKind.HOLIDAY)

/** The view switch (month, week, agenda) and the filters: whose schedule, and which kinds of day to pick out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarControls(
    state: OfficeUiState,
    onView: (CalendarView) -> Unit,
    onPeople: (PeopleFilter) -> Unit,
    onKind: (DayKind) -> Unit,
    onClear: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val views = listOf(
                CalendarView.MONTH to R.string.office_view_month,
                CalendarView.WEEK to R.string.office_view_week,
                CalendarView.AGENDA to R.string.office_view_agenda,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                views.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = state.view == value,
                        onClick = { onView(value) },
                        shape = SegmentedButtonDefaults.itemShape(index, views.size),
                    ) { Text(stringResource(label), maxLines = 1) }
                }
            }
            Text(
                text = stringResource(R.string.office_filter_whose),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val partnerName = state.board.partnerLabel()
            val people = listOf(
                PeopleFilter.BOTH to stringResource(R.string.office_people_both),
                PeopleFilter.ME to stringResource(R.string.office_you),
                PeopleFilter.PARTNER to partnerName,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                people.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = state.filter.people == value,
                        onClick = { onPeople(value) },
                        shape = SegmentedButtonDefaults.itemShape(index, people.size),
                    ) { Text(label, maxLines = 1) }
                }
            }
            Text(
                text = stringResource(R.string.office_filter_kinds),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterableKinds.forEach { kind ->
                    FilterChip(
                        selected = kind in state.filter.kinds,
                        onClick = { onKind(kind) },
                        label = { Text(stringResource(kind.labelRes())) },
                    )
                }
            }
            if (state.filter.isActive) {
                TextButton(onClick = onClear) { Text(stringResource(R.string.office_filter_clear)) }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------- week view

/** One week as seven rows: the date, then what each shown person is doing. */
@Composable
internal fun WeekCard(
    state: OfficeUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onThisWeek: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val board = state.board
    val days = CalendarLogic.weekDays(state.weekStart)
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(R.string.office_prev_week))
                }
                Text(
                    text = stringResource(R.string.office_week_range, days.first().formatTripDate(), days.last().formatTripDate()),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onNext) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(R.string.office_next_week))
                }
            }
            if (state.weekStart != CalendarLogic.weekStart(state.today, state.weekStart.dayOfWeek)) {
                TextButton(onClick = onThisWeek, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.office_this_week))
                }
            }
            days.forEach { date ->
                val mine = board.mine(date)
                val partners = board.partners(date)
                DayRow(
                    date = date,
                    isToday = date == state.today,
                    mine = mine,
                    partners = partners,
                    filter = state.filter,
                    board = board,
                    dimmed = !CalendarLogic.matches(state.filter, mine, partners),
                    onClick = { onSelect(date) },
                )
            }
        }
    }
}

// ----------------------------------------------------------------------------------------------- agenda view

/** A list of days from today, each with what each shown person is doing; only days that pass the filter. */
@Composable
internal fun AgendaCard(state: OfficeUiState, onSelect: (LocalDate) -> Unit, onShowMore: () -> Unit) {
    val board = state.board
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.office_agenda_title, state.agendaDays),
                style = MaterialTheme.typography.titleSmall,
            )
            if (state.agenda.isEmpty()) {
                Text(
                    text = stringResource(if (state.filter.isActive) R.string.office_agenda_empty_filtered else R.string.office_agenda_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            state.agenda.forEach { day: AgendaDay ->
                DayRow(
                    date = day.date,
                    isToday = day.date == state.today,
                    mine = day.mine,
                    partners = day.partners,
                    filter = state.filter,
                    board = board,
                    dimmed = false,
                    onClick = { onSelect(day.date) },
                )
            }
            if (state.canShowMoreAgenda) {
                TextButton(onClick = onShowMore, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(pluralStringResource(R.plurals.office_agenda_more, AGENDA_STEP, AGENDA_STEP))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- shared row

/** One day on a line: its date, then a tag and a word for each shown person. Tapping opens the day. */
@Composable
private fun DayRow(
    date: LocalDate,
    isToday: Boolean,
    mine: DayStatus,
    partners: DayStatus,
    filter: CalendarFilter,
    board: OfficeBoard,
    dimmed: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.office_cell_description, date.formatDayLabel(), mine.describe(), partners.describe())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (dimmed) DIMMED_ALPHA else 1f)
            .background(
                if (isToday) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else androidx.compose.ui.graphics.Color.Transparent,
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = date.formatDayLabel(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.width(92.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (filter.showsMe) PersonStatus(stringResource(R.string.office_you), mine, isMe = true)
            if (filter.showsPartner) PersonStatus(board.partnerLabel(), partners, isMe = false)
        }
    }
}

@Composable
private fun PersonStatus(name: String, status: DayStatus, isMe: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Mark(status.kind, isMe, Modifier.width(24.dp))
        Text(
            text = stringResource(R.string.office_person_status, name, status.describe()),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
