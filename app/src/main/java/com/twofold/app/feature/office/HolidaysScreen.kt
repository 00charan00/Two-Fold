package com.twofold.app.feature.office

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.OfficeValidation
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.feature.trips.formatTripDate
import com.twofold.app.ui.components.ClickableField
import java.time.LocalDate

private fun messageText(context: Context, messageRes: Int): String = context.getString(messageRes)

/** Which dialog is open: none, a new holiday, or an existing one (by id). */
private sealed interface HolidayDialogTarget {
    data object New : HolidayDialogTarget
    data class Existing(val id: String) : HolidayDialogTarget
}

/** Shared holidays: a day that is off for both of us, not counted as leave. Either of us can add or change them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidaysScreen(
    onBack: () -> Unit,
    viewModel: HolidaysViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var target by remember { mutableStateOf<HolidayDialogTarget?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.office_holidays), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { target = HolidayDialogTarget.New }) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.office_add_holiday))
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
            item(key = "hint") {
                Text(
                    stringResource(R.string.office_holidays_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.holidays.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.office_holidays_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            items(state.holidays, key = { it.id }) { holiday ->
                HolidayRow(holiday, past = holiday.date.isBefore(state.today), onClick = { target = HolidayDialogTarget.Existing(holiday.id) }, onDelete = { viewModel.delete(holiday.id) {} })
            }
        }
    }

    val current = target
    if (current != null) {
        val existing = (current as? HolidayDialogTarget.Existing)?.let { t -> state.holidays.firstOrNull { it.id == t.id } }
        if (current is HolidayDialogTarget.Existing && existing == null) {
            // The holiday was deleted (maybe by my partner) while the dialog was open.
            target = null
        } else {
            HolidayDialog(
                initial = existing,
                today = state.today,
                onSave = { date, name ->
                    if (existing == null) {
                        viewModel.add(date, name) { target = null }
                    } else {
                        viewModel.update(existing.id, date, name) { target = null }
                    }
                },
                onDelete = existing?.let { h -> { viewModel.delete(h.id) { target = null } } },
                onDismiss = { target = null },
            )
        }
    }
}

@Composable
private fun HolidayRow(holiday: Holiday, past: Boolean, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (past) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(holiday.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    holiday.date.formatTripDate(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Holidays are shared, so deleting one asks the partner too.
            com.twofold.app.ui.components.DeleteIconButton(itemName = holiday.name, needsPartner = true, onConfirm = onDelete)
        }
    }
}

@Composable
private fun HolidayDialog(
    initial: Holiday?,
    today: LocalDate,
    onSave: (LocalDate, String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var dateText by rememberSaveable { mutableStateOf((initial?.date ?: today).toString()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.parse(dateText)
    val nameTooLong = name.trim().length > OfficeValidation.MAX_HOLIDAY_NAME

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (initial == null) R.string.office_add_holiday else R.string.office_edit_holiday))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.office_holiday_name)) },
                    singleLine = true,
                    isError = nameTooLong,
                    supportingText = if (nameTooLong) {
                        { Text(stringResource(R.string.office_err_holiday_name_long)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                ClickableField(
                    label = stringResource(R.string.office_date),
                    value = date.formatTripDate(),
                    onClick = { picking = true },
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !nameTooLong, onClick = { onSave(date, name) }) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )

    if (picking) {
        TripDatePickerDialog(
            initial = date,
            onPick = {
                dateText = it.toString()
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}
