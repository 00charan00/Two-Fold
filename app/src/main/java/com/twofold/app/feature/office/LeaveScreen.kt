package com.twofold.app.feature.office

import android.content.Context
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveEdit
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.OfficeValidation
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.feature.trips.formatTripDate
import com.twofold.app.ui.components.ClickableField
import java.time.LocalDate

private fun messageText(context: Context, messageRes: Int): String = context.getString(messageRes)

private sealed interface LeaveDialogTarget {
    data object New : LeaveDialogTarget
    data class Existing(val id: String) : LeaveDialogTarget
}

private enum class DateTarget { Start, End }

/** My leave (and my partner's, read-only) with how many working days of each kind I have used this year. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaveScreen(
    onBack: () -> Unit,
    viewModel: LeaveViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var target by remember { mutableStateOf<LeaveDialogTarget?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.office_leave), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { target = LeaveDialogTarget.New }) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.office_add_leave))
            }
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "totals") { TotalsCard(state) }
            if (state.leaves.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.office_leave_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            items(state.leaves, key = { it.id }) { leave ->
                val mine = leave.uid == state.myUid
                LeaveRow(
                    leave = leave,
                    owner = if (mine) stringResource(R.string.office_you) else state.partnerName ?: stringResource(R.string.budget_partner_fallback),
                    past = leave.endDate.isBefore(state.today),
                    onClick = if (mine) ({ target = LeaveDialogTarget.Existing(leave.id) }) else null,
                    onDelete = if (mine) ({ viewModel.delete(leave.id) {} }) else null,
                )
            }
        }
    }

    val current = target
    if (current != null) {
        val existing = (current as? LeaveDialogTarget.Existing)?.let { t -> state.leaves.firstOrNull { it.id == t.id } }
        if (current is LeaveDialogTarget.Existing && existing == null) {
            target = null // deleted while the dialog was open
        } else {
            LeaveDialog(
                initial = existing,
                today = state.today,
                onSave = { edit ->
                    if (existing == null) {
                        viewModel.add(edit) { target = null }
                    } else {
                        viewModel.update(existing.id, edit) { target = null }
                    }
                },
                onDelete = existing?.let { l -> { viewModel.delete(l.id) { target = null } } },
                onDismiss = { target = null },
            )
        }
    }
}

@Composable
private fun TotalsCard(state: LeaveUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.office_leave_used_title, state.today.year),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                LeaveKind.entries.forEach { kind ->
                    val days = state.usedThisYear[kind] ?: 0
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            days.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            stringResource(kind.labelRes()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.office_leave_used_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun LeaveRow(leave: Leave, owner: String, past: Boolean, onClick: (() -> Unit)?, onDelete: (() -> Unit)?) {
    Card(
        modifier = Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        colors = CardDefaults.cardColors(
            containerColor = if (past) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.office_leave_row_title, owner, leaveTitle(leave.kind, leave.typeName)),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (leave.startDate == leave.endDate) {
                    leave.startDate.formatTripDate()
                } else {
                    stringResource(R.string.trip_dates_range, leave.startDate.formatTripDate(), leave.endDate.formatTripDate())
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            val days = java.time.temporal.ChronoUnit.DAYS.between(leave.startDate, leave.endDate).toInt() + 1
            Text(
                pluralStringResource(R.plurals.trip_duration_days, days, days),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (leave.note.isNotBlank()) {
                Text(leave.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
            // Only the person who owns the leave can delete it; leave is not shared data, so no partner approval.
            if (onDelete != null) {
                com.twofold.app.ui.components.DeleteIconButton(
                    itemName = leaveTitle(leave.kind, leave.typeName),
                    needsPartner = false,
                    onConfirm = onDelete,
                )
            }
        }
    }
}

@Composable
private fun LeaveDialog(
    initial: Leave?,
    today: LocalDate,
    onSave: (LeaveEdit) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(initial?.kind ?: LeaveKind.ANNUAL) }
    var startText by rememberSaveable { mutableStateOf((initial?.startDate ?: today).toString()) }
    var endText by rememberSaveable { mutableStateOf((initial?.endDate ?: today).toString()) }
    var note by rememberSaveable { mutableStateOf(initial?.note.orEmpty()) }
    var typeName by rememberSaveable { mutableStateOf(initial?.typeName.orEmpty()) }
    var picking by rememberSaveable { mutableStateOf<DateTarget?>(null) }
    val start = LocalDate.parse(startText)
    val end = LocalDate.parse(endText)
    val noteTooLong = note.trim().length > OfficeValidation.MAX_NOTE
    val typeNameTooLong = kind == LeaveKind.OTHER && typeName.trim().length > OfficeValidation.MAX_LEAVE_TYPE_NAME

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.office_add_leave else R.string.office_edit_leave)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val kinds = LeaveKind.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    kinds.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = kind == option,
                            onClick = { kind = option },
                            shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                        ) { Text(stringResource(option.labelRes()), maxLines = 1) }
                    }
                }
                if (kind == LeaveKind.OTHER) {
                    OutlinedTextField(
                        value = typeName,
                        onValueChange = { typeName = it },
                        label = { Text(stringResource(R.string.office_leave_type_name)) },
                        isError = typeNameTooLong,
                        supportingText = {
                            Text(stringResource(if (typeNameTooLong) R.string.office_err_type_name_long else R.string.office_leave_type_name_hint))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ClickableField(label = stringResource(R.string.office_from), value = start.formatTripDate(), onClick = { picking = DateTarget.Start })
                ClickableField(label = stringResource(R.string.office_to), value = end.formatTripDate(), onClick = { picking = DateTarget.End })
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.office_note_optional)) },
                    isError = noteTooLong,
                    supportingText = if (noteTooLong) {
                        { Text(stringResource(R.string.office_err_note_long)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !noteTooLong && !typeNameTooLong,
                onClick = { onSave(LeaveEdit(start, end, kind, note, typeName)) },
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )

    picking?.let { which ->
        TripDatePickerDialog(
            initial = if (which == DateTarget.Start) start else end,
            onPick = { picked ->
                if (which == DateTarget.Start) {
                    startText = picked.toString()
                    // Moving the start past the end drags the end along, like the trip form does.
                    if (picked.isAfter(end)) endText = picked.toString()
                } else {
                    endText = picked.toString()
                }
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}
