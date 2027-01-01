package com.twofold.app.feature.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.TripStatus
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Which date the picker is currently editing. */
private enum class DateTarget { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripEditScreen(
    onClose: () -> Unit,
    viewModel: TripEditViewModel = hiltViewModel(),
) {
    val form by viewModel.state.collectAsStateWithLifecycle()
    var pickerTarget by rememberSaveable { mutableStateOf<DateTarget?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(form.finished) { if (form.finished) onClose() }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Text(
                        stringResource(if (form.isNew) R.string.trip_new else R.string.trip_edit),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.common_cancel))
                    }
                },
            )
        },
    ) { padding ->
        if (form.isLoading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = form.name,
                onValueChange = viewModel::onNameChange,
                label = { Text(stringResource(R.string.trip_field_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.destination,
                onValueChange = viewModel::onDestinationChange,
                label = { Text(stringResource(R.string.trip_field_destination)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ClickableField(
                    label = stringResource(R.string.trip_field_start),
                    value = form.startDate.formatTripDate(),
                    onClick = { pickerTarget = DateTarget.START },
                    modifier = Modifier.weight(1f),
                )
                ClickableField(
                    label = stringResource(R.string.trip_field_end),
                    value = form.endDate.formatTripDate(),
                    onClick = { pickerTarget = DateTarget.END },
                    modifier = Modifier.weight(1f),
                )
            }
            DropdownField(
                label = stringResource(R.string.trip_field_status),
                value = stringResource(form.status.labelRes()),
                options = TripStatus.entries.sortedBy { it.statusPickerOrder() },
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = viewModel::onStatusChange,
            )
            Text(
                text = stringResource(R.string.trip_status_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = form.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.trip_field_notes)) },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.trip_hint_shared),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            form.errorRes?.let {
                Text(text = stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Button(
                onClick = viewModel::save,
                enabled = !form.isSaving,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (form.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.common_save))
                }
            }
            if (!form.isNew) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    enabled = !form.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    pickerTarget?.let { target ->
        val current = if (target == DateTarget.START) form.startDate else form.endDate
        TripDatePickerDialog(
            initial = current,
            onPick = { date ->
                if (target == DateTarget.START) viewModel.onStartDateChange(date) else viewModel.onEndDateChange(date)
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.trip_delete_title)) },
            text = { Text(stringResource(R.string.trip_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

/**
 * A date picker for a plain calendar date. The picker works in UTC milliseconds, so the date is converted both
 * ways with UTC; that keeps it from ever shifting to the neighbouring day in any time zone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripDatePickerDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val picked = pickerState.selectedDateMillis
                if (picked == null) onDismiss() else onPick(Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate())
            }) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    ) { DatePicker(state = pickerState) }
}
