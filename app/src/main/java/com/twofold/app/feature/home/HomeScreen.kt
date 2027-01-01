package com.twofold.app.feature.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.DeleteRequest
import com.twofold.app.domain.model.Greeting
import com.twofold.app.domain.model.RecentKind
import com.twofold.app.ui.components.CelebrationOverlay
import com.twofold.app.ui.components.Entrance
import com.twofold.app.ui.components.FloatingHearts
import com.twofold.app.ui.theme.timeOfDayBrush
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Where each dashboard element leads. */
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

/**
 * Home is kept short: Welcome, Today (office, cycle and what is waiting for me), the love note, a "waiting for a yes" card
 * and "finish your profile" only when needed, Coming up (with the week strip on top) and the quick actions. Everything
 * else lives on its own screen under Planner and Explore; Recent activity is in the More tab.
 */
@Composable
fun HomeScreen(
    navigation: HomeNavigation,
    /** Goes up by one each time the selected Home tab is tapped again: Home then scrolls back to the top. */
    scrollToTopSignal: Int = 0,
    viewModel: HomeViewModel = hiltViewModel(),
    todayViewModel: HomeTodayViewModel = hiltViewModel(),
    calendarViewModel: HomeCalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val todayState by todayViewModel.state.collectAsStateWithLifecycle()
    val calendarState by calendarViewModel.state.collectAsStateWithLifecycle()

    // Sending a heart back gets a little shower of hearts.
    var heartBurst by remember { mutableStateOf<Long?>(null) }

    val scrollState = rememberScrollState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) scrollState.animateScrollTo(0)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(scrollState)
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
                Entrance(3) { ComingUpCard(state, calendarState, navigation.onOpenCalendar) }
                Entrance(4) {
                    QuickActions(
                        showLogPeriod = todayState.iAmGirl,
                        onAddReminder = navigation.onAddReminder,
                        onAddPlace = navigation.onAddPlace,
                        onLogPeriod = navigation.onOpenHealth,
                    )
                }
            }
        }
        CelebrationOverlay(trigger = heartBurst)
    }
}

@Composable
private fun Welcome(state: HomeUiState, onOpenDates: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Box(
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

/** A titled card; tapping the card (when [onClick] is set) opens the screen it summarises. */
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

/** "Recent activity": what either of you added lately. Shown in the More tab (it used to be on Home). */
@Composable
fun RecentActivitySection(modifier: Modifier = Modifier, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RecentCard(state, modifier)
}

@Composable
private fun RecentCard(state: HomeUiState, modifier: Modifier = Modifier) {
    Box(modifier) {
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
}
