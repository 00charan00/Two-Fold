package com.twofold.app.feature.health.period

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.Dates
import com.twofold.app.domain.cycle.PeriodDays
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.HealthValidation
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField
import java.time.LocalDate
import java.util.UUID

/**
 * Adds a past period or edits a logged one: first and last day (or "still in progress"), notes, and the flow of each day.
 * The days listed are the ones whose flow can be recorded (see [PeriodDays.editable]); moving the first or last day never
 * shifts a day's flow to another date. [onDelete] is null when adding.
 */
@Composable
fun PeriodEditDialog(
    initial: PeriodRecord?,
    today: LocalDate,
    errorRes: Int?,
    onSave: (PeriodRecord) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val format = Dates.medium(locale)
    var draft by remember {
        mutableStateOf(initial ?: oneDayPeriod(today))
    }
    val adding = initial == null
    var picking by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val start = HealthValidation.date(draft.start) ?: today
    val end = HealthValidation.date(draft.end)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.period_add_title else R.string.period_edit_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // At the top, so a refusal is seen without scrolling a long list of days.
                errorRes?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                ClickableField(
                    label = stringResource(R.string.period_start_label),
                    value = start.format(format),
                    onClick = { picking = PICK_START },
                )
                if (!adding) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.period_still_going), modifier = Modifier.weight(1f))
                    Switch(
                        checked = end == null,
                        onCheckedChange = { going ->
                            draft = PeriodDays.pruned(
                                draft.copy(end = if (going) null else minOf(today, start.plusDays(4)).toString()),
                            )
                        },
                    )
                }
                if (!adding && end != null) {
                    ClickableField(
                        label = stringResource(R.string.period_end_label),
                        value = end.format(format),
                        onClick = { picking = PICK_END },
                    )
                }
                OutlinedTextField(
                    value = draft.notes,
                    onValueChange = { draft = draft.copy(notes = it.take(HealthValidation.MAX_NOTES)) },
                    label = { Text(stringResource(R.string.period_notes_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                val days = PeriodDays.editable(draft, today)
                if (days != null) {
                    Text(stringResource(R.string.period_flow_by_day), style = MaterialTheme.typography.titleSmall)
                    var day = days.start
                    while (!day.isAfter(days.endInclusive)) {
                        val date = day
                        val current = PeriodDays.flowOn(draft, date)
                        DropdownField(
                            label = date.format(format),
                            value = stringResource(current?.labelRes() ?: R.string.period_flow_not_recorded),
                            options = listOf<DailyFlow?>(null) + DailyFlow.entries,
                            optionLabel = { stringResource(it?.labelRes() ?: R.string.period_flow_not_recorded) },
                            onSelect = { chosen -> draft = PeriodDays.withFlow(draft, date, chosen, today) ?: draft },
                        )
                        day = day.plusDays(1)
                    }
                }
                if (adding && end != null) {
                    val next = end.plusDays(1)
                    val canAdd = !next.isAfter(today) && java.time.temporal.ChronoUnit.DAYS.between(start, next) < PeriodDays.OPEN_PERIOD_MAX_DAYS
                    if (canAdd) {
                        TextButton(onClick = {
                            // The new day starts with the previous day's flow; the person changes it in its row.
                            val carry = PeriodDays.flowOn(draft, end)?.takeIf { it != DailyFlow.NONE } ?: DailyFlow.MEDIUM
                            val longer = draft.copy(end = next.toString())
                            draft = PeriodDays.withFlow(longer, next, carry, today) ?: draft
                        }) { Text(stringResource(R.string.period_add_next_day)) }
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.period_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(draft) }) { Text(stringResource(R.string.common_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )

    when (picking) {
        PICK_START -> TripDatePickerDialog(
            initial = start,
            onPick = { picked ->
                if (adding) {
                    // A new period is one day long; the person adds further days with "Add next day".
                    draft = oneDayPeriod(picked, draft.notes, draft.id)
                } else {
                    // Moving the first day past the last drags the last day along.
                    val newEnd = end?.let { if (it.isBefore(picked)) picked else it }
                    draft = PeriodDays.pruned(draft.copy(start = picked.toString(), end = newEnd?.toString()))
                }
                picking = null
            },
            onDismiss = { picking = null },
        )
        PICK_END -> TripDatePickerDialog(
            initial = end ?: start,
            onPick = { picked ->
                draft = PeriodDays.pruned(draft.copy(end = picked.toString()))
                picking = null
            },
            onDismiss = { picking = null },
        )
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.period_delete_title)) },
            text = { Text(stringResource(R.string.period_delete_body)) },
            confirmButton = {
                Button(onClick = { confirmDelete = false; onDelete() }) { Text(stringResource(R.string.period_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

/** A new period: just [day], with a medium flow that the person can change. */
private fun oneDayPeriod(day: LocalDate, notes: String = "", id: String = UUID.randomUUID().toString()) = PeriodRecord(
    id = id, start = day.toString(), end = day.toString(), flow = DailyFlow.MEDIUM.name, notes = notes,
    dailyFlow = mapOf(day.toString() to DailyFlow.MEDIUM.name),
)

private const val PICK_START = "start"
private const val PICK_END = "end"
