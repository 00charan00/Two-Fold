package com.twofold.app.feature.health.meds

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.Dates
import com.twofold.app.domain.health.MedicationSchedule
import com.twofold.app.domain.model.HealthValidation
import com.twofold.app.domain.model.MedicationRepeat
import com.twofold.app.domain.model.MedicationStatus
import com.twofold.app.domain.repository.MedicationDraft
import com.twofold.app.feature.health.ReminderSwitchRow
import com.twofold.app.feature.trips.TimePickerDialog
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField
import com.twofold.app.ui.components.SegmentLabel
import java.time.LocalDate

@StringRes
internal fun MedicationRepeat.labelRes(): Int = when (this) {
    MedicationRepeat.DAILY -> R.string.meds_repeat_daily
    MedicationRepeat.WEEKLY -> R.string.meds_repeat_weekly
    MedicationRepeat.ONCE -> R.string.meds_repeat_once
}

/**
 * Each person's medications and today's taken / skipped answers. Both can look at both lists; only the owner gets the
 * buttons (the server rules refuse a change by the other person as well). It records what happened; it is not medical advice.
 */
@Composable
fun MedsScreen(viewModel: MedsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dialogError by viewModel.dialogError.collectAsStateWithLifecycle()
    val reminderOn by viewModel.reminderOn.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val format = Dates.medium(locale)

    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) } }

    var viewingPartner by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) } // "new" or a medication id

    val person = if (viewingPartner) state.partner ?: state.me else state.me

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "title") {
                Text(
                    stringResource(R.string.meds_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            val partner = state.partner
            if (partner != null) {
                item(key = "switch") {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !viewingPartner,
                            onClick = { viewingPartner = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { SegmentLabel(stringResource(R.string.body_mine)) }
                        SegmentedButton(
                            selected = viewingPartner,
                            onClick = { viewingPartner = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { SegmentLabel(stringResource(R.string.body_partner, partner.name)) }
                    }
                }
            }
            if (person != null) {
                if (person.isMe) {
                    item(key = "add") {
                        Button(onClick = { dialog = NEW }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.meds_btn_add))
                        }
                    }
                    item(key = "remind") {
                        ReminderSwitchRow(
                            title = stringResource(R.string.meds_remind_switch),
                            hint = stringResource(R.string.meds_remind_hint),
                            checked = reminderOn,
                            onChange = viewModel::setReminder,
                        )
                    }
                } else {
                    item(key = "viewonly") {
                        Text(
                            stringResource(R.string.body_view_only, person.name),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (person.items.isEmpty() && !state.isLoading) {
                    item(key = "empty") {
                        Text(
                            stringResource(if (person.isMe) R.string.meds_none_mine else R.string.meds_none_partner, person.name),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(person.items, key = { it.medication.id }) { item ->
                    MedCard(
                        item = item,
                        isMe = person.isMe,
                        onAnswer = { viewModel.answer(item, it) },
                        onEdit = { dialog = item.medication.id },
                        onDelete = { viewModel.delete(item.medication.id) {} },
                        format = format,
                    )
                }
                item(key = "note") {
                    Text(
                        stringResource(R.string.meds_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    val me = state.me
    val editing = dialog?.let { id -> me?.items?.firstOrNull { it.medication.id == id }?.medication }
    if (dialog != null && me != null && (dialog == NEW || editing != null)) {
        MedDialog(
            initial = editing,
            today = state.today,
            errorRes = dialogError,
            onSave = { draft -> viewModel.save(editing?.id, draft) { dialog = null } },
            onDelete = editing?.let { m -> { viewModel.delete(m.id) { dialog = null } } },
            onDismiss = { dialog = null; viewModel.clearDialogError() },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedCard(
    item: MedItem,
    isMe: Boolean,
    onAnswer: (MedicationStatus) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    format: java.time.format.DateTimeFormatter,
) {
    val med = item.medication
    val base = Modifier.fillMaxWidth()
    Card(
        modifier = if (isMe) base.clickable(onClick = onEdit) else base,
        colors = CardDefaults.cardColors(
            containerColor = if (item.active) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(med.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                // Your own medication only (health data is private to each person); no partner approval is needed.
                if (isMe) com.twofold.app.ui.components.DeleteIconButton(itemName = med.name, needsPartner = false, onConfirm = onDelete)
            }
            val dosage = med.dosage.takeIf { it.isNotBlank() }
            Text(
                listOfNotNull(dosage, stringResource(R.string.meds_at_time, med.time), stringResource(med.repeat.labelRes())).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            val ends = med.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (ends != null) {
                Text(
                    stringResource(if (item.active) R.string.meds_until else R.string.meds_ended, ends.format(format)),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else if (!item.active) {
                Text(stringResource(R.string.meds_finished), style = MaterialTheme.typography.bodySmall)
            }
            if (med.notes.isNotBlank()) {
                Text(med.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.dueToday) {
                val taken = item.today
                if (isMe) {
                    Text(stringResource(R.string.meds_today), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = taken?.status == MedicationStatus.TAKEN,
                            onClick = { onAnswer(MedicationStatus.TAKEN) },
                            label = { Text(stringResource(R.string.meds_taken)) },
                        )
                        FilterChip(
                            selected = taken?.status == MedicationStatus.SKIPPED,
                            onClick = { onAnswer(MedicationStatus.SKIPPED) },
                            label = { Text(stringResource(R.string.meds_skipped)) },
                        )
                    }
                } else {
                    Text(
                        when (taken?.status) {
                            MedicationStatus.TAKEN -> stringResource(R.string.meds_today_taken, taken.time.ifBlank { "--:--" })
                            MedicationStatus.SKIPPED -> stringResource(R.string.meds_today_skipped)
                            null -> stringResource(R.string.meds_today_not_recorded)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun MedDialog(
    initial: com.twofold.app.domain.model.Medication?,
    today: LocalDate,
    errorRes: Int?,
    onSave: (MedicationDraft) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val format = Dates.medium(locale)
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var dosage by remember { mutableStateOf(initial?.dosage ?: "") }
    var time by remember { mutableStateOf(initial?.time ?: "08:00") }
    var start by remember { mutableStateOf(initial?.let { HealthValidation.date(it.startDate) } ?: today) }
    var end by remember { mutableStateOf<LocalDate?>(initial?.endDate?.let { HealthValidation.date(it) }) }
    var repeat by remember { mutableStateOf(initial?.repeat ?: MedicationRepeat.DAILY) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var picking by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.meds_add_title else R.string.meds_edit_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                errorRes?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(HealthValidation.MAX_NAME) },
                    label = { Text(stringResource(R.string.meds_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it.take(HealthValidation.MAX_DOSAGE) },
                    label = { Text(stringResource(R.string.meds_dosage_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ClickableField(stringResource(R.string.meds_time_label), time, onClick = { picking = PICK_TIME })
                DropdownField(
                    label = stringResource(R.string.meds_repeat_label),
                    value = stringResource(repeat.labelRes()),
                    options = MedicationRepeat.entries.toList(),
                    optionLabel = { stringResource(it.labelRes()) },
                    onSelect = { repeat = it },
                )
                ClickableField(stringResource(R.string.meds_start_label), start.format(format), onClick = { picking = PICK_START })
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.meds_has_end), modifier = Modifier.weight(1f))
                    Switch(checked = end != null, onCheckedChange = { on -> end = if (on) start.plusDays(30) else null })
                }
                end?.let { ClickableField(stringResource(R.string.meds_end_label), it.format(format), onClick = { picking = PICK_END }) }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(HealthValidation.MAX_NOTES) },
                    label = { Text(stringResource(R.string.meds_notes_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(MedicationDraft(name.trim(), dosage.trim(), time, start, end, repeat, notes.trim()))
            }) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )

    when (picking) {
        PICK_TIME -> TimePickerDialog(
            initial = MedicationSchedule.parseTime(time),
            onPick = { picked -> time = "%02d:%02d".format(picked.hour, picked.minute); picking = null },
            onDismiss = { picking = null },
        )
        PICK_START -> TripDatePickerDialog(
            initial = start,
            onPick = { picked ->
                start = picked
                end = end?.let { if (it.isBefore(picked)) picked else it }
                picking = null
            },
            onDismiss = { picking = null },
        )
        PICK_END -> TripDatePickerDialog(
            initial = end ?: start,
            onPick = { picked -> end = picked; picking = null },
            onDismiss = { picking = null },
        )
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.meds_delete_title)) },
            text = { Text(stringResource(R.string.meds_delete_body)) },
            confirmButton = { Button(onClick = { confirmDelete = false; onDelete() }) { Text(stringResource(R.string.common_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

private const val NEW = "new"
private const val PICK_TIME = "time"
private const val PICK_START = "start"
private const val PICK_END = "end"
