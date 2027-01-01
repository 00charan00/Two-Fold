package com.twofold.app.feature.bucket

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.ui.components.partnerOnlyNote
import com.twofold.app.domain.BucketStats
import com.twofold.app.domain.model.BucketItem
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.ScopeFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BucketScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: BucketViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // After a tick, confirm what happened and offer Undo.
    var event by remember { mutableStateOf<BucketCompletedEvent?>(null) }
    LaunchedEffect(viewModel) { viewModel.events.collect { event = it } }
    event?.let { current ->
        val message = stringResource(R.string.bucket_snack_done, current.title)
        val undoLabel = stringResource(R.string.common_undo)
        LaunchedEffect(current) {
            val result = snackbarHostState.showSnackbar(message, undoLabel, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoCompleted(current)
            event = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.bucket_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.bucket_add))
            }
        },
    ) { padding ->
        val shown = if (state.showCompleted) state.completed else state.pending
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            // The slot always exists (empty when there is nothing to show): if the card were added later, above the
            // filters, the list would stay scrolled and the card would open cut off or out of sight.
            item(key = "stats") { if (state.stats.total > 0) ProgressCard(state.stats) }
            item(key = "filters") {
                Filters(state, viewModel)
            }
            if (!state.isLoading && shown.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(emptyMessage(state)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
            }
            items(shown, key = { it.id }) { item ->
                BucketRow(
                    item = item,
                    myUid = state.myUid,
                    names = state.names,
                    onToggle = { viewModel.toggleCompleted(item) },
                    onClick = { onEdit(item.id) },
                    onDelete = { viewModel.delete(item) },
                )
            }
        }
    }
    com.twofold.app.ui.components.CelebrationOverlay(trigger = event)
    }
}

private fun emptyMessage(state: BucketUiState): Int = when {
    state.showCompleted -> R.string.bucket_empty_done
    state.stats.total == 0 -> R.string.bucket_empty_none
    // Everything is done (and no filter is hiding anything): say so, instead of blaming the filters.
    state.stats.completed == state.stats.total && state.completed.isNotEmpty() -> R.string.bucket_empty_all_done
    else -> R.string.bucket_empty_filtered
}

@Composable
private fun ProgressCard(stats: BucketStats) {
    val summary = stringResource(R.string.bucket_progress, stats.completed, stats.total, stats.percent)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { contentDescription = summary },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = summary,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            LinearProgressIndicator(
                progress = { stats.percent / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Filters(state: BucketUiState, viewModel: BucketViewModel) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val kinds = listOf<Pair<BucketKind?, Int>>(
            null to R.string.filter_all,
            BucketKind.BUCKET to R.string.kind_bucket,
            BucketKind.WISH to R.string.kind_wish,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            kinds.forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = state.filter.kind == value,
                    onClick = { viewModel.setKind(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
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
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !state.showCompleted,
                onClick = { viewModel.setShowCompleted(false) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text(stringResource(R.string.bucket_status_todo)) }
            SegmentedButton(
                selected = state.showCompleted,
                onClick = { viewModel.setShowCompleted(true) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text(stringResource(R.string.bucket_status_done)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuChip(
                label = stringResource(R.string.bucket_filter_category),
                selected = state.filter.category,
                options = state.categories,
                optionLabel = { categoryLabel(it) },
                onSelect = viewModel::setCategory,
            )
            MenuChip(
                label = stringResource(R.string.bucket_filter_priority),
                selected = state.filter.priority,
                options = BucketPriority.entries.reversed(),
                optionLabel = { priorityLabel(it) },
                onSelect = viewModel::setPriority,
            )
        }
    }
}

/** A filter chip that opens a menu: "Any" or one of [options]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T : Any> MenuChip(
    label: String,
    selected: T?,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val any = stringResource(R.string.bucket_filter_any)
    val current = if (selected == null) any else optionLabel(selected)
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { expanded = true },
            label = { Text("$label: $current") },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(any) }, onClick = { expanded = false; onSelect(null) })
            options.forEach { option ->
                DropdownMenuItem(text = { Text(optionLabel(option)) }, onClick = { expanded = false; onSelect(option) })
            }
        }
    }
}

@Composable
private fun BucketRow(
    item: BucketItem,
    myUid: String?,
    names: Map<String, String>,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val toggleDescription = stringResource(
        if (item.completed) R.string.reminders_mark_open else R.string.reminders_mark_done,
        item.title,
    )
    // The partner's "Just me" item: visible, but only they can change it.
    val partnerOnly = partnerOnlyNote(item.scope == ItemScope.PERSONAL, item.ownerUid, myUid, names)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = partnerOnly == null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = item.completed,
            onCheckedChange = { onToggle() },
            enabled = partnerOnly == null,
            modifier = Modifier.semantics { contentDescription = toggleDescription },
        )
        Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (item.completed) TextDecoration.LineThrough else null,
                color = if (item.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = categoryLabel(item.category) + " · " + stringResource(R.string.bucket_priority_suffix, priorityLabel(item.priority)),
                style = MaterialTheme.typography.bodySmall,
                color = if (item.priority == BucketPriority.HIGH && !item.completed) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            item.targetDate?.let {
                Text(
                    text = stringResource(R.string.bucket_target, it.formatTarget()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val addedBy = if (item.createdBy == myUid) {
                stringResource(R.string.bucket_added_by_you)
            } else {
                names[item.createdBy]?.let { stringResource(R.string.bucket_added_by, it) }
            }
            val line = partnerOnly ?: addedBy
            if (line != null) {
                Text(text = line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Icon(
            imageVector = if (item.kind == BucketKind.WISH) Icons.Rounded.ShoppingBag else Icons.Rounded.Star,
            contentDescription = kindLabel(item.kind),
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(start = 8.dp).size(20.dp),
        )
        Icon(
            imageVector = if (item.scope == ItemScope.SHARED) Icons.Rounded.Group else Icons.Rounded.Person,
            contentDescription = stringResource(if (item.scope == ItemScope.SHARED) R.string.scope_shared else R.string.scope_mine),
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = 8.dp).size(20.dp),
        )
        if (partnerOnly == null) {
            com.twofold.app.ui.components.DeleteIconButton(
                itemName = item.title,
                needsPartner = item.scope == ItemScope.SHARED,
                onConfirm = onDelete,
            )
        }
    }
}
