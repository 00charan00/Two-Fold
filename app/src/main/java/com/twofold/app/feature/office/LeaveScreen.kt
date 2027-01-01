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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveAllowance
import com.twofold.app.domain.model.LeaveAllowanceEdit
import com.twofold.app.domain.model.LeaveAmount
import com.twofold.app.domain.model.LeaveBalance
import com.twofold.app.domain.model.LeaveBalances
import com.twofold.app.domain.model.LeaveEdit
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.LeavePart
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeValidation
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.feature.trips.formatTripDate
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField
import com.twofold.app.ui.components.OutlinedTextField
import java.time.Instant
import java.time.LocalDate
import java.time.Month

/** "1 day" for exactly one day, otherwise "12.5 days" (amounts are hundredths of a day). */
@Composable
internal fun daysText(units: Int): String = stringResource(
    if (units == 100) R.string.office_days_one else R.string.office_days_many,
    LeaveAmount.format(units),
)

private fun messageText(context: Context, messageRes: Int): String = context.getString(messageRes)

private sealed interface LeaveDialogTarget {
    data object New : LeaveDialogTarget
    data class Existing(val id: String) : LeaveDialogTarget
}

private enum class DateTarget { Start, End }

/**
 * My leave and my partner's, with each person's balance for a year (allowed, used and what is left of every leave type their
 * office has) and a list of the leave taken. Only my own can be changed; both balances are shown to both of us.
 */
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
    var allowanceOpen by rememberSaveable { mutableStateOf(false) }
    var earnedOpen by rememberSaveable { mutableStateOf(false) }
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
        val partnerName = state.partnerName ?: stringResource(R.string.budget_partner_fallback)
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "year") {
                YearSwitcher(
                    year = state.year,
                    canGoBack = state.canGoBack,
                    canGoForward = state.canGoForward,
                    onStep = viewModel::stepYear,
                )
            }
            item(key = "mine") {
                BalanceCard(
                    title = stringResource(R.string.office_leave_balance_mine, state.year),
                    board = state.board,
                    uid = state.myUid,
                    year = state.year,
                    today = state.today,
                    notSetText = stringResource(R.string.office_leave_not_set_mine, state.year),
                    mine = true,
                    onSetAllowance = { allowanceOpen = true },
                    onEarnedMonths = { earnedOpen = true },
                )
            }
            if (state.partnerUid != null) {
                item(key = "partner") {
                    BalanceCard(
                        title = stringResource(R.string.office_leave_balance_partner, partnerName, state.year),
                        board = state.board,
                        uid = state.partnerUid,
                        year = state.year,
                        today = state.today,
                        notSetText = stringResource(R.string.office_leave_not_set_partner, partnerName, state.year),
                        mine = false,
                        onSetAllowance = {},
                        onEarnedMonths = {},
                    )
                }
            }
            item(key = "hint") {
                Text(
                    stringResource(R.string.office_leave_used_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
                    owner = if (mine) stringResource(R.string.office_you) else partnerName,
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
                board = state.board,
                myUid = state.myUid,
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

    val startingPoint = LeaveAllowanceEdit.startingPoint(
        existing = state.board.allowanceOf(state.myUid, state.year),
        previous = state.board.previousAllowance(state.myUid, state.year),
    )
    if (allowanceOpen) {
        AllowanceDialog(
            year = state.year,
            start = startingPoint,
            onSave = { edit -> viewModel.saveAllowance(state.year, edit) { allowanceOpen = false } },
            onDismiss = { allowanceOpen = false },
        )
    }
    if (earnedOpen) {
        EarnedMonthsDialog(
            year = state.year,
            months = startingPoint.earnedByMonth,
            today = state.today,
            onSave = { months ->
                viewModel.saveAllowance(state.year, startingPoint.copy(earnedByMonth = months)) { earnedOpen = false }
            },
            onDismiss = { earnedOpen = false },
        )
    }
}

@Composable
private fun YearSwitcher(year: Int, canGoBack: Boolean, canGoForward: Boolean, onStep: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = { onStep(-1) }, enabled = canGoBack) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(R.string.office_leave_year_prev))
        }
        Text(year.toString(), style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = { onStep(1) }, enabled = canGoForward) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(R.string.office_leave_year_next))
        }
    }
}

/** One person's balances for a year. [mine] adds the buttons to change the leave days; the partner's card is read-only. */
@Composable
private fun BalanceCard(
    title: String,
    board: OfficeBoard,
    uid: String?,
    year: Int,
    today: LocalDate,
    notSetText: String,
    mine: Boolean,
    onSetAllowance: () -> Unit,
    onEarnedMonths: () -> Unit,
) {
    val allowance = board.allowanceOf(uid, year)
    val balances = board.balancesOf(uid, year)
    val used = board.leaveUsed(uid, year)
    val locale = LocalConfiguration.current.locales[0]
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            if (allowance == null) {
                Text(notSetText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                if (mine) {
                    OutlinedButton(onClick = onSetAllowance) { Text(stringResource(R.string.office_leave_set_mine, year)) }
                }
            } else {
                if (balances.isEmpty()) {
                    Text(stringResource(R.string.office_leave_none_on), style = MaterialTheme.typography.bodyMedium)
                }
                balances.forEach { BalanceRow(it) }
                val other = used[LeaveKind.OTHER] ?: 0
                if (other > 0) {
                    Text(
                        stringResource(R.string.office_leave_other_used, daysText(other)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                if (mine) {
                    EarnedReminder(allowance, year, today, locale, onEarnedMonths)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onSetAllowance) { Text(stringResource(R.string.office_leave_edit_mine)) }
                        if (allowance.isEnabled(LeaveKind.EARNED)) {
                            OutlinedButton(onClick = onEarnedMonths) { Text(stringResource(R.string.office_leave_earned_months)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceRow(balance: LeaveBalance) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(balance.kind.labelRes()),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                stringResource(
                    if (balance.kind == LeaveKind.EARNED) R.string.office_leave_balance_line_earned else R.string.office_leave_balance_line,
                    LeaveAmount.format(balance.allowed),
                    LeaveAmount.format(balance.used),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        // The balance goes red (and says "over") when more has been taken than was allowed.
        Text(
            text = if (balance.isOver) {
                stringResource(R.string.office_leave_over, LeaveAmount.format(-balance.left))
            } else {
                stringResource(R.string.office_leave_left, LeaveAmount.format(balance.left))
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (balance.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/** While Earned is on: a gentle line when last month's Earned leave has not been entered yet (it is still 0). */
@Composable
private fun EarnedReminder(allowance: LeaveAllowance, year: Int, today: LocalDate, locale: java.util.Locale, onEnter: () -> Unit) {
    if (!allowance.isEnabled(LeaveKind.EARNED) || year != today.year) return
    val lastMonth = today.minusMonths(1)
    if (lastMonth.year != year || allowance.earnedByMonth[lastMonth.monthValue - 1] != 0) return
    val name = Month.of(lastMonth.monthValue).getDisplayName(java.time.format.TextStyle.FULL, locale)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.office_leave_earned_missing, name),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onEnter) { Text(stringResource(R.string.office_leave_earned_enter)) }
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
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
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
                    if (leave.part == LeavePart.FULL) {
                        pluralStringResource(R.plurals.trip_duration_days, days, days)
                    } else {
                        stringResource(R.string.office_leave_row_half, stringResource(leave.part.labelRes()))
                    },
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
    board: OfficeBoard,
    myUid: String?,
    onSave: (LeaveEdit) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var kindName by rememberSaveable {
        mutableStateOf((initial?.kind ?: board.applicableKinds(myUid, today.year).firstOrNull() ?: LeaveKind.ANNUAL).name)
    }
    var partName by rememberSaveable { mutableStateOf((initial?.part ?: LeavePart.FULL).name) }
    var startText by rememberSaveable { mutableStateOf((initial?.startDate ?: today).toString()) }
    var endText by rememberSaveable { mutableStateOf((initial?.endDate ?: today).toString()) }
    var note by rememberSaveable { mutableStateOf(initial?.note.orEmpty()) }
    var typeName by rememberSaveable { mutableStateOf(initial?.typeName.orEmpty()) }
    var picking by rememberSaveable { mutableStateOf<DateTarget?>(null) }
    val kind = LeaveKind.valueOf(kindName)
    val part = LeavePart.valueOf(partName)
    val half = part != LeavePart.FULL
    val start = LocalDate.parse(startText)
    val end = LocalDate.parse(endText)
    val noteTooLong = note.trim().length > OfficeValidation.MAX_NOTE
    val typeNameTooLong = kind == LeaveKind.OTHER && typeName.trim().length > OfficeValidation.MAX_LEAVE_TYPE_NAME

    // The kinds this person's office has for the year of the leave, plus the current kind when editing older leave.
    val kinds = board.applicableKinds(myUid, start.year).let { base -> if (kind !in base) base + kind else base }
    val preview = Leave(
        id = "preview", uid = myUid.orEmpty(), startDate = start, endDate = end, kind = kind, note = "",
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false, typeName = typeName, part = part,
    )
    val overBalance = board.leaveOverBalance(myUid, preview, initial?.id)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.office_add_leave else R.string.office_edit_leave)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DropdownField(
                    label = stringResource(R.string.office_leave_kind_label),
                    value = leaveTitle(kind, typeName),
                    options = kinds,
                    optionLabel = { leaveTitle(it, if (it == LeaveKind.OTHER) typeName else "") },
                    onSelect = { kindName = it.name },
                )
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.office_leave_half_day), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.office_leave_half_day_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = half,
                        onCheckedChange = { on ->
                            partName = (if (on) LeavePart.FIRST_HALF else LeavePart.FULL).name
                            if (on) endText = startText // a half day is one day
                        },
                    )
                }
                if (half) {
                    val halves = listOf(LeavePart.FIRST_HALF, LeavePart.SECOND_HALF)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        halves.forEachIndexed { index, option ->
                            SegmentedButton(
                                selected = part == option,
                                onClick = { partName = option.name },
                                shape = SegmentedButtonDefaults.itemShape(index, halves.size),
                            ) { Text(stringResource(option.labelRes()), maxLines = 1) }
                        }
                    }
                }
                ClickableField(
                    label = stringResource(if (half) R.string.office_date else R.string.office_from),
                    value = start.formatTripDate(),
                    onClick = { picking = DateTarget.Start },
                )
                if (!half) {
                    ClickableField(label = stringResource(R.string.office_to), value = end.formatTripDate(), onClick = { picking = DateTarget.End })
                }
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
                // A warning only: the leave can still be saved, the balance just goes negative (red).
                if (overBalance > 0) {
                    Text(
                        stringResource(R.string.office_leave_over_balance, daysText(overBalance), stringResource(kind.labelRes())),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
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
                enabled = !noteTooLong && !typeNameTooLong,
                onClick = { onSave(LeaveEdit(start, if (half) start else end, kind, note, typeName, part)) },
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
                    // Moving the start past the end drags the end along, like the trip form does; a half day is one day.
                    if (half || picked.isAfter(end)) endText = picked.toString()
                } else {
                    endText = picked.toString()
                }
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

/** The kinds that keep a yearly balance, with a switch each (which ones this person's office has) and the days allowed. */
@Composable
private fun AllowanceDialog(year: Int, start: LeaveAllowanceEdit, onSave: (LeaveAllowanceEdit) -> Unit, onDismiss: () -> Unit) {
    var enabledNames by rememberSaveable { mutableStateOf(start.enabled.joinToString(",") { it.name }) }
    val enabled = enabledNames.split(',').mapNotNull { name -> LeaveKind.entries.firstOrNull { it.name == name } }.toSet()
    val typed = listOf(LeaveKind.ANNUAL, LeaveKind.CASUAL, LeaveKind.SICK, LeaveKind.BEREAVEMENT).associateWith { kind ->
        rememberSaveable(kind.name) { mutableStateOf(LeaveAmount.format(start.allowed[kind] ?: 0)) }
    }
    // Blank means 0; anything that is not a number like 12 or 7.5 is an error that blocks Save.
    fun amount(text: String): Int? = if (text.isBlank()) 0 else LeaveAmount.parse(text)
    val allValid = typed.all { (kind, state) -> kind !in enabled || amount(state.value) != null }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.office_allow_title, year)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.office_allow_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LeaveAllowance.BALANCE_KINDS.forEach { kind ->
                    val on = kind in enabled
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.office_allow_has, stringResource(kind.labelRes())),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Switch(
                            checked = on,
                            onCheckedChange = { turnedOn ->
                                val next = if (turnedOn) enabled + kind else enabled - kind
                                enabledNames = next.joinToString(",") { it.name }
                            },
                        )
                    }
                    if (on && kind == LeaveKind.EARNED) {
                        Text(
                            stringResource(R.string.office_allow_earned_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (on) {
                        val state = typed.getValue(kind)
                        val bad = amount(state.value) == null
                        OutlinedTextField(
                            value = state.value,
                            onValueChange = { state.value = it },
                            label = { Text(stringResource(R.string.office_allow_days, year)) },
                            isError = bad,
                            supportingText = if (bad) {
                                { Text(stringResource(R.string.office_allow_bad)) }
                            } else {
                                null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = allValid,
                onClick = {
                    val allowed = start.allowed.toMutableMap()
                    typed.forEach { (kind, state) -> if (kind in enabled) allowed[kind] = amount(state.value) ?: 0 }
                    onSave(LeaveAllowanceEdit(enabled, allowed, start.earnedByMonth))
                },
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** The twelve months of Earned leave. A month can be filled in once it has ended (or on its last day); before that it is locked. */
@Composable
private fun EarnedMonthsDialog(year: Int, months: List<Int>, today: LocalDate, onSave: (List<Int>) -> Unit, onDismiss: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val typed = (0 until 12).map { i -> rememberSaveable("earned$i") { mutableStateOf(LeaveAmount.format(months.getOrElse(i) { 0 })) } }
    fun amount(text: String): Int? = if (text.isBlank()) 0 else LeaveAmount.parse(text)
    val parsed = typed.map { amount(it.value) }
    val allValid = parsed.none { it == null }
    val total = parsed.sumOf { it ?: 0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.office_earned_title, year)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.office_earned_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(stringResource(R.string.office_earned_total, daysText(total)), style = MaterialTheme.typography.titleSmall)
                (1..12).forEach { month ->
                    val state = typed[month - 1]
                    val open = LeaveBalances.canEnterEarned(year, month, today)
                    val bad = amount(state.value) == null
                    OutlinedTextField(
                        value = state.value,
                        onValueChange = { state.value = it },
                        label = { Text(Month.of(month).getDisplayName(java.time.format.TextStyle.FULL, locale)) },
                        enabled = open,
                        isError = bad,
                        supportingText = when {
                            !open -> ({ Text(stringResource(R.string.office_earned_not_yet)) })
                            bad -> ({ Text(stringResource(R.string.office_allow_bad)) })
                            else -> null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = allValid, onClick = { onSave(parsed.map { it ?: 0 }) }) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
