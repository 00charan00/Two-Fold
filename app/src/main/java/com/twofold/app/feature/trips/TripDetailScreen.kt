package com.twofold.app.feature.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.DayPlan
import com.twofold.app.domain.model.ItineraryItem
import com.twofold.app.domain.model.ItineraryLogic
import com.twofold.app.domain.model.PackingProgress
import com.twofold.app.domain.model.Trip
import java.time.LocalDate

/**
 * One trip: its summary, then a section for each day of the trip with the things planned for that day.
 * [onAddItem] receives the day to add to; [onOpenItem] the item to edit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    onBack: () -> Unit,
    onEditTrip: (String) -> Unit,
    onAddItem: (tripId: String, date: LocalDate) -> Unit,
    onOpenItem: (tripId: String, itemId: String) -> Unit,
    onOpenPacking: (tripId: String) -> Unit,
    onOpenBudget: (tripId: String) -> Unit,
    viewModel: TripDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // The trip was deleted (by you from the edit screen, or by your partner): there is nothing left to show.
    LaunchedEffect(state.missing) { if (state.missing) onBack() }

    val trip = state.trip
    val schedule = state.schedule

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Text(
                        text = trip?.name.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    if (trip != null) {
                        IconButton(onClick = { onEditTrip(trip.id) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.trip_detail_edit))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (trip == null || schedule == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.isLoading) CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "summary") { TripSummary(trip, state.today) }
            item(key = "packing") { PackingEntry(state.packing, onClick = { onOpenPacking(trip.id) }) }
            item(key = "budget") { BudgetEntry(state.money, onClick = { onOpenBudget(trip.id) }) }
            items(schedule.days, key = { "day-${it.date}" }) { day ->
                DaySection(
                    day = day,
                    isToday = day.date == state.today,
                    onAdd = { onAddItem(trip.id, day.date) },
                    onOpen = { item -> onOpenItem(trip.id, item.id) },
                    onMove = viewModel::move,
                    onDelete = viewModel::deleteItem,
                )
            }
            if (schedule.outsideTrip.isNotEmpty()) {
                item(key = "outside-header") {
                    Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.itinerary_outside_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = stringResource(R.string.itinerary_outside_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(schedule.outsideTrip, key = { "outside-${it.id}" }) { item ->
                    ItemRow(
                        item = item,
                        showDate = true,
                        onClick = { onOpenItem(trip.id, item.id) },
                        onDelete = { viewModel.deleteItem(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TripSummary(trip: Trip, today: LocalDate) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = trip.destination,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = tripDatesLabel(trip) + " · " + tripDurationLabel(trip),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = tripStatusLabel(trip, today),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (trip.notes.isNotBlank()) {
                Text(
                    text = trip.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** The way into the trip's packing list, with a live count of what is packed. */
@Composable
private fun PackingEntry(progress: PackingProgress, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Rounded.Checklist, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(text = stringResource(R.string.packing_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (progress.total == 0) {
                        stringResource(R.string.packing_entry_empty)
                    } else {
                        stringResource(R.string.packing_entry_progress, progress.packed, progress.total)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The way into the trip's budget and expenses, with what has been spent so far. */
@Composable
private fun BudgetEntry(money: MoneySummary, onClick: () -> Unit) {
    val spent = moneyText(money.status.spentMinor, money.currency)
    val budget = money.status.budgetMinor
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Rounded.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(text = stringResource(R.string.budget_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = when {
                        money.expenseCount == 0 && budget == null -> stringResource(R.string.budget_entry_none)
                        budget == null -> stringResource(R.string.budget_entry_spent, spent)
                        else -> stringResource(R.string.budget_entry_spent_of, spent, moneyText(budget, money.currency))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (money.status.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DaySection(
    day: DayPlan,
    isToday: Boolean,
    onAdd: () -> Unit,
    onOpen: (ItineraryItem) -> Unit,
    onMove: (ItineraryItem, up: Boolean) -> Unit,
    onDelete: (ItineraryItem) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.itinerary_day_heading, day.dayNumber, day.date.formatDayLabel()),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                if (isToday) {
                    Text(
                        text = stringResource(R.string.itinerary_today),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            TextButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.itinerary_add), modifier = Modifier.padding(start = 4.dp))
            }
        }
        if (day.items.isEmpty()) {
            Text(
                text = stringResource(R.string.itinerary_day_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            )
        } else {
            day.items.forEach { item ->
                ItemRow(
                    item = item,
                    showDate = false,
                    onClick = { onOpen(item) },
                    onDelete = { onDelete(item) },
                    onMoveUp = if (ItineraryLogic.canMove(day.items, item.id, up = true)) ({ onMove(item, true) }) else null,
                    onMoveDown = if (ItineraryLogic.canMove(day.items, item.id, up = false)) ({ onMove(item, false) }) else null,
                )
            }
        }
    }
}

@Composable
private fun ItemRow(
    item: ItineraryItem,
    showDate: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val start = item.time
            Text(
                text = when {
                    start == null -> stringResource(R.string.itinerary_all_day)
                    item.endTime != null -> stringResource(R.string.itinerary_time_range, start.formatClock(), item.endTime.formatClock())
                    else -> start.formatClock()
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.width(88.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = item.title, style = MaterialTheme.typography.bodyLarge)
                if (showDate) {
                    Text(
                        text = item.date.formatDayLabel(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (item.place.isNotBlank()) {
                    Text(
                        text = item.place,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (item.notes.isNotBlank()) {
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (item.pendingSync) {
                Icon(
                    Icons.Rounded.CloudUpload,
                    contentDescription = stringResource(R.string.reminders_waiting_to_sync),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (onMoveUp != null || onMoveDown != null) {
                Column {
                    IconButton(onClick = { onMoveUp?.invoke() }, enabled = onMoveUp != null, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ExpandLess, contentDescription = stringResource(R.string.itinerary_move_up, item.title))
                    }
                    IconButton(onClick = { onMoveDown?.invoke() }, enabled = onMoveDown != null, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ExpandMore, contentDescription = stringResource(R.string.itinerary_move_down, item.title))
                    }
                }
            }
            // Itinerary items belong to the shared trip, so deleting one asks the partner too.
            com.twofold.app.ui.components.DeleteIconButton(itemName = item.title, needsPartner = true, onConfirm = onDelete)
        }
    }
}
