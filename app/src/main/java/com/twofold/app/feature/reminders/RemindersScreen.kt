package com.twofold.app.feature.reminders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.twofold.app.domain.ReminderScopeFilter
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: RemindersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val myUid by viewModel.myUid.collectAsStateWithLifecycle()
    val names by viewModel.names.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // After a tick, say what happened (a repeating reminder rolls forward instead of completing) and offer Undo.
    var event by remember { mutableStateOf<RemindersEvent?>(null) }
    LaunchedEffect(viewModel) { viewModel.events.collect { event = it } }
    event?.let { current ->
        val message = when (current) {
            is RemindersEvent.Done -> stringResource(R.string.reminders_snack_done, current.title)
            is RemindersEvent.RolledForward ->
                stringResource(R.string.reminders_snack_rolled, current.title, current.nextDue.formatDateTime())
        }
        val undoLabel = stringResource(R.string.common_undo)
        LaunchedEffect(current) {
            val result = snackbarHostState.showSnackbar(message, undoLabel, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(current)
            event = null
        }
    }

    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0), // already applied by the app shell
                title = { Text(stringResource(R.string.reminders_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.reminders_add))
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            ReminderPermissionsCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Filters(
                scope = state.scopeFilter,
                showCompleted = state.showCompleted,
                onScope = viewModel::setScopeFilter,
                onShowCompleted = viewModel::setShowCompleted,
            )
            val sections = state.sections
            when {
                state.isLoading -> Unit
                state.showCompleted && state.completed.isEmpty() -> EmptyMessage(R.string.reminders_empty_completed)
                !state.showCompleted && sections.isEmpty -> EmptyMessage(R.string.reminders_empty_upcoming)
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp),
                ) {
                    if (state.showCompleted) {
                        items(state.completed, key = { it.id }) { reminder ->
                            ReminderRow(
                                reminder,
                                partnerOnly = partnerOnlyNote(reminder.scope == ReminderScope.PERSONAL, reminder.ownerUid, myUid, names),
                                onToggle = viewModel::toggleCompleted,
                                onClick = { onEdit(reminder.id) },
                                onDelete = { viewModel.delete(reminder) },
                            )
                        }
                    } else {
                        section(R.string.reminders_section_overdue, sections.overdue, true, viewModel, onEdit, myUid, names)
                        section(R.string.reminders_section_today, sections.today, false, viewModel, onEdit, myUid, names)
                        section(R.string.reminders_section_later, sections.later, false, viewModel, onEdit, myUid, names)
                    }
                }
            }
        }
    }
    com.twofold.app.ui.components.CelebrationOverlay(trigger = event)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    titleRes: Int,
    reminders: List<Reminder>,
    overdue: Boolean,
    viewModel: RemindersViewModel,
    onEdit: (String) -> Unit,
    myUid: String?,
    names: Map<String, String>,
) {
    if (reminders.isEmpty()) return
    item(key = "header-$titleRes") {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        )
    }
    items(reminders, key = { it.id }) { reminder ->
        ReminderRow(
            reminder,
            overdue = overdue,
            partnerOnly = partnerOnlyNote(reminder.scope == ReminderScope.PERSONAL, reminder.ownerUid, myUid, names),
            onToggle = viewModel::toggleCompleted,
            onClick = { onEdit(reminder.id) },
            onDelete = { viewModel.delete(reminder) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Filters(
    scope: ReminderScopeFilter,
    showCompleted: Boolean,
    onScope: (ReminderScopeFilter) -> Unit,
    onShowCompleted: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val scopes = listOf(
            ReminderScopeFilter.ALL to R.string.filter_all,
            ReminderScopeFilter.SHARED to R.string.filter_shared,
            ReminderScopeFilter.MINE to R.string.filter_mine,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            scopes.forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = scope == value,
                    onClick = { onScope(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, scopes.size),
                ) { com.twofold.app.ui.components.SegmentLabel(label) }
            }
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !showCompleted,
                onClick = { onShowCompleted(false) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text(stringResource(R.string.filter_upcoming)) }
            SegmentedButton(
                selected = showCompleted,
                onClick = { onShowCompleted(true) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text(stringResource(R.string.filter_completed)) }
        }
    }
}

@Composable
private fun EmptyMessage(messageRes: Int) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReminderRow(
    reminder: Reminder,
    /** Set when this is the other partner's "just me" reminder: it can be seen but not changed. */
    partnerOnly: String?,
    onToggle: (Reminder) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    overdue: Boolean = false,
) {
    val toggleDescription = stringResource(
        if (reminder.completed) R.string.reminders_mark_open else R.string.reminders_mark_done,
        reminder.title,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = partnerOnly == null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = reminder.completed,
            onCheckedChange = { onToggle(reminder) },
            enabled = partnerOnly == null,
            modifier = Modifier.semantics { contentDescription = toggleDescription },
        )
        Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(
                text = reminder.title,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (reminder.completed) TextDecoration.LineThrough else null,
                color = if (reminder.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            val repeat = if (reminder.recurrence.isRecurring) " · " + recurrenceLabel(reminder.recurrence) else ""
            Text(
                text = reminder.dueAt.formatDateTime() + repeat,
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (partnerOnly != null) {
                Text(text = partnerOnly, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (reminder.pendingSync) {
            Icon(
                Icons.Rounded.CloudUpload,
                contentDescription = stringResource(R.string.reminders_waiting_to_sync),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Icon(
            imageVector = if (reminder.scope == ReminderScope.SHARED) Icons.Rounded.Group else Icons.Rounded.Person,
            contentDescription = stringResource(
                if (reminder.scope == ReminderScope.SHARED) R.string.scope_shared else R.string.scope_mine,
            ),
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = 8.dp).size(20.dp),
        )
        // The partner's "just me" reminder can be seen but not deleted.
        if (partnerOnly == null) {
            com.twofold.app.ui.components.DeleteIconButton(
                itemName = reminder.title,
                needsPartner = reminder.scope == ReminderScope.SHARED,
                onConfirm = onDelete,
            )
        }
    }
}
