package com.twofold.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.ReminderQueries
import com.twofold.app.domain.model.BucketProgress
import com.twofold.app.domain.model.DeleteRequest
import com.twofold.app.domain.repository.DeleteRequestRepository
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.Greeting
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.ImportantDates
import com.twofold.app.domain.model.TogetherFor
import com.twofold.app.domain.model.UpcomingDate
import com.twofold.app.domain.repository.ImportantDateRepository
import com.twofold.app.domain.model.LoveNoteLogic
import com.twofold.app.domain.model.LoveNotes
import com.twofold.app.domain.repository.LoveNoteRepository
import com.twofold.app.domain.model.HomeLogic
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.RecentItem
import com.twofold.app.domain.model.RecentKind
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionLogic
import com.twofold.app.domain.model.SubscriptionOverview
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripLogic
import com.twofold.app.domain.model.TripStatus
import com.twofold.app.domain.model.WatchItem
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.repository.BucketRepository
import com.twofold.app.domain.repository.OfficeRepository
import com.twofold.app.domain.repository.PlaceRepository
import com.twofold.app.domain.repository.ReminderRepository
import com.twofold.app.domain.repository.SubscriptionRepository
import com.twofold.app.domain.repository.TripRepository
import com.twofold.app.domain.repository.WatchRepository
import com.twofold.app.feature.office.officeBoardFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject

/** What the "shared schedule" card shows. */
data class OfficeSummary(
    val me: DayStatus,
    val partner: DayStatus,
    val partnerName: String?,
    /** The next day (today included) when both are free, within [HomeViewModel.FREE_DAY_LOOKAHEAD_DAYS], or null. */
    val nextFreeDay: LocalDate?,
    /** The leave starting or running soonest, either partner's, or null. */
    val nextLeave: Leave?,
    val nextLeaveOwnerName: String?,
    val hasAnySchedule: Boolean,
)

data class TripPreview(val trip: Trip, val status: TripStatus)

/** Shown as a snackbar with Undo after ticking a reminder on the dashboard. */
data class ReminderDoneNotice(val reminderId: String, val title: String, val previousDue: Instant, val rolledTo: Instant?)

data class HomeUiState(
    val greeting: Greeting = Greeting.MORNING,
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val myName: String? = null,
    val partnerName: String? = null,
    /** The first few open reminders (overdue, then today, then later) and how many are open in total. */
    val reminders: List<Reminder> = emptyList(),
    val openReminderCount: Int = 0,
    val overdueIds: Set<String> = emptySet(),
    val trips: List<TripPreview> = emptyList(),
    val bucket: BucketProgress = BucketProgress(0, 0),
    val office: OfficeSummary? = null,
    val wantToWatch: Int = 0,
    val watching: List<WatchItem> = emptyList(),
    val subscriptionOverview: SubscriptionOverview = SubscriptionOverview(0, emptyList(), emptyList()),
    val renewals: List<Subscription> = emptyList(),
    val recent: List<RecentItem> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val notice: ReminderDoneNotice? = null,
    /** Requests to delete shared items, from either partner, waiting for an answer. */
    val deleteRequests: List<DeleteRequest> = emptyList(),
    /** The "Together since" day, how long that is, and the number of years when today is their anniversary. */
    val togetherSince: LocalDate? = null,
    val togetherFor: TogetherFor? = null,
    val togetherAnniversaryYears: Int? = null,
    /** Special days coming up soon (anniversaries, birthdays, custom), soonest first. */
    val upcomingDates: List<UpcomingDate> = emptyList(),
    val hasSpecialDays: Boolean = false,
    /** My note for my partner and theirs for me. */
    val loveNotes: LoveNotes = LoveNotes(null, null),
    val partnerUid: String? = null,
    /** The next two weeks from every module, merged and soonest first. */
    val comingUp: List<com.twofold.app.domain.model.ComingUpItem> = emptyList(),
    val isLoading: Boolean = true,
)

private data class Part1(
    val reminders: List<Reminder>,
    val trips: List<Trip>,
    val bucket: List<com.twofold.app.domain.model.BucketItem>,
    val places: List<com.twofold.app.domain.model.Place>,
    val dates: List<ImportantDate>,
)

private data class Part2(
    val board: OfficeBoard,
    val watch: List<WatchItem>,
    val subs: List<Subscription>,
    val names: Map<String, String>,
    val myUid: String?,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val reminderRepository: ReminderRepository,
    tripRepository: TripRepository,
    bucketRepository: BucketRepository,
    placeRepository: PlaceRepository,
    importantDateRepository: ImportantDateRepository,
    officeRepository: OfficeRepository,
    watchRepository: WatchRepository,
    subscriptionRepository: SubscriptionRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val deleteRequestRepository: DeleteRequestRepository,
    private val loveNoteRepository: LoveNoteRepository,
    private val clock: Clock,
) : ViewModel() {

    private val notice = MutableStateFlow<ReminderDoneNotice?>(null)

    /** Re-evaluates "today", "overdue" and the greeting once a minute without any data changing. */
    private val minuteTicker: Flow<Instant> = flow {
        while (true) {
            emit(clock.instant())
            delay(60_000)
        }
    }

    private val part1 = combine(
        reminderRepository.observeAll(), tripRepository.observeAll(), bucketRepository.observeAll(), placeRepository.observeAll(),
        importantDateRepository.observeAll(),
    ) { reminders, trips, bucket, places, dates -> Part1(reminders, trips, bucket, places, dates) }

    private val part2 = combine(
        officeBoardFlow(officeRepository, directory, holder),
        watchRepository.observeAll(),
        subscriptionRepository.observeAll(),
        directory.names,
        holder.space,
    ) { board, watch, subs, names, space -> Part2(board, watch, subs, names, space?.uid) }

    private val part3 = combine(deleteRequestRepository.observeAll(), loveNoteRepository.observeAll()) { requests, notes ->
        requests to notes
    }

    val state: StateFlow<HomeUiState> = combine(
        part1, part2, minuteTicker, notice, part3,
    ) { p1, p2, now, pendingNotice, (requests, notes) ->
        build(p1, p2, now, pendingNotice, requests).let { s ->
            val partnerUid = p2.names.keys.firstOrNull { it != p2.myUid }
            // A love note lasts one day: anything written on an earlier day is hidden here even if it has not been cleaned up yet.
            s.copy(
                loveNotes = LoveNoteLogic.split(LoveNoteLogic.current(notes, s.today, clock.zone), p2.myUid, partnerUid),
                partnerUid = partnerUid,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun build(
        p1: Part1,
        p2: Part2,
        now: Instant,
        pendingNotice: ReminderDoneNotice?,
        requests: List<DeleteRequest>,
    ): HomeUiState {
        val zone = clock.zone
        val today = now.atZone(zone).toLocalDate()
        val hour = ZonedDateTime.ofInstant(now, zone).hour

        val sections = ReminderQueries.sections(p1.reminders, now, zone)
        val open = sections.overdue + sections.today + sections.later

        val orderedTrips = TripLogic.ordered(p1.trips, today)
        val tripPreviews = orderedTrips
            .map { TripPreview(it, TripLogic.status(it, today)) }
            .filter { it.status == TripStatus.ONGOING || it.status == TripStatus.UPCOMING || it.status == TripStatus.PLANNING }
            .take(MAX_TRIPS)

        val board = p2.board
        val hasSchedule = board.hasPattern(board.meUid) || board.hasPattern(board.partnerUid)
        val nextLeave = board.leaves
            .filter { !it.endDate.isBefore(today) }
            .minWithOrNull(compareBy<Leave> { it.startDate }.thenBy { it.id })
        val office = OfficeSummary(
            me = board.mine(today),
            partner = board.partners(today),
            partnerName = board.partnerName,
            nextFreeDay = board.sharedFreeDays(today, today.plusDays(FREE_DAY_LOOKAHEAD_DAYS.toLong())).firstOrNull(),
            nextLeave = nextLeave,
            nextLeaveOwnerName = nextLeave?.let { if (it.uid == board.meUid) null else board.partnerName },
            hasAnySchedule = hasSchedule,
        )

        val recent = HomeLogic.recent(
            p1.reminders.map { RecentItem(RecentKind.REMINDER, it.title, it.createdBy, it.createdAt) } +
                p1.bucket.map { RecentItem(RecentKind.BUCKET, it.title, it.createdBy, it.createdAt) } +
                p1.trips.map { RecentItem(RecentKind.TRIP, it.name, it.createdBy, it.createdAt) } +
                p1.places.map { RecentItem(RecentKind.PLACE, it.name, it.createdBy, it.createdAt) } +
                p2.watch.map { RecentItem(RecentKind.WATCH, it.title, it.createdBy, it.createdAt) } +
                p2.subs.map { RecentItem(RecentKind.SUBSCRIPTION, it.name, it.createdBy, it.createdAt) },
            MAX_RECENT,
        )

        val together = p1.dates.firstOrNull { it.kind == ImportantDateKind.TOGETHER }

        return HomeUiState(
            togetherSince = together?.date,
            togetherFor = together?.let { ImportantDates.togetherFor(it.date, today) },
            togetherAnniversaryYears = together?.takeIf { ImportantDates.isTogetherAnniversary(it.date, today) }
                ?.let { today.year - it.date.year },
            upcomingDates = ImportantDates.upcoming(p1.dates, today, DATES_DAYS).take(MAX_DATES),
            hasSpecialDays = p1.dates.any { it.kind != ImportantDateKind.TOGETHER },
            greeting = HomeLogic.greetingFor(hour),
            today = today,
            myName = p2.myUid?.let { p2.names[it] },
            partnerName = p2.names.entries.firstOrNull { it.key != p2.myUid }?.value,
            reminders = open.take(MAX_REMINDERS),
            openReminderCount = open.size,
            overdueIds = sections.overdue.mapTo(HashSet()) { it.id },
            trips = tripPreviews,
            bucket = HomeLogic.bucketProgress(p1.bucket),
            office = office,
            wantToWatch = p2.watch.count { it.status == WatchStatus.WANT },
            watching = p2.watch.filter { it.status == WatchStatus.WATCHING }.sortedBy { it.title.lowercase() }.take(MAX_WATCHING),
            subscriptionOverview = SubscriptionLogic.overview(p2.subs),
            renewals = SubscriptionLogic.upcoming(p2.subs, today, RENEWAL_DAYS).take(MAX_RENEWALS),
            recent = recent,
            names = p2.names,
            myUid = p2.myUid,
            notice = pendingNotice,
            deleteRequests = requests,
            comingUp = com.twofold.app.domain.model.ComingUpLogic.build(
                p1.reminders, p1.dates, p1.trips, p2.subs, board.leaves, p2.myUid, today, zone,
            ),
            isLoading = false,
        )
    }

    /** Quick complete from the dashboard; a repeating reminder rolls forward exactly as in the Reminders list. */
    fun completeReminder(reminder: Reminder) {
        viewModelScope.launch {
            reminderRepository.setCompleted(reminder.id, true)
            val after = reminderRepository.get(reminder.id) ?: return@launch
            notice.update {
                ReminderDoneNotice(
                    reminderId = after.id,
                    title = after.title,
                    previousDue = reminder.dueAt,
                    rolledTo = if (after.completed) null else after.dueAt,
                )
            }
        }
    }

    fun undoReminder(done: ReminderDoneNotice) {
        notice.update { null }
        viewModelScope.launch {
            if (done.rolledTo == null) {
                reminderRepository.setCompleted(done.reminderId, false)
            } else {
                reminderRepository.restoreDueDate(done.reminderId, done.previousDue)
            }
        }
    }

    fun dismissNotice() = notice.update { null }

    /** Writes or rewrites my note for my partner. [onSaved] runs only when it was accepted. */
    fun saveLoveNote(text: String, onSaved: () -> Unit) {
        viewModelScope.launch { loveNoteRepository.saveMine(text).onSuccess { onSaved() } }
    }

    fun deleteLoveNote() {
        viewModelScope.launch { loveNoteRepository.deleteMine() }
    }

    /** Sends a heart back on my partner's note. */
    fun heartLoveNote(authorUid: String) {
        viewModelScope.launch { loveNoteRepository.heart(authorUid) }
    }

    /** The partner asked to delete something and this person agrees: the item (and, for a trip, all it owns) is deleted. */
    fun approveDelete(request: DeleteRequest) {
        viewModelScope.launch { deleteRequestRepository.approve(request) }
    }

    /** Decline the partner's request, or cancel your own: the item stays. */
    fun removeDeleteRequest(request: DeleteRequest) {
        viewModelScope.launch { deleteRequestRepository.remove(request) }
    }

    companion object {
        const val MAX_REMINDERS = 4
        const val MAX_TRIPS = 2
        const val MAX_WATCHING = 2
        const val MAX_RENEWALS = 3
        const val MAX_DATES = 3
        const val DATES_DAYS = 60
        const val MAX_RECENT = 6
        const val RENEWAL_DAYS = 30
        const val FREE_DAY_LOOKAHEAD_DAYS = 60
    }
}
