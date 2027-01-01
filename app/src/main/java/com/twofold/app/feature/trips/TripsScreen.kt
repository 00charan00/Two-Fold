package com.twofold.app.feature.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripLogic
import com.twofold.app.domain.model.TripStatus
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    viewModel: TripsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.trips_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.trips_add))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.isLoading && state.isEmpty) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.trips_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
            state.sections.forEach { section ->
                item(key = "header-${section.status}") {
                    Text(
                        text = stringResource(sectionTitle(section.status)),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                    )
                }
                items(section.trips, key = { it.id }) { trip ->
                    TripCard(
                        trip = trip,
                        today = state.today,
                        myUid = state.myUid,
                        names = state.names,
                        onClick = { onOpen(trip.id) },
                        onDelete = { viewModel.delete(trip) },
                    )
                }
            }
        }
    }
}

private fun sectionTitle(status: TripStatus): Int = when (status) {
    TripStatus.ONGOING -> R.string.trips_section_ongoing
    TripStatus.UPCOMING -> R.string.trips_section_upcoming
    TripStatus.PLANNING -> R.string.trips_section_planning
    TripStatus.COMPLETED -> R.string.trips_section_completed
    TripStatus.CANCELLED -> R.string.trips_section_cancelled
}

@Composable
private fun TripCard(
    trip: Trip,
    today: LocalDate,
    myUid: String?,
    names: Map<String, String>,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val status = TripLogic.status(trip, today)
    val isPast = status == TripStatus.COMPLETED || status == TripStatus.CANCELLED
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isPast) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = trip.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = trip.destination,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = tripDatesLabel(trip) + " · " + tripDurationLabel(trip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = tripStatusLabel(trip, today),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary,
                )
                val addedBy = if (trip.createdBy == myUid) {
                    stringResource(R.string.trip_added_by_you)
                } else {
                    names[trip.createdBy]?.let { stringResource(R.string.trip_added_by, it) }
                }
                if (addedBy != null) {
                    Text(
                        text = addedBy,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (trip.pendingSync) {
                Icon(
                    Icons.Rounded.CloudUpload,
                    contentDescription = stringResource(R.string.reminders_waiting_to_sync),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            // Trips are always shared, so deleting one asks the partner too.
            com.twofold.app.ui.components.DeleteIconButton(itemName = trip.name, needsPartner = true, onConfirm = onDelete)
        }
    }
}
