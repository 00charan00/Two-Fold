package com.twofold.app.feature.more

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.data.backup.BackupTable
import com.twofold.app.data.backup.RestorePlan
import com.twofold.app.data.backup.SkipReason
import java.time.LocalDate

/** The "Backup and restore" card of the More tab. The person picks the file through the system file picker. */
@Composable
fun BackupSection(modifier: Modifier = Modifier, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var askExportPassword by rememberSaveable { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.export(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.inspect(uri)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.backup_intro), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.backup_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { askExportPassword = true },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.backup_export)) }
            OutlinedButton(
                // Some file managers label a .json file with another type, so every file is offered.
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.backup_restore)) }
            if (state.busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.backup_working), style = MaterialTheme.typography.bodySmall)
            }
            state.message?.let { message ->
                when (message) {
                    is BackupMessage.Exported -> MessageText(stringResource(R.string.backup_saved, message.records), isError = false)
                    is BackupMessage.Restored -> MessageText(stringResource(R.string.backup_restored, message.records), isError = false)
                    is BackupMessage.NothingToAdd -> MessageText(stringResource(R.string.backup_nothing), isError = false)
                    is BackupMessage.Failed -> MessageText(
                        text = if (message.detail != null) stringResource(message.messageRes, message.detail) else stringResource(message.messageRes),
                        isError = true,
                    )
                }
                TextButton(onClick = viewModel::dismissMessage) { Text(stringResource(R.string.common_ok)) }
            }
        }
    }

    if (askExportPassword) {
        PasswordDialog(
            title = stringResource(R.string.backup_export_password_title),
            message = stringResource(R.string.backup_export_password_body),
            confirmLabel = stringResource(R.string.backup_export_with_password),
            askTwice = true,
            skipLabel = stringResource(R.string.backup_export_without_password),
            onConfirm = { password ->
                askExportPassword = false
                viewModel.setExportPassword(password)
                exportLauncher.launch("twofold-backup-${LocalDate.now()}-encrypted.json")
            },
            onSkip = {
                askExportPassword = false
                viewModel.setExportPassword(null)
                exportLauncher.launch("twofold-backup-${LocalDate.now()}.json")
            },
            onCancel = { askExportPassword = false },
        )
    }

    state.askPasswordFor?.let { uri ->
        PasswordDialog(
            title = stringResource(R.string.backup_open_password_title),
            message = stringResource(R.string.backup_open_password_body),
            confirmLabel = stringResource(R.string.backup_open_password_confirm),
            askTwice = false,
            wrong = state.passwordWasWrong,
            onConfirm = { password -> viewModel.inspect(uri, password) },
            onCancel = viewModel::cancelPassword,
        )
    }

    state.plan?.let { plan ->
        PlanDialog(plan = plan, onConfirm = viewModel::confirmRestore, onCancel = viewModel::cancelRestore)
    }
}

@Composable
private fun MessageText(text: String, isError: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun PlanDialog(plan: RestorePlan, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.backup_plan_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.backup_plan_from,
                        localDay(plan.file.createdAt),
                        plan.file.exportedByName.ifBlank { stringResource(R.string.budget_partner_fallback) },
                    ),
                )
                Text(stringResource(R.string.backup_plan_rules), style = MaterialTheme.typography.bodyMedium)
                plan.tables.filter { it.recordsInFile > 0 }.forEach { tablePlan ->
                    Text(
                        text = stringResource(
                            R.string.backup_plan_line,
                            stringResource(tablePlan.table.labelRes()),
                            tablePlan.toAdd.size,
                            tablePlan.alreadyHere,
                            tablePlan.skippedTotal,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    text = stringResource(R.string.backup_plan_total, plan.toAddTotal, plan.alreadyHereTotal, plan.skippedTotal),
                    style = MaterialTheme.typography.titleSmall,
                )
                val reasons = plan.tables.flatMap { it.skipped.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
                if (reasons.isNotEmpty()) {
                    Text(stringResource(R.string.backup_plan_skipped_title), style = MaterialTheme.typography.labelLarge)
                    reasons.forEach { (reason, count) ->
                        Text("$count: " + stringResource(reason.labelRes()), style = MaterialTheme.typography.bodySmall)
                    }
                }
                val problems = plan.tables.flatMap { it.problems }.take(MAX_SHOWN_PROBLEMS)
                if (problems.isNotEmpty()) {
                    Text(stringResource(R.string.backup_plan_problems_title), style = MaterialTheme.typography.labelLarge)
                    problems.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                if (plan.toAddTotal > 0) {
                    Text(
                        pluralStringResource(R.plurals.backup_plan_quota, plan.toAddTotal, plan.toAddTotal),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = plan.toAddTotal > 0) {
                Text(pluralStringResource(R.plurals.backup_plan_confirm, plan.toAddTotal, plan.toAddTotal))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private const val DATE_LENGTH = 10

/** The day the backup was made, in this phone's time zone (the file stores a UTC moment). */
private fun localDay(createdAt: String): String = try {
    java.time.Instant.parse(createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
} catch (e: java.time.format.DateTimeParseException) {
    createdAt.take(DATE_LENGTH)
}
private const val MAX_SHOWN_PROBLEMS = 5

@StringRes
private fun SkipReason.labelRes(): Int = when (this) {
    SkipReason.OTHER_PARTNERS_PRIVATE -> R.string.backup_skip_other_private
    SkipReason.OTHER_PARTNERS_SCHEDULE -> R.string.backup_skip_other_schedule
    SkipReason.MISSING_PARENT -> R.string.backup_skip_parent
    SkipReason.UNKNOWN_PERSON -> R.string.backup_skip_person
    SkipReason.UNREADABLE -> R.string.backup_skip_unreadable
    SkipReason.DUPLICATE_IN_FILE -> R.string.backup_skip_duplicate
}

@StringRes
internal fun BackupTable.labelRes(): Int = when (name) {
    "trips" -> R.string.backup_table_trips
    "reminders" -> R.string.backup_table_reminders
    "bucket_items" -> R.string.backup_table_bucket_items
    "places" -> R.string.backup_table_places
    "watch_items" -> R.string.backup_table_watch_items
    "subscriptions" -> R.string.backup_table_subscriptions
    "holidays" -> R.string.backup_table_holidays
    "packing_templates" -> R.string.backup_table_packing_templates
    "itinerary_items" -> R.string.backup_table_itinerary_items
    "packing_items" -> R.string.backup_table_packing_items
    "expenses" -> R.string.backup_table_expenses
    "trip_budgets" -> R.string.backup_table_trip_budgets
    "office_patterns" -> R.string.backup_table_office_patterns
    "office_exceptions" -> R.string.backup_table_office_exceptions
    "important_dates" -> R.string.backup_table_important_dates
    "love_notes" -> R.string.backup_table_love_notes
    "vault_entries" -> R.string.backup_table_vault_entries
    "periods" -> R.string.backup_table_periods
    "cycle_settings" -> R.string.backup_table_cycle_settings
    "weights" -> R.string.backup_table_weights
    "heights" -> R.string.backup_table_heights
    "medications" -> R.string.backup_table_medications
    "medication_logs" -> R.string.backup_table_medication_logs
    "office_schedules" -> R.string.backup_table_office_schedules
    "leaves" -> R.string.backup_table_leaves
    "leave_allowances" -> R.string.backup_table_leave_allowances
    // A kind added later without a label here must never be shown under another kind's name.
    else -> R.string.backup_table_other
}
