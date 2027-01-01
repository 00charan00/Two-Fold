package com.twofold.app.feature.health.body

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.Dates
import com.twofold.app.domain.health.AsianBmiRange
import com.twofold.app.domain.health.BmiAgeNote
import com.twofold.app.domain.health.BmiCategory
import com.twofold.app.domain.model.WeightEntry
import com.twofold.app.feature.health.ReminderSwitchRow
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.SegmentLabel
import java.time.LocalDate
import java.util.Locale

@StringRes
internal fun BmiCategory.labelRes(): Int = when (this) {
    BmiCategory.UNDERWEIGHT -> R.string.body_cat_underweight
    BmiCategory.NORMAL -> R.string.body_cat_normal
    BmiCategory.OVERWEIGHT -> R.string.body_cat_overweight
    BmiCategory.OBESE_I -> R.string.body_cat_obese1
    BmiCategory.OBESE_II -> R.string.body_cat_obese2
    BmiCategory.OBESE_III -> R.string.body_cat_obese3
}

@StringRes
internal fun AsianBmiRange.labelRes(): Int = when (this) {
    AsianBmiRange.UNDERWEIGHT -> R.string.body_asian_underweight
    AsianBmiRange.BELOW_INCREASED_RISK -> R.string.body_asian_low
    AsianBmiRange.INCREASED_RISK -> R.string.body_asian_increased
    AsianBmiRange.HIGHER_RISK -> R.string.body_asian_higher
}

/** "58.5" or "58,5" to 58.5f; null for anything else. */
internal fun parseDecimal(text: String): Float? = text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() }

/** One decimal place in the phone's own number style. */
internal fun oneDecimal(value: Double, locale: Locale): String = String.format(locale, "%.1f", value)

/**
 * Weight, height and BMI. Everyone sees both people's records, but only the owner gets the buttons (the server rules
 * also refuse a change by the other person). BMI is a screening number, never a diagnosis.
 */
@Composable
fun BodyScreen(viewModel: BodyViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dialogError by viewModel.dialogError.collectAsStateWithLifecycle()
    val reminderOn by viewModel.reminderOn.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val format = Dates.medium(locale)

    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) } }

    var viewingPartner by rememberSaveable { mutableStateOf(false) }
    var weightDialog by rememberSaveable { mutableStateOf<String?>(null) } // "new" or a weight id
    var heightDialog by rememberSaveable { mutableStateOf(false) }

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
                    stringResource(R.string.body_title),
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
                item(key = "summary-${person.uid}") { SummaryCard(person, format, locale) }
                if (person.isMe) {
                    item(key = "actions") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(onClick = { weightDialog = NEW }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.body_btn_log_weight))
                            }
                            OutlinedButton(onClick = { heightDialog = true }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.body_btn_set_height))
                            }
                        }
                    }
                    item(key = "remind") {
                        ReminderSwitchRow(
                            title = stringResource(R.string.body_remind_switch),
                            hint = stringResource(R.string.body_remind_hint),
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
                item(key = "historyTitle") {
                    Text(stringResource(R.string.body_history), style = MaterialTheme.typography.titleMedium)
                }
                if (person.weights.isEmpty() && !state.isLoading) {
                    item(key = "empty") {
                        Text(
                            stringResource(if (person.isMe) R.string.body_none_mine else R.string.body_none_partner, person.name),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(person.weights, key = { it.id }) { entry ->
                    WeightRow(
                        entry = entry,
                        format = format,
                        locale = locale,
                        onClick = if (person.isMe) ({ weightDialog = entry.id }) else null,
                        onDelete = if (person.isMe) ({ viewModel.deleteWeight(entry.id) {} }) else null,
                    )
                }
            }
        }
    }

    val me = state.me
    val editing: WeightEntry? = weightDialog?.let { id -> me?.weights?.firstOrNull { it.id == id } }
    if (weightDialog != null && me != null && (weightDialog == NEW || editing != null)) {
        WeightDialog(
            initial = editing,
            today = state.today,
            errorRes = dialogError,
            onSave = { date, kg -> viewModel.saveWeight(editing?.id, date, kg) { weightDialog = null } },
            onDelete = editing?.let { e -> { viewModel.deleteWeight(e.id) { weightDialog = null } } },
            onDismiss = { weightDialog = null; viewModel.clearDialogError() },
        )
    }
    if (heightDialog && me != null) {
        HeightDialog(
            currentCm = me.heights.firstOrNull()?.cm,
            today = state.today,
            errorRes = dialogError,
            onSave = { date, cm -> viewModel.saveHeight(date, cm) { heightDialog = false } },
            onDismiss = { heightDialog = false; viewModel.clearDialogError() },
        )
    }
}

@Composable
private fun SummaryCard(person: PersonBody, format: java.time.format.DateTimeFormatter, locale: Locale) {
    val summary = person.summary
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val latest = summary.latest
            if (latest == null) {
                Text(stringResource(R.string.body_no_weight_yet), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(stringResource(R.string.body_latest), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(R.string.body_kg, oneDecimal(latest.kg.toDouble(), locale)),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    stringResource(R.string.body_on_date, LocalDate.parse(latest.date).format(format)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val height = summary.heightCm
            if (height != null) {
                Text(stringResource(R.string.body_height_current, oneDecimal(height.toDouble(), locale)), style = MaterialTheme.typography.bodyMedium)
            }
            val bmi = summary.bmi
            if (bmi != null) {
                Text(
                    stringResource(R.string.body_bmi, oneDecimal(bmi.value, locale)),
                    style = MaterialTheme.typography.titleLarge,
                )
                bmi.category?.let { Text(stringResource(it.labelRes()), style = MaterialTheme.typography.bodyMedium) }
                bmi.asian?.let {
                    Text(
                        stringResource(R.string.body_asian_prefix, stringResource(it.labelRes())),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                when (bmi.ageNote) {
                    BmiAgeNote.ADULT -> Unit
                    BmiAgeNote.AGE_UNKNOWN_ASSUMED_ADULT -> Text(stringResource(R.string.body_age_unknown), style = MaterialTheme.typography.bodySmall)
                    BmiAgeNote.UNDER_20_NOT_CLASSIFIED -> Text(stringResource(R.string.body_under_20), style = MaterialTheme.typography.bodySmall)
                }
            } else if (latest != null) {
                Text(
                    stringResource(if (person.isMe) R.string.body_no_height_mine else R.string.body_no_height_partner, person.name),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            summary.changeSinceLastMonthKg?.let {
                Text(stringResource(R.string.body_change_month, signed(it, locale)), style = MaterialTheme.typography.bodySmall)
            }
            summary.changeSinceFirstKg?.let {
                Text(stringResource(R.string.body_change_first, signed(it, locale)), style = MaterialTheme.typography.bodySmall)
            }
            if (person.isMe) {
                val next = summary.nextDue
                if (latest == null || summary.dueForUpdate) {
                    Text(stringResource(R.string.body_due), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                } else if (next != null) {
                    Text(stringResource(R.string.body_next_due, next.format(format)), style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                stringResource(R.string.body_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun signed(value: Float, locale: Locale): String =
    String.format(locale, "%+.1f", value)

@Composable
private fun WeightRow(
    entry: WeightEntry,
    format: java.time.format.DateTimeFormatter,
    locale: Locale,
    onClick: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val base = Modifier.fillMaxWidth()
    Card(
        modifier = if (onClick != null) base.clickable(onClick = onClick) else base,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp).fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            val date = LocalDate.parse(entry.date).format(format)
            Text(date, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.body_kg, oneDecimal(entry.kg.toDouble(), locale)), style = MaterialTheme.typography.titleMedium)
            // Your own entries only; health data is private to each person, so no partner approval is needed.
            if (onDelete != null) {
                com.twofold.app.ui.components.DeleteIconButton(itemName = date, needsPartner = false, onConfirm = onDelete)
            }
        }
    }
}

@Composable
private fun WeightDialog(
    initial: WeightEntry?,
    today: LocalDate,
    errorRes: Int?,
    onSave: (LocalDate, Float) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val format = Dates.medium(locale)
    var date by remember { mutableStateOf(initial?.let { LocalDate.parse(it.date) } ?: today) }
    var text by remember { mutableStateOf(initial?.let { oneDecimal(it.kg.toDouble(), Locale.ROOT) } ?: "") }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var typedWrong by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.body_weight_add else R.string.body_weight_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (errorRes ?: if (typedWrong) R.string.body_number_invalid else null)?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(7); typedWrong = false },
                    label = { Text(stringResource(R.string.body_weight_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                ClickableField(
                    label = stringResource(R.string.body_date_label),
                    value = date.format(format),
                    onClick = { picking = true },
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
                val kg = parseDecimal(text)
                if (kg == null) typedWrong = true else onSave(date, kg)
            }) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
    if (picking) {
        TripDatePickerDialog(initial = date, onPick = { date = it; picking = false }, onDismiss = { picking = false })
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.body_weight_delete_title)) },
            text = { Text(stringResource(R.string.body_weight_delete_body)) },
            confirmButton = { Button(onClick = { confirmDelete = false; onDelete() }) { Text(stringResource(R.string.common_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun HeightDialog(
    currentCm: Float?,
    today: LocalDate,
    errorRes: Int?,
    onSave: (LocalDate, Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val format = Dates.medium(locale)
    var date by remember { mutableStateOf(today) }
    var text by remember { mutableStateOf(currentCm?.let { oneDecimal(it.toDouble(), Locale.ROOT) } ?: "") }
    var picking by remember { mutableStateOf(false) }
    var typedWrong by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.body_height_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (errorRes ?: if (typedWrong) R.string.body_number_invalid else null)?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(7); typedWrong = false },
                    label = { Text(stringResource(R.string.body_height_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                ClickableField(
                    label = stringResource(R.string.body_date_label),
                    value = date.format(format),
                    onClick = { picking = true },
                )
                Text(stringResource(R.string.body_height_hint), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val cm = parseDecimal(text)
                if (cm == null) typedWrong = true else onSave(date, cm)
            }) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
    if (picking) {
        TripDatePickerDialog(initial = date, onPick = { date = it; picking = false }, onDismiss = { picking = false })
    }
}

private const val NEW = "new"
