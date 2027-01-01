package com.twofold.app.feature.places

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.ui.components.partnerOnlyNote
import com.twofold.app.domain.model.AddedByFilter
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceSort
import com.twofold.app.domain.model.PlaceStats
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.ScopeFilter
import com.twofold.app.feature.trips.formatTripDate
import kotlinx.coroutines.launch

private fun messageText(context: Context, @StringRes messageRes: Int): String = context.getString(messageRes)

/** Places, opened from the Explore hub: the couple's list of places to go to and places they have been. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacesScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: PlacesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    // After "mark as visited", confirm what happened and offer Undo.
    var event by remember { mutableStateOf<PlaceVisitedEvent?>(null) }
    LaunchedEffect(viewModel) { viewModel.events.collect { event = it } }
    event?.let { current ->
        val message = stringResource(R.string.place_snack_visited, current.name)
        val undoLabel = stringResource(R.string.common_undo)
        LaunchedEffect(current) {
            val result = snackbarHostState.showSnackbar(message, undoLabel, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoVisited(current)
            event = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.places_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.places_add))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // The slot always exists (see the Bucket screen): a card added later would push the list out of place.
            item(key = "stats") { if (state.stats.total > 0) StatsCard(state.stats) }
            item(key = "filters") { Filters(state, viewModel) }
            if (!state.isLoading && state.places.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(if (state.stats.total == 0) R.string.places_empty_none else R.string.places_empty_filtered),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.stats.total > 0 && state.filter.isActive) {
                            TextButton(onClick = viewModel::clearFilters) { Text(stringResource(R.string.places_clear_filters)) }
                        }
                    }
                }
            }
            items(state.places, key = { it.id }) { place ->
                PlaceCard(
                    place = place,
                    myUid = state.myUid,
                    names = state.names,
                    onClick = { onEdit(place.id) },
                    onFavourite = { viewModel.toggleFavourite(place) },
                    onVisited = { viewModel.markVisited(place) },
                    onDelete = { viewModel.delete(place) },
                    onMaps = {
                        // No maps app and no browser: say so rather than do nothing.
                        if (!openInMaps(context, place)) {
                            scope.launch { snackbarHostState.showSnackbar(messageText(context, R.string.place_maps_none)) }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun StatsCard(stats: PlaceStats) {
    val summary = stringResource(R.string.places_stats, stats.want, stats.visited, stats.favourites)
    Card(
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = summary },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(
            text = summary,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Filters(state: PlacesUiState, viewModel: PlacesViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.filter.query,
            onValueChange = viewModel::setQuery,
            placeholder = { Text(stringResource(R.string.places_search)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (state.filter.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.setQuery("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.places_search_clear))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val statuses = listOf<Pair<PlaceStatus?, Int>>(
            null to R.string.filter_all,
            PlaceStatus.WANT to R.string.places_status_want,
            PlaceStatus.VISITED to R.string.places_status_visited,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            statuses.forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = state.filter.status == value,
                    onClick = { viewModel.setStatus(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, statuses.size),
                ) { com.twofold.app.ui.components.SegmentLabel(label) }
            }
        }
        val scopes = listOf(
            ScopeFilter.ALL to R.string.filter_all,
            ScopeFilter.SHARED to R.string.filter_shared,
            ScopeFilter.MINE to R.string.filter_mine,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            scopes.forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = state.filter.scope == value,
                    onClick = { viewModel.setScope(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, scopes.size),
                ) { com.twofold.app.ui.components.SegmentLabel(label) }
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val any = stringResource(R.string.places_filter_any)
            // The chosen category stays selectable even if its last place was just deleted or moved elsewhere.
            val shownCategories = (state.categories + listOfNotNull(state.filter.category)).distinct().sortedBy { it.ordinal }
            val categoryOptions = listOf<Pair<PlaceCategory?, String>>(null to any) +
                shownCategories.map { it to stringResource(it.labelRes()) }
            MenuChip(
                title = stringResource(R.string.places_filter_category),
                active = state.filter.category != null,
                valueLabel = state.filter.category?.let { stringResource(it.labelRes()) } ?: any,
                options = categoryOptions,
                onSelect = viewModel::setCategory,
            )
            val addedByOptions = AddedByFilter.entries.map { it to stringResource(it.labelRes()) }
            MenuChip(
                title = stringResource(R.string.places_filter_added_by),
                active = state.filter.addedBy != AddedByFilter.ANYONE,
                valueLabel = addedByOptions.first { it.first == state.filter.addedBy }.second,
                options = addedByOptions,
                onSelect = viewModel::setAddedBy,
            )
            FilterChip(
                selected = state.filter.favouritesOnly,
                onClick = { viewModel.setFavouritesOnly(!state.filter.favouritesOnly) },
                label = { Text(stringResource(R.string.places_filter_favourites)) },
                leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
            FilterChip(
                selected = state.filter.plannedOnly,
                onClick = { viewModel.setPlannedOnly(!state.filter.plannedOnly) },
                label = { Text(stringResource(R.string.places_filter_planned)) },
                leadingIcon = { Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
            val sortOptions = PlaceSort.entries.map { it to stringResource(it.labelRes()) }
            MenuChip(
                title = stringResource(R.string.places_sort_label),
                active = state.filter.sort != PlaceSort.DEFAULT,
                valueLabel = sortOptions.first { it.first == state.filter.sort }.second,
                options = sortOptions,
                onSelect = viewModel::setSort,
            )
        }
    }
}

/** A filter chip that opens a menu of [options] (value to label); [active] shows it is narrowing the list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> MenuChip(
    title: String,
    active: Boolean,
    valueLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = active,
            onClick = { expanded = true },
            label = { Text("$title: $valueLabel") },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; onSelect(value) })
            }
        }
    }
}

@Composable
private fun PlaceCard(
    place: Place,
    myUid: String?,
    names: Map<String, String>,
    onClick: () -> Unit,
    onFavourite: () -> Unit,
    onVisited: () -> Unit,
    onMaps: () -> Unit,
    onDelete: () -> Unit,
) {
    val visited = place.status == PlaceStatus.VISITED
    // The partner's "Just me" place: visible, but only they can change it (opening it in Maps still works).
    val partnerOnly = partnerOnlyNote(place.scope == ItemScope.PERSONAL, place.ownerUid, myUid, names)
    Card(
        onClick = onClick,
        enabled = partnerOnly == null,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (visited) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = place.name, style = MaterialTheme.typography.titleMedium)
                    val categoryName = place.customCategory ?: stringResource(place.category.labelRes())
                    Text(
                        text = if (place.area.isBlank()) categoryName else stringResource(R.string.place_category_area, categoryName, place.area),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (visited) {
                            place.visitedOn?.let { stringResource(R.string.place_visited_on, it.formatTripDate()) }
                                ?: stringResource(R.string.place_visited_no_date)
                        } else {
                            place.plannedOn?.let { stringResource(R.string.place_planned_for, it.formatTripDate()) }
                                ?: stringResource(R.string.place_want_line)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (visited) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary,
                    )
                    if (visited && place.rating > 0) Stars(place.rating)
                    val addedBy = if (place.createdBy == myUid) {
                        stringResource(R.string.place_added_by_you)
                    } else {
                        names[place.createdBy]?.let { stringResource(R.string.place_added_by, it) }
                    }
                    val line = partnerOnly ?: addedBy
                    if (line != null) {
                        Text(text = line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(
                    imageVector = if (place.scope == ItemScope.SHARED) Icons.Rounded.Group else Icons.Rounded.Person,
                    contentDescription = stringResource(
                        if (place.scope == ItemScope.SHARED) R.string.place_scope_shared_label else R.string.place_scope_mine_label,
                    ),
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 4.dp, end = 8.dp).size(20.dp),
                )
                if (place.pendingSync) {
                    Icon(
                        Icons.Rounded.CloudUpload,
                        contentDescription = stringResource(R.string.reminders_waiting_to_sync),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, end = 8.dp).size(18.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (!visited && partnerOnly == null) {
                    IconButton(onClick = onVisited) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.place_action_visited, place.name),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                IconButton(onClick = onMaps) {
                    Icon(
                        Icons.Rounded.Map,
                        contentDescription = stringResource(R.string.place_action_maps, place.name),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (partnerOnly == null) {
                    com.twofold.app.ui.components.DeleteIconButton(
                        itemName = place.name,
                        needsPartner = place.scope == ItemScope.SHARED,
                        onConfirm = onDelete,
                    )
                }
                IconButton(onClick = onFavourite, enabled = partnerOnly == null) {
                    Icon(
                        if (place.favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(
                            if (place.favourite) R.string.place_action_unfavourite else R.string.place_action_favourite,
                            place.name,
                        ),
                        tint = if (place.favourite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Five stars, [rating] of them filled. Read as one phrase ("4 of 5 stars") by screen readers. */
@Composable
internal fun Stars(rating: Int) {
    val description = stringResource(R.string.place_rating_summary, rating)
    Row(modifier = Modifier.semantics { contentDescription = description }) {
        repeat(5) { index ->
            Icon(
                if (index < rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
