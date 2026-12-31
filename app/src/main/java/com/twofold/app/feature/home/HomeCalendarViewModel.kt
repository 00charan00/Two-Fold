package com.twofold.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.CalendarEvent
import com.twofold.app.domain.model.CalendarInputs
import com.twofold.app.domain.model.CalendarOwner
import com.twofold.app.domain.model.CalendarSource
import com.twofold.app.domain.model.HomeCalendarFilter
import com.twofold.app.domain.model.HomeCalendarLogic
import com.twofold.app.domain.model.ItineraryItem
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.repository.BucketRepository
import com.twofold.app.domain.repository.ItineraryRepository
import com.twofold.app.domain.repository.OfficeRepository
import com.twofold.app.domain.repository.PlaceRepository
import com.twofold.app.domain.repository.ReminderRepository
import com.twofold.app.domain.repository.SubscriptionRepository
import com.twofold.app.domain.repository.TripRepository
import com.twofold.app.domain.repository.WatchRepository
import com.twofold.app.feature.office.officeBoardFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class HomeCalendarUiState(
    val month: YearMonth = YearMonth.of(1970, 1),
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val selected: LocalDate = LocalDate.of(1970, 1, 1),
    val filter: HomeCalendarFilter = HomeCalendarFilter(),
    /** Entries per day that pass the filter; covers the shown month and a week either side of it. */
    val byDay: Map<LocalDate, List<CalendarEvent>> = emptyMap(),
    val partnerName: String? = null,
    /** Whether the person holding this phone is the Girl (pink) or the Boy (blue); null until they have chosen. */
    val meIsGirl: Boolean? = null,
    val isLoading: Boolean = true,
)

private data class CalendarPart1(
    val reminders: List<com.twofold.app.domain.model.Reminder>,
    val bucket: List<com.twofold.app.domain.model.BucketItem>,
    val trips: List<com.twofold.app.domain.model.Trip>,
    val plans: List<ItineraryItem>,
    val places: List<com.twofold.app.domain.model.Place>,
)

private data class CalendarPart2(
    val watch: List<com.twofold.app.domain.model.WatchItem>,
    val subs: List<com.twofold.app.domain.model.Subscription>,
    val board: OfficeBoard,
    val dates: List<com.twofold.app.domain.model.ImportantDate>,
)

private data class CalendarPart3(
    val periods: List<com.twofold.app.domain.model.PeriodRecord>,
    val settings: com.twofold.app.domain.model.CycleSettings?,
    val iAmGirl: Boolean?,
    val medications: List<com.twofold.app.domain.model.Owned<com.twofold.app.domain.model.Medication>> = emptyList(),
    val medicationLogs: List<com.twofold.app.domain.model.Owned<com.twofold.app.domain.model.MedicationLog>> = emptyList(),
)

/** The full-screen calendar behind the Home card: every module's dates on one month grid. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeCalendarViewModel @Inject constructor(
    reminderRepository: ReminderRepository,
    bucketRepository: BucketRepository,
    tripRepository: TripRepository,
    itineraryRepository: ItineraryRepository,
    placeRepository: PlaceRepository,
    watchRepository: WatchRepository,
    subscriptionRepository: SubscriptionRepository,
    importantDateRepository: com.twofold.app.domain.repository.ImportantDateRepository,
    officeRepository: OfficeRepository,
    periodRepository: com.twofold.app.domain.repository.PeriodRepository,
    healthRepository: com.twofold.app.domain.repository.HealthRepository,
    sessionRepository: com.twofold.app.domain.repository.SessionRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    private val startDay = LocalDate.now(clock)
    private val month = MutableStateFlow(YearMonth.from(startDay))
    private val selected = MutableStateFlow(startDay)
    private val filter = MutableStateFlow(HomeCalendarFilter())

    private val plans: Flow<List<ItineraryItem>> = tripRepository.observeAll().flatMapLatest { trips ->
        if (trips.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(trips.map { itineraryRepository.observeForTrip(it.id) }) { lists -> lists.toList().flatten() }
        }
    }

    private val part1 = combine(
        reminderRepository.observeAll(), bucketRepository.observeAll(), tripRepository.observeAll(), plans, placeRepository.observeAll(),
    ) { reminders, bucket, trips, plans, places -> CalendarPart1(reminders, bucket, trips, plans, places) }

    private val part2 = combine(
        watchRepository.observeAll(), subscriptionRepository.observeAll(), officeBoardFlow(officeRepository, directory, holder),
        importantDateRepository.observeAll(),
    ) { watch, subs, board, dates -> CalendarPart2(watch, subs, board, dates) }

    private val part3 = combine(
        periodRepository.observePeriods(), periodRepository.observeSettings(), sessionRepository.session,
        healthRepository.observeMedications(), healthRepository.observeMedicationLogs(),
    ) { periods, settings, session, meds, medLogs ->
        val gender = when (session) {
            is com.twofold.app.domain.model.SessionState.Paired -> session.me.gender
            is com.twofold.app.domain.model.SessionState.AwaitingPartner -> session.me.gender
            else -> null
        }
        // The Girl's own phone: the period days are mine. The Boy's phone: they are my partner's.
        CalendarPart3(periods, settings, gender?.let { it == com.twofold.app.domain.model.Gender.GIRL }, meds, medLogs)
    }

    /** Re-checked once a minute, so "today" (and the Home week strip that starts at it) moves on at midnight. */
    private val dayTicker = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(LocalDate.now(clock))
            kotlinx.coroutines.delay(60_000)
        }
    }.distinctUntilChanged()

    private val selection = combine(month, selected, filter, dayTicker) { m, s, f, _ -> Triple(m, s, f) }

    val state: StateFlow<HomeCalendarUiState> = combine(part1, part2, part3, holder.space, selection) { p1, p2, p3, space, sel ->
        val (shownMonth, day, activeFilter) = sel
        val from = shownMonth.atDay(1).minusDays(7)
        val to = shownMonth.atEndOfMonth().plusDays(7)
        val inputs = CalendarInputs(
            meUid = space?.uid,
            reminders = p1.reminders,
            bucket = p1.bucket,
            trips = p1.trips,
            plans = p1.plans,
            places = p1.places,
            watch = p2.watch,
            subscriptions = p2.subs,
            holidays = p2.board.holidays,
            leaves = p2.board.leaves,
            dates = p2.dates,
            periods = p3.periods,
            periodOwnerIsMe = p3.iAmGirl,
            usualPeriodDays = p3.settings?.avgPeriodLength ?: 5,
            today = LocalDate.now(clock),
            board = p2.board,
            medications = p3.medications,
            medicationLogs = p3.medicationLogs,
        )
        val events = HomeCalendarLogic.events(inputs, from, to, clock.zone)
        HomeCalendarUiState(
            month = shownMonth,
            today = LocalDate.now(clock),
            selected = day,
            filter = activeFilter,
            byDay = HomeCalendarLogic.byDay(events, activeFilter),
            partnerName = p2.board.partnerName,
            meIsGirl = p3.iAmGirl,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeCalendarUiState())

    fun previousMonth() = showMonth(month.value.minusMonths(1))

    fun nextMonth() = showMonth(month.value.plusMonths(1))

    fun goToToday() {
        val today = LocalDate.now(clock)
        month.value = YearMonth.from(today)
        selected.value = today
    }

    fun select(date: LocalDate) {
        selected.value = date
        month.value = YearMonth.from(date)
    }

    fun toggleSource(source: CalendarSource) = filter.update { it.toggle(source) }

    fun toggleOwner(owner: CalendarOwner) = filter.update { it.toggle(owner) }

    fun clearFilters() {
        filter.value = HomeCalendarFilter()
    }

    private fun showMonth(next: YearMonth) {
        month.value = next
        selected.value = next.atDay(1)
    }
}
