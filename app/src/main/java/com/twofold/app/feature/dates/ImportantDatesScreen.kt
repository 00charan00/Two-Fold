package com.twofold.app.feature.dates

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
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateEdit
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.ImportantDates
import com.twofold.app.domain.model.TogetherFor
import com.twofold.app.domain.model.UpcomingDate
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.feature.trips.formatTripDate
import com.twofold.app.ui.components.ClickableField
import java.time.LocalDate

private fun messageText(context: android.content.Context, messageRes: Int): String = context.getString(messageRes)

/** Which dialog is open: none, a new date, the "Together since" date, or an existing date (by id). */
private sealed interface DateDialogTarget {
    data object New : DateDialogTarget
    data object Together : DateDialogTarget
    data class Existing(val id: String) : DateDialogTarget
}

@Composable
fun kindLabel(kind: ImportantDateKind): String = stringResource(
    when (kind) {
        ImportantDateKind.TOGETHER -> R.string.dates_kind_together
        ImportantDateKind.ANNIVERSARY -> R.string.dates_kind_anniversary
        ImportantDateKind.BIRTHDAY -> R.string.dates_kind_birthday
        ImportantDateKind.CUSTOM -> R.string.dates_kind_custom
    },
)

/** "Today", "Tomorrow" or "In 12 days". */
@Composable
fun countdownText(daysAway: Int): String = when (daysAway) {
    0 -> stringResource(R.string.dates_today)
    1 -> stringResource(R.string.dates_tomorrow)
    else -> pluralStringResource(R.plurals.dates_in_days, daysAway, daysAway)
}

/** "2 years, 3 months and 5 days". */
@Composable
fun togetherText(t: TogetherFor): String = when {
    t.years > 0 -> stringResource(
        R.string.dates_together_join,
        pluralStringResource(R.plurals.dates_part_years, t.years, t.years),
        stringResource(
            R.string.dates_together_join,
            pluralStringResource(R.plurals.dates_part_months, t.months, t.months),
            pluralStringResource(R.plurals.dates_part_days, t.days, t.days),
        ),
    )
    t.months > 0 -> stringResource(
        R.string.dates_together_join,
        pluralStringResource(R.plurals.dates_part_months, t.months, t.months),
        pluralStringResource(R.plurals.dates_part_days, t.days, t.days),
    )
    else -> pluralStringResource(R.plurals.dates_together_days_only, t.days, t.days)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportantDatesScreen(
    onBack: () -> Unit,
    viewModel: ImportantDatesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var target by remember { mutableStateOf<DateDialogTarget?>(null) }
    var showReminders by rememberSaveable { mutableStateOf(false) }
    if (showReminders) DateRemindersDialog(onDismiss = { showReminders = false })
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.dates_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showReminders = true }) {
                        Icon(Icons.Rounded.Notifications, contentDescription = stringResource(R.string.dates_reminders_open))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { target = DateDialogTarget.New }) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.dates_add))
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
            item(key = "together") {
                TogetherCard(state.together, state.togetherFor, onClick = { target = DateDialogTarget.Together })
            }
            if (state.upcoming.isEmpty() && state.past.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.dates_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            items(state.upcoming, key = { it.item.id }) { entry ->
                UpcomingRow(
                    entry,
                    onClick = { target = DateDialogTarget.Existing(entry.item.id) },
                    onDelete = { viewModel.delete(entry.item.id) {} },
                )
            }
            if (state.past.isNotEmpty()) {
                item(key = "past-header") {
                    Text(
                        stringResource(R.string.dates_past),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                items(state.past, key = { it.id }) { item ->
                    PastRow(
                        item,
                        onClick = { target = DateDialogTarget.Existing(item.id) },
                        onDelete = { viewModel.delete(item.id) {} },
                    )
                }
            }
        }
    }

    val current = target
    if (current != null) {
        val all = state.upcoming.map { it.item } + state.past
        val existing = (current as? DateDialogTarget.Existing)?.let { t -> all.firstOrNull { it.id == t.id } }
        if (current is DateDialogTarget.Existing && existing == null) {
            // Deleted (maybe by my partner) while the dialog was open.
            target = null
        } else {
            DateDialog(
                kind = when (current) {
                    DateDialogTarget.Together -> ImportantDateKind.TOGETHER
                    else -> existing?.kind
                },
                initial = if (current == DateDialogTarget.Together) state.together else existing,
                today = state.today,
                onSave = { edit ->
                    viewModel.save(if (current is DateDialogTarget.Existing) current.id else null, edit) { target = null }
                },
                onDelete = (if (current == DateDialogTarget.Together) null else existing)?.let { d ->
                    { viewModel.delete(d.id) { target = null } }
                },
                onDismiss = { target = null },
            )
        }
    }
}

@Composable
private fun TogetherCard(together: ImportantDate?, duration: TogetherFor?, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.dates_kind_together),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (together == null) {
                Text(
                    stringResource(R.string.dates_together_unset),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                if (duration != null) {
                    Text(
                        togetherText(duration),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        pluralStringResource(R.plurals.dates_together_total_days, duration.totalDays.toInt(), duration.totalDays.toInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    together.date.formatTripDate(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun UpcomingRow(entry: UpcomingDate, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entry.item.title, style = MaterialTheme.typography.titleMedium)
                val detail = buildString {
                    append(kindLabel0(entry))
                    append(" · ")
                    append(entry.next.formatTripDate())
                }
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (entry.turning != null && entry.turning > 0) {
                    Text(
                        pluralStringResource(R.plurals.dates_years_marked, entry.turning, entry.turning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                countdownText(entry.daysAway),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            // Special days are shared, so deleting one asks the partner too.
            com.twofold.app.ui.components.DeleteIconButton(itemName = entry.item.title, needsPartner = true, onConfirm = onDelete)
        }
    }
}

@Composable
private fun kindLabel0(entry: UpcomingDate): String = kindLabel(entry.item.kind)

@Composable
private fun PastRow(item: ImportantDate, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    item.date.formatTripDate(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            com.twofold.app.ui.components.DeleteIconButton(itemName = item.title, needsPartner = true, onConfirm = onDelete)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(
    kind: ImportantDateKind?,
    initial: ImportantDate?,
    today: LocalDate,
    onSave: (ImportantDateEdit) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val together = kind == ImportantDateKind.TOGETHER
    var chosenKind by rememberSaveable { mutableStateOf((kind ?: ImportantDateKind.ANNIVERSARY).key) }
    val activeKind = ImportantDateKind.fromKey(chosenKind) ?: ImportantDateKind.ANNIVERSARY
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var dateText by rememberSaveable { mutableStateOf((initial?.date ?: today).toString()) }
    var yearly by rememberSaveable { mutableStateOf(initial?.yearly ?: true) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.parse(dateText)
    val titleTooLong = title.trim().length > ImportantDates.MAX_TITLE
    val newOnes = listOf(ImportantDateKind.ANNIVERSARY, ImportantDateKind.BIRTHDAY, ImportantDateKind.CUSTOM)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when {
                        together -> R.string.dates_set_together
                        initial == null -> R.string.dates_add
                        else -> R.string.dates_edit
                    },
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!together && initial == null) {
                    // Chips that wrap onto a second line when needed: a segmented row is too narrow for "Anniversary" in a dialog.
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        newOnes.forEach { k ->
                            androidx.compose.material3.FilterChip(
                                selected = activeKind == k,
                                onClick = { chosenKind = k.key },
                                label = { Text(kindLabel(k), maxLines = 1) },
                            )
                        }
                    }
                }
                if (!together) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.dates_name)) },
                        singleLine = true,
                        isError = titleTooLong,
                        supportingText = if (titleTooLong) {
                            { Text(stringResource(R.string.dates_err_title_long)) }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ClickableField(
                    label = stringResource(R.string.dates_date),
                    value = date.formatTripDate(),
                    onClick = { picking = true },
                )
                if (!together && (initial?.kind ?: activeKind) == ImportantDateKind.CUSTOM) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { yearly = !yearly },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = yearly, onCheckedChange = { yearly = it })
                        Text(stringResource(R.string.dates_every_year))
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = (together || title.isNotBlank()) && !titleTooLong,
                onClick = {
                    onSave(
                        ImportantDateEdit(
                            kind = if (together) ImportantDateKind.TOGETHER else (initial?.kind ?: activeKind),
                            title = title,
                            date = date,
                            yearly = yearly,
                        ),
                    )
                },
            ) { Text(stringResource(R.string.common_save)) }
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
