package com.twofold.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import com.twofold.app.ui.theme.timeOfDayBrush
import com.twofold.app.ui.components.Entrance
import com.twofold.app.ui.components.FloatingHearts
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.DeleteRequest
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.Greeting
import com.twofold.app.domain.model.RecentKind
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderScope
import com.twofold.app.domain.model.Subscription
import com.twofold.app.feature.office.describe
import com.twofold.app.feature.office.leaveTitle
import com.twofold.app.feature.subscriptions.formatSubscriptionDate
import com.twofold.app.feature.subscriptions.moneyText
import com.twofold.app.feature.subscriptions.renewalLabel
import com.twofold.app.feature.trips.formatTripDate
import com.twofold.app.feature.trips.tripStatusLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Where each dashboard card leads. */
data class HomeNavigation(
    val onOpenReminders: () -> Unit,
    val onOpenTrips: () -> Unit,
    val onOpenBucket: () -> Unit,
    val onOpenOffice: () -> Unit,
    val onOpenWatchlist: () -> Unit,
    val onOpenSubscriptions: () -> Unit,
    val onOpenCalendar: () -> Unit,
    val onOpenDates: () -> Unit,
    val onAddReminder: () -> Unit,
    val onAddPlace: () -> Unit,
    val onOpenHealth: () -> Unit,
)

@Composable
fun HomeScreen(
    navigation: HomeNavigation,
    viewModel: HomeViewModel = hiltViewModel(),
    todayViewModel: HomeTodayViewModel = hiltViewModel(),
    calendarViewModel: HomeCalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val todayState by todayViewModel.state.collectAsStateWithLifecycle()
    val calendarState by calendarViewModel.state.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }

    val notice = state.notice
    val locale = LocalConfiguration.current.locales[0]
    val noticeText = notice?.let {
        if (it.rolledTo == null) {
            stringResource(R.string.reminders_snack_done, it.title)
        } else {
            stringResource(R.string.home_reminder_done_rolled, it.title, it.rolledTo.formatDue(ZoneId.systemDefault(), locale))
        }
    }
    val undoLabel = stringResource(R.string.common_undo)
    LaunchedEffect(notice) {
        if (notice != null && noticeText != null) {
            val result = snackbarHost.showSnackbar(noticeText, actionLabel = undoLabel)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoReminder(notice) else viewModel.dismissNotice()
        }
    }

    // Sending a heart back gets a little shower of hearts.
    var heartBurst by remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }

    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHost) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Entrance(0) { Welcome(state, navigation.onOpenDates) }
            Entrance(1) { TodayStrip(state, todayState, navigation.onOpenOffice, navigation.onOpenHealth) }
            com.twofold.app.feature.profile.FinishProfileCard()
            Entrance(2) {
                LoveNotesCard(
                    state = state,
                    onSave = viewModel::saveLoveNote,
                    onDelete = viewModel::deleteLoveNote,
                    onHeart = { author ->
                        viewModel.heartLoveNote(author)
                        heartBurst = System.nanoTime()
                    },
                )
            }
            DeleteRequestsCard(state, viewModel::approveDelete, viewModel::removeDeleteRequest)
            Entrance(3) { ComingUpCard(state, navigation.onOpenCalendar) }
            Entrance(4) { WeekStrip(calendarState, navigation.onOpenCalendar) }
            Entrance(5) { ForYouCard(todayState, navigation.onOpenHealth) }
            Entrance(6) {
                QuickActions(
                    showLogPeriod = todayState.iAmGirl,
                    onAddReminder = navigation.onAddReminder,
                    onAddPlace = navigation.onAddPlace,
                    onLogPeriod = navigation.onOpenHealth,
                )
            }
            // Everything that used to be on Home is still here, one tap away.
            Entrance(7) {
                Collapsible(stringResource(R.string.home_glance_title)) {
                    CalendarCard(navigation.onOpenCalendar)
                    DatesCard(state, navigation.onOpenDates)
                    RemindersCard(state, navigation.onOpenReminders, viewModel::completeReminder)
                    TripsCard(state, navigation.onOpenTrips)
                    BucketCard(state, navigation.onOpenBucket)
                    OfficeCard(state, navigation.onOpenOffice)
                    WatchCard(state, navigation.onOpenWatchlist)
                    SubscriptionsCard(state, navigation.onOpenSubscriptions)
                }
            }
            Entrance(8) { Collapsible(stringResource(R.string.home_recent_title)) { RecentCard(state) } }
        }
    }
    com.twofold.app.ui.components.CelebrationOverlay(trigger = heartBurst)
    }
}

private fun Instant.formatDue(zone: ZoneId, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).format(atZone(zone))

@Composable
private fun Welcome(state: HomeUiState, onOpenDates: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(timeOfDayBrush(state.greeting)),
    ) {
    FloatingHearts(Modifier.matchParentSize())
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(
                when (state.greeting) {
                    Greeting.MORNING -> R.string.home_greeting_morning
                    Greeting.AFTERNOON -> R.string.home_greeting_afternoon
                    Greeting.EVENING -> R.string.home_greeting_evening
                },
            ),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        val me = state.myName
        val partner = state.partnerName
        if (me != null && partner != null) {
            Text(text = stringResource(R.string.home_names, me, partner), style = MaterialTheme.typography.titleMedium)
        }
        Text(
            text = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(state.today),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val years = state.togetherAnniversaryYears
        val together = state.togetherFor
        val line = when {
            years != null -> stringResource(R.string.home_together_anniversary, years)
            together != null -> stringResource(R.string.dates_kind_together) + ": " + com.twofold.app.feature.dates.togetherText(together)
            else -> null
        }
        if (line != null) {
            Text(
                text = line,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp).clickable(onClick = onOpenDates),
            )
        } else if (!state.isLoading && state.togetherSince == null) {
            TextButton(onClick = onOpenDates, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(R.string.home_together_set))
            }
        }
    }
    }
}

/** The next few special days with a countdown; tapping opens the full list. */
@Composable
private fun DatesCard(state: HomeUiState, onOpen: () -> Unit) {
    SectionCard(stringResource(R.string.home_dates_title), onOpen) {
        if (state.upcomingDates.isEmpty()) {
            Muted(stringResource(R.string.home_dates_empty).takeUnless { state.hasSpecialDays } ?: stringResource(R.string.dates_empty_soon))
        }
        state.upcomingDates.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = com.twofold.app.feature.dates.countdownText(entry.daysAway),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** A titled card; tapping the card (when [onClick] is set) opens the module it summarises. */
@Composable
internal fun SectionCard(title: String, onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    val body: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            content()
        }
    }
    if (onClick != null) {
        Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = colors) { body() }
    } else {
        Card(modifier = Modifier.fillMaxWidth(), colors = colors) { body() }
    }
}

@Composable
internal fun Muted(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

private fun DeletableKind.labelRes(): Int = when (this) {
    DeletableKind.REMINDER -> R.string.delete_kind_reminder
    DeletableKind.BUCKET -> R.string.delete_kind_bucket
    DeletableKind.PLACE -> R.string.delete_kind_place
    DeletableKind.WATCH -> R.string.delete_kind_watch
    DeletableKind.TRIP -> R.string.delete_kind_trip
    DeletableKind.SUBSCRIPTION -> R.string.delete_kind_subscription
    DeletableKind.ITINERARY -> R.string.delete_kind_itinerary
    DeletableKind.PACKING_ITEM -> R.string.delete_kind_packing_item
    DeletableKind.PACKING_TEMPLATE -> R.string.delete_kind_packing_template
    DeletableKind.EXPENSE -> R.string.delete_kind_expense
    DeletableKind.HOLIDAY -> R.string.delete_kind_holiday
    DeletableKind.IMPORTANT_DATE -> R.string.delete_kind_important_date
    DeletableKind.VAULT_ENTRY -> R.string.delete_kind_vault_entry
}

/** Requests to delete shared items: the partner's ask for a yes or no, and your own that are still waiting. */
@Composable
private fun DeleteRequestsCard(
    state: HomeUiState,
    onApprove: (DeleteRequest) -> Unit,
    onRemove: (DeleteRequest) -> Unit,
) {
    if (state.deleteRequests.isEmpty()) return
    val partner = state.partnerName ?: stringResource(R.string.delete_pending_partner_fallback)
    SectionCard(stringResource(R.string.delete_pending_title), null) {
        state.deleteRequests.forEach { request ->
            val kind = stringResource(request.kind.labelRes())
            if (request.requestedBy == state.myUid) {
                Text(
                    text = stringResource(R.string.delete_pending_mine, kind, request.title, partner),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = { onRemove(request) }) { Text(stringResource(R.string.delete_cancel)) }
            } else {
                Text(
                    text = stringResource(R.string.delete_pending_partner, partner, kind, request.title),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onApprove(request) }) { Text(stringResource(R.string.delete_approve)) }
                    OutlinedButton(onClick = { onRemove(request) }) { Text(stringResource(R.string.delete_decline)) }
                }
            }
        }
    }
}

@Composable
private fun RemindersCard(state: HomeUiState, onOpen: () -> Unit, onComplete: (Reminder) -> Unit) {
    val zone = ZoneId.systemDefault()
    val locale = LocalConfiguration.current.locales[0]
    SectionCard(stringResource(R.string.home_reminders_title), onOpen) {
        if (state.reminders.isEmpty()) Muted(stringResource(R.string.home_reminders_empty))
        state.reminders.forEach { reminder ->
            val overdue = reminder.id in state.overdueIds
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = false,
                    onCheckedChange = { onComplete(reminder) },
                    // The partner's "Just me" reminder is shown here but only they can tick it.
                    enabled = reminder.scope == ReminderScope.SHARED || reminder.ownerUid == state.myUid,
                    modifier = Modifier.semantics { contentDescription = reminder.title },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = reminder.title, style = MaterialTheme.typography.bodyLarge)
                    val due = reminder.dueAt.formatDue(zone, locale)
                    Text(
                        text = if (overdue) stringResource(R.string.home_reminder_overdue, due) else stringResource(R.string.home_reminder_due, due),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val more = state.openReminderCount - state.reminders.size
        if (more > 0) Muted(pluralStringResource(R.plurals.home_reminders_more, more, more))
    }
}

@Composable
private fun TripsCard(state: HomeUiState, onOpen: () -> Unit) {
    SectionCard(stringResource(R.string.home_trips_title), onOpen) {
        if (state.trips.isEmpty()) Muted(stringResource(R.string.home_trips_empty))
        state.trips.forEach { preview ->
            Column {
                Text(text = preview.trip.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = preview.trip.destination + " · " + preview.trip.startDate.formatTripDate(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = tripStatusLabel(preview.trip, state.today),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun BucketCard(state: HomeUiState, onOpen: () -> Unit) {
    SectionCard(stringResource(R.string.home_bucket_title), onOpen) {
        val progress = state.bucket
        if (progress.total == 0) {
            Muted(stringResource(R.string.home_bucket_empty))
        } else {
            Text(
                text = stringResource(R.string.home_bucket_progress, progress.done, progress.total, progress.percent),
                style = MaterialTheme.typography.bodyLarge,
            )
            LinearProgressIndicator(progress = { progress.percent / 100f }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun OfficeCard(state: HomeUiState, onOpen: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    SectionCard(stringResource(R.string.home_office_title), onOpen) {
        val office = state.office
        if (office == null || !office.hasAnySchedule) {
            Muted(stringResource(R.string.home_office_not_set))
            return@SectionCard
        }
        Text(stringResource(R.string.home_office_you_today, office.me.describe()), style = MaterialTheme.typography.bodyLarge)
        office.partnerName?.let {
            Text(stringResource(R.string.home_office_partner_today, it, office.partner.describe()), style = MaterialTheme.typography.bodyLarge)
        }
        val free = office.nextFreeDay
        Text(
            text = if (free != null) {
                stringResource(R.string.home_office_free_day, DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(free))
            } else {
                stringResource(R.string.home_office_no_free)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        office.nextLeave?.let { leave ->
            val kind = leaveTitle(leave.kind, leave.typeName)
            val owner = office.nextLeaveOwnerName
            Text(
                text = if (owner == null) {
                    stringResource(R.string.home_office_next_leave, kind, leave.startDate.formatTripDate(), leave.endDate.formatTripDate())
                } else {
                    stringResource(R.string.home_office_next_leave_partner, owner, kind, leave.startDate.formatTripDate(), leave.endDate.formatTripDate())
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WatchCard(state: HomeUiState, onOpen: () -> Unit) {
    SectionCard(stringResource(R.string.home_watch_title), onOpen) {
        if (state.wantToWatch == 0) {
            Muted(stringResource(R.string.home_watch_none))
        } else {
            Text(
                text = pluralStringResource(R.plurals.home_watch_waiting, state.wantToWatch, state.wantToWatch),
                style = MaterialTheme.typography.bodyLarge,
            )
            Muted(stringResource(R.string.home_watch_picker))
        }
        state.watching.forEach { Text(stringResource(R.string.home_watch_watching, it.title), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun SubscriptionsCard(state: HomeUiState, onOpen: () -> Unit) {
    SectionCard(stringResource(R.string.home_subs_title), onOpen) {
        val overview = state.subscriptionOverview
        if (overview.activeCount == 0) {
            Muted(stringResource(R.string.home_subs_none))
            return@SectionCard
        }
        overview.totals.forEach { total ->
            Text(
                text = stringResource(
                    R.string.subs_overview_line,
                    total.currency,
                    moneyText(total.monthlyMinor, total.currency),
                    moneyText(total.yearlyMinor, total.currency),
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (state.renewals.isEmpty()) Muted(stringResource(R.string.home_subs_no_renewals))
        state.renewals.forEach { sub -> RenewalLine(sub, state) }
    }
}

@Composable
private fun RenewalLine(sub: Subscription, state: HomeUiState) {
    Text(
        text = stringResource(
            R.string.subs_upcoming_line,
            sub.name,
            stringResource(R.string.subs_amount_frequency, moneyText(sub.amountMinor, sub.currency), renewalLabel(sub, state.today)) +
                " (" + sub.nextBilling.formatSubscriptionDate() + ")",
        ),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun RecentCard(state: HomeUiState) {
    SectionCard(stringResource(R.string.home_recent_title), null) {
        if (state.recent.isEmpty()) Muted(stringResource(R.string.home_recent_none))
        state.recent.forEach { item ->
            val who = if (item.byUid == state.myUid) {
                stringResource(R.string.home_recent_you)
            } else {
                state.names[item.byUid] ?: stringResource(R.string.budget_partner_fallback)
            }
            val what = stringResource(
                when (item.kind) {
                    RecentKind.REMINDER -> R.string.home_kind_reminder
                    RecentKind.BUCKET -> R.string.home_kind_bucket
                    RecentKind.TRIP -> R.string.home_kind_trip
                    RecentKind.PLACE -> R.string.home_kind_place
                    RecentKind.WATCH -> R.string.home_kind_watch
                    RecentKind.SUBSCRIPTION -> R.string.home_kind_subscription
                },
            )
            Text(text = stringResource(R.string.home_recent_line, who, what, item.title), style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = stringResource(R.string.home_recent_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
