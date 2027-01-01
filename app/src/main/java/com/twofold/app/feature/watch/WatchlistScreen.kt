package com.twofold.app.feature.watch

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.ScopeFilter
import com.twofold.app.domain.model.WatchAddedBy
import com.twofold.app.domain.model.WatchItem
import com.twofold.app.domain.model.WatchSort
import com.twofold.app.domain.model.WatchStats
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.model.WatchType
import com.twofold.app.feature.places.MenuChip
import com.twofold.app.feature.places.Stars
import com.twofold.app.feature.trips.formatTripDate

private fun messageText(context: Context, @StringRes messageRes: Int): String = context.getString(messageRes)

/** The Watchlist, opened from the Explore hub: the couple's movies, series and other titles, with a random "what shall we watch" picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: WatchlistViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    // After a status change, confirm what happened and offer Undo.
    var event by remember { mutableStateOf<WatchStatusEvent?>(null) }
    LaunchedEffect(viewModel) { viewModel.events.collect { event = it } }
    event?.let { current ->
        val message = stringResource(R.string.watch_snack_status, current.title, stringResource(current.newStatus.labelRes()))
        val undoLabel = stringResource(R.string.common_undo)
        LaunchedEffect(current) {
            val result = snackbarHostState.showSnackbar(message, undoLabel, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(current)
            event = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.watch_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::openPicker) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.watch_picker_open))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.watch_add))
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
            if (!state.isLoading && state.items.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(if (state.stats.total == 0) R.string.watch_empty_none else R.string.watch_empty_filtered),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.stats.total > 0 && state.filter.isActive) {
                            TextButton(onClick = viewModel::clearFilters) { Text(stringResource(R.string.watch_clear_filters)) }
                        }
                    }
                }
            }
            items(state.items, key = { it.id }) { item ->
                WatchCard(
                    item = item,
                    myUid = state.myUid,
                    names = state.names,
                    onClick = { onEdit(item.id) },
                    onChangeStatus = { viewModel.changeStatus(item, it) },
                    onDelete = { viewModel.delete(item) },
                )
            }
        }
    }

    if (state.picker.open) PickerDialog(state.picker, viewModel)
}

@Composable
private fun StatsCard(stats: WatchStats) {
    val summary = stringResource(R.string.watch_stats, stats.want, stats.watching, stats.watched)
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

/** A "value or any" option list for a free-text filter, keeping the chosen value selectable even if no title uses it now. */
@Composable
private fun textOptions(values: List<String>, chosen: String?, any: String): List<Pair<String?, String>> {
    val shown = (values + listOfNotNull(chosen)).distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
    return listOf<Pair<String?, String>>(null to any) + shown.map { it to it }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Filters(state: WatchlistUiState, viewModel: WatchlistViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.filter.query,
            onValueChange = viewModel::setQuery,
            placeholder = { Text(stringResource(R.string.watch_search)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (state.filter.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.setQuery("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.watch_search_clear))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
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
            val any = stringResource(R.string.watch_filter_any)
            val statusOptions = listOf<Pair<WatchStatus?, String>>(null to any) +
                WatchStatus.entries.map { it to stringResource(it.labelRes()) }
            MenuChip(
                title = stringResource(R.string.watch_filter_status),
                active = state.filter.status != null,
                valueLabel = statusOptions.first { it.first == state.filter.status }.second,
                options = statusOptions,
                onSelect = viewModel::setStatus,
            )
            val typeOptions = listOf<Pair<WatchType?, String>>(null to any) +
                WatchType.entries.map { it to stringResource(it.labelRes()) }
            MenuChip(
                title = stringResource(R.string.watch_filter_type),
                active = state.filter.type != null,
                valueLabel = typeOptions.first { it.first == state.filter.type }.second,
                options = typeOptions,
                onSelect = viewModel::setType,
            )
            val genreOptions = textOptions(state.genres, state.filter.genre, any)
            MenuChip(
                title = stringResource(R.string.watch_filter_genre),
                active = state.filter.genre != null,
                valueLabel = state.filter.genre ?: any,
                options = genreOptions,
                onSelect = viewModel::setGenre,
            )
            val languageOptions = textOptions(state.languages, state.filter.language, any)
            MenuChip(
                title = stringResource(R.string.watch_filter_language),
                active = state.filter.language != null,
                valueLabel = state.filter.language ?: any,
                options = languageOptions,
                onSelect = viewModel::setLanguage,
            )
            val platformOptions = textOptions(state.platforms, state.filter.platform, any)
            MenuChip(
                title = stringResource(R.string.watch_filter_platform),
                active = state.filter.platform != null,
                valueLabel = state.filter.platform ?: any,
                options = platformOptions,
                onSelect = viewModel::setPlatform,
            )
            val addedByOptions = WatchAddedBy.entries.map { it to stringResource(it.labelRes()) }
            MenuChip(
                title = stringResource(R.string.watch_filter_added_by),
                active = state.filter.addedBy != WatchAddedBy.ANYONE,
                valueLabel = addedByOptions.first { it.first == state.filter.addedBy }.second,
                options = addedByOptions,
                onSelect = viewModel::setAddedBy,
            )
            val sortOptions = WatchSort.entries.map { it to stringResource(it.labelRes()) }
            MenuChip(
                title = stringResource(R.string.watch_sort_label),
                active = state.filter.sort != WatchSort.RECENT,
                valueLabel = sortOptions.first { it.first == state.filter.sort }.second,
                options = sortOptions,
                onSelect = viewModel::setSort,
            )
        }
    }
}

@Composable
private fun WatchCard(
    item: WatchItem,
    myUid: String?,
    names: Map<String, String>,
    onClick: () -> Unit,
    onChangeStatus: (WatchStatus) -> Unit,
    onDelete: () -> Unit,
) {
    val done = item.status == WatchStatus.WATCHED || item.status == WatchStatus.DROPPED
    // The partner's "Just me" title: visible, but only they can change it.
    val partnerOnly = partnerOnlyNote(item.scope == ItemScope.PERSONAL, item.ownerUid, myUid, names)
    Card(
        onClick = onClick,
        enabled = partnerOnly == null,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (done) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = item.title, style = MaterialTheme.typography.titleMedium)
                    val typeName = stringResource(item.type.labelRes())
                    Text(
                        text = item.releaseYear?.let { stringResource(R.string.watch_type_year, typeName, it) } ?: typeName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val details = listOf(item.genre, item.language, item.platform).filter { it.isNotBlank() }.joinToString(" · ")
                    if (details.isNotEmpty()) {
                        Text(text = details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val statusText = stringResource(item.status.labelRes())
                    Text(
                        text = item.watchedOn?.let { stringResource(R.string.watch_watched_on, it.formatTripDate()) } ?: statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary,
                    )
                    if (item.rating > 0) Stars(item.rating)
                    val addedBy = if (item.createdBy == myUid) {
                        stringResource(R.string.watch_added_by_you)
                    } else {
                        names[item.createdBy]?.let { stringResource(R.string.watch_added_by, it) }
                    }
                    val line = partnerOnly ?: addedBy
                    if (line != null) {
                        Text(text = line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(
                    imageVector = if (item.scope == ItemScope.SHARED) Icons.Rounded.Group else Icons.Rounded.Person,
                    contentDescription = stringResource(
                        if (item.scope == ItemScope.SHARED) R.string.watch_scope_shared_label else R.string.watch_scope_mine_label,
                    ),
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 4.dp, end = 8.dp).size(20.dp),
                )
                if (item.pendingSync) {
                    Icon(
                        Icons.Rounded.CloudUpload,
                        contentDescription = stringResource(R.string.reminders_waiting_to_sync),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, end = 8.dp).size(18.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (partnerOnly == null) {
                    com.twofold.app.ui.components.DeleteIconButton(
                        itemName = item.title,
                        needsPartner = item.scope == ItemScope.SHARED,
                        onConfirm = onDelete,
                    )
                }
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }, enabled = partnerOnly == null) {
                        Icon(
                            Icons.Rounded.SwapHoriz,
                            contentDescription = stringResource(R.string.watch_action_status, item.title),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        WatchStatus.entries.forEach { status ->
                            DropdownMenuItem(
                                text = { Text(stringResource(status.labelRes())) },
                                enabled = status != item.status,
                                onClick = {
                                    menuOpen = false
                                    onChangeStatus(status)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "What shall we watch?": one random title from the "Want to watch" list, optionally narrowed by type, genre and language. */
@Composable
private fun PickerDialog(picker: PickerState, viewModel: WatchlistViewModel) {
    val any = stringResource(R.string.watch_filter_any)
    AlertDialog(
        onDismissRequest = viewModel::closePicker,
        title = { Text(stringResource(R.string.watch_picker_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.watch_picker_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val typeOptions = listOf<Pair<WatchType?, String>>(null to any) +
                        WatchType.entries.map { it to stringResource(it.labelRes()) }
                    MenuChip(
                        title = stringResource(R.string.watch_filter_type),
                        active = picker.criteria.type != null,
                        valueLabel = typeOptions.first { it.first == picker.criteria.type }.second,
                        options = typeOptions,
                        onSelect = viewModel::setPickerType,
                    )
                    MenuChip(
                        title = stringResource(R.string.watch_filter_genre),
                        active = picker.criteria.genre != null,
                        valueLabel = picker.criteria.genre ?: any,
                        options = textOptions(picker.genres, picker.criteria.genre, any),
                        onSelect = viewModel::setPickerGenre,
                    )
                    MenuChip(
                        title = stringResource(R.string.watch_filter_language),
                        active = picker.criteria.language != null,
                        valueLabel = picker.criteria.language ?: any,
                        options = textOptions(picker.languages, picker.criteria.language, any),
                        onSelect = viewModel::setPickerLanguage,
                    )
                }
                Text(
                    text = stringResource(R.string.watch_picker_count, picker.candidateCount),
                    style = MaterialTheme.typography.labelLarge,
                )
                val chosen = picker.result
                if (chosen != null) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = chosen.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            val typeName = stringResource(chosen.type.labelRes())
                            val line = listOf(
                                chosen.releaseYear?.let { stringResource(R.string.watch_type_year, typeName, it) } ?: typeName,
                                chosen.genre,
                                chosen.language,
                                chosen.platform,
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                            Text(text = line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                } else if (picker.candidateCount == 0) {
                    Text(
                        text = stringResource(R.string.watch_picker_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (picker.result != null) {
                    TextButton(onClick = viewModel::startWatchingPicked) { Text(stringResource(R.string.watch_picker_start)) }
                }
                TextButton(onClick = viewModel::pick, enabled = picker.candidateCount > 0) {
                    Text(stringResource(if (picker.result != null) R.string.watch_picker_again else R.string.watch_picker_pick))
                }
            }
        },
        dismissButton = { TextButton(onClick = viewModel::closePicker) { Text(stringResource(R.string.watch_picker_close)) } },
    )
}
