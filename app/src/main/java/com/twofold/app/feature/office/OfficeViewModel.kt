package com.twofold.app.feature.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.notifications.OfficeReminderStore
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.OfficeReminderSettings
import com.twofold.app.domain.model.AgendaDay
import com.twofold.app.domain.model.CalendarFilter
import com.twofold.app.domain.model.CalendarLogic
import com.twofold.app.domain.model.CalendarView
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.FreeStretch
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.PeopleFilter
import com.twofold.app.domain.model.WorkMode
import com.twofold.app.domain.repository.OfficeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject

data class OfficeUiState(
    val board: OfficeBoard = OfficeBoard.EMPTY,
    /** The month shown in the calendar. */
    val month: YearMonth,
    val today: LocalDate,
    /** The day whose sheet is open, if any. */
    val selected: LocalDate? = null,
    /** Runs of days in the next two months when both partners are free, soonest first. */
    val freeStretches: List<FreeStretch> = emptyList(),
    /** Month, week or agenda. */
    val view: CalendarView = CalendarView.MONTH,
    /** Whose schedule is shown, and which kinds of day stand out. */
    val filter: CalendarFilter = CalendarFilter(),
    /** The first day of the week shown in the week view. */
    val weekStart: LocalDate,
    /** The days listed in the agenda (those that pass the filter), starting today. */
    val agenda: List<AgendaDay> = emptyList(),
    /** How many days from today the agenda looks at, so it can be extended. */
    val agendaDays: Int = AGENDA_STEP,
    val isLoading: Boolean = true,
) {
    /** True when the agenda could look further ahead. */
    val canShowMoreAgenda: Boolean get() = agendaDays < AGENDA_MAX
}

const val AGENDA_STEP = 30
const val AGENDA_MAX = 365

/** The calendar settings the screen can change, bundled so the state can be combined from a few flows. */
private data class CalendarPrefs(
    val view: CalendarView,
    val filter: CalendarFilter,
    val weekStart: LocalDate,
    val agendaDays: Int,
)

@HiltViewModel
class OfficeViewModel @Inject constructor(
    private val repository: OfficeRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    clock: Clock,
    private val reminderStore: OfficeReminderStore,
) : ViewModel() {

    /** This phone's office notification switches (saved on the device, applied at once). */
    val reminderSettings: StateFlow<OfficeReminderSettings> = reminderStore.settings

    fun setLeaveReminders(on: Boolean) = reminderStore.updateSettings { it.copy(leaveReminders = on) }

    fun setHolidayReminders(on: Boolean) = reminderStore.updateSettings { it.copy(holidayReminders = on) }

    fun setScheduleChangeAlerts(on: Boolean) = reminderStore.updateSettings { it.copy(scheduleChangeAlerts = on) }

    fun setMorningReminder(on: Boolean) = reminderStore.updateSettings { it.copy(morningReminder = on) }

    fun setMorningTime(time: LocalTime) =
        reminderStore.updateSettings { it.copy(morningMinuteOfDay = time.hour * 60 + time.minute) }

    private val today: LocalDate = LocalDate.now(clock)
    private val month = MutableStateFlow(YearMonth.from(today))
    private val selected = MutableStateFlow<LocalDate?>(null)
    private val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    private val view = MutableStateFlow(CalendarView.MONTH)
    private val filter = MutableStateFlow(CalendarFilter())
    private val weekStart = MutableStateFlow(CalendarLogic.weekStart(today, firstDay))
    private val agendaDays = MutableStateFlow(AGENDA_STEP)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    private val prefs = combine(view, filter, weekStart, agendaDays) { v, f, w, d -> CalendarPrefs(v, f, w, d) }

    val state: StateFlow<OfficeUiState> = combine(
        officeBoardFlow(repository, directory, holder),
        month,
        selected,
        prefs,
    ) { board, shownMonth, selectedDay, p ->
        OfficeUiState(
            board = board,
            month = shownMonth,
            today = today,
            selected = selectedDay,
            freeStretches = OfficeLogic.stretches(board.sharedFreeDays(today, today.plusDays(FREE_LOOKAHEAD_DAYS))),
            view = p.view,
            filter = p.filter,
            weekStart = p.weekStart,
            // Only worked out while the agenda is showing, so the other views do not pay for it.
            agenda = if (p.view == CalendarView.AGENDA) CalendarLogic.agenda(board, today, p.agendaDays, p.filter) else emptyList(),
            agendaDays = p.agendaDays,
            isLoading = false,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        OfficeUiState(month = month.value, today = today, weekStart = weekStart.value),
    )

    fun setView(value: CalendarView) {
        view.value = value
    }

    fun setPeople(value: PeopleFilter) = filter.update { it.copy(people = value) }

    fun toggleKind(kind: DayKind) = filter.update { it.toggled(kind) }

    fun clearFilter() {
        filter.value = CalendarFilter()
    }

    fun previousWeek() = weekStart.update { it.minusWeeks(1) }

    fun nextWeek() = weekStart.update { it.plusWeeks(1) }

    fun thisWeek() {
        weekStart.value = CalendarLogic.weekStart(today, firstDay)
    }

    fun showMoreAgenda() = agendaDays.update { (it + AGENDA_STEP).coerceAtMost(AGENDA_MAX) }

    fun previousMonth() = month.update { it.minusMonths(1) }

    fun nextMonth() = month.update { it.plusMonths(1) }

    fun goToToday() {
        month.value = YearMonth.from(today)
    }

    fun selectDay(date: LocalDate) {
        selected.value = date
    }

    fun dismissDay() {
        selected.value = null
    }

    /** Sets the signed-in person's one-off change for [date]. */
    fun setMyDay(date: LocalDate, mode: WorkMode, note: String) {
        viewModelScope.launch {
            repository.setException(date, mode, note)
                .onSuccess { selected.value = null }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    /** Removes the signed-in person's one-off change, so the usual pattern applies again. */
    fun clearMyDay(date: LocalDate) {
        viewModelScope.launch {
            repository.clearException(date)
                .onSuccess { selected.value = null }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    private companion object {
        const val FREE_LOOKAHEAD_DAYS = 59L
    }
}
