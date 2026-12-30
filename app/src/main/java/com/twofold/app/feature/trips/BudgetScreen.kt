package com.twofold.app.feature.trips

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.BudgetStatus
import com.twofold.app.domain.model.Expense
import com.twofold.app.domain.model.ExpenseLogic
import com.twofold.app.domain.model.ExpenseSplit
import com.twofold.app.domain.model.Money

/** The words for an error message, resolved when it arrives. */
private fun messageText(context: Context, @StringRes messageRes: Int): String = context.getString(messageRes)

/** A trip's budget progress, who owes whom, and its expenses. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    onBack: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenExpense: (expenseId: String) -> Unit,
    viewModel: BudgetViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showBudgetDialog by rememberSaveable { mutableStateOf(false) }

    // The trip was deleted (by your partner, or from its edit screen): there is nothing left to show.
    LaunchedEffect(state.missing) { if (state.missing) onBack() }

    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.budget_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddExpense) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.budget_add_expense))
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
            item(key = "summary") {
                SummaryCard(state.status, state.currency, onSetBudget = { showBudgetDialog = true })
            }
            if (state.partnerName != null) {
                item(key = "balance") {
                    BalanceCard(state.balanceMinor, state.partnerName.orEmpty(), state.currency)
                }
            }
            if (state.breakdown.isNotEmpty()) {
                item(key = "breakdown") { BreakdownCard(state.breakdown, state.currency) }
            }
            if (state.expenses.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.budget_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 8.dp),
                    )
                }
            }
            items(state.expenses, key = { it.id }) { expense ->
                ExpenseRow(
                    expense = expense,
                    currency = state.currency,
                    paidByText = if (expense.paidBy == state.myUid) {
                        stringResource(R.string.expense_paid_by_you)
                    } else {
                        stringResource(
                            R.string.expense_paid_by,
                            state.names[expense.paidBy] ?: stringResource(R.string.budget_partner_fallback),
                        )
                    },
                    onClick = { onOpenExpense(expense.id) },
                )
            }
        }
    }

    if (showBudgetDialog) {
        BudgetDialog(
            currency = state.currency,
            currencyLocked = state.currencyLocked,
            budgetMinor = state.status.budgetMinor,
            onSave = { currency, minor ->
                viewModel.saveBudget(currency, minor)
                showBudgetDialog = false
            },
            onDismiss = { showBudgetDialog = false },
        )
    }
}

@Composable
private fun SummaryCard(status: BudgetStatus, currency: String, onSetBudget: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.budget_spent, moneyText(status.spentMinor, currency)),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            val budget = status.budgetMinor
            if (budget == null) {
                Text(
                    text = stringResource(R.string.budget_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            } else {
                Text(
                    text = stringResource(R.string.budget_of, moneyText(budget, currency)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                LinearProgressIndicator(
                    progress = { (status.percent / 100f).coerceIn(0f, 1f) },
                    color = if (status.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                )
                val remaining = status.remainingMinor ?: 0L
                Text(
                    text = if (status.isOver) {
                        stringResource(R.string.budget_over, moneyText(-remaining, currency))
                    } else {
                        stringResource(R.string.budget_left, moneyText(remaining, currency))
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (status.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            TextButton(onClick = onSetBudget) {
                Text(stringResource(if (budget == null) R.string.budget_set else R.string.budget_change))
            }
        }
    }
}

/** "Where the money went": each category with its amount, its share of the total and a bar. */
@Composable
private fun BreakdownCard(breakdown: List<ExpenseLogic.CategoryShare>, currency: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.budget_breakdown_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            breakdown.forEach { share ->
                val label = categoryLabel(share.category)
                val summary = stringResource(R.string.budget_breakdown_line, label, moneyText(share.amountMinor, currency), share.percent)
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = summary },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.budget_breakdown_amount, moneyText(share.amountMinor, currency), share.percent),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    LinearProgressIndicator(progress = { share.percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun BalanceCard(balanceMinor: Long, partnerName: String, currency: String) {
    val text = when {
        balanceMinor > 0 -> stringResource(R.string.budget_balance_owes_you, partnerName, moneyText(balanceMinor, currency))
        balanceMinor < 0 -> stringResource(R.string.budget_balance_you_owe, partnerName, moneyText(-balanceMinor, currency))
        else -> stringResource(R.string.budget_balance_square)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = text, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.budget_balance_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ExpenseRow(expense: Expense, currency: String, paidByText: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = expense.title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(R.string.expense_meta, categoryLabel(expense.category), expense.date.formatTripDate()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.expense_meta,
                        paidByText,
                        stringResource(if (expense.split == ExpenseSplit.EQUAL) R.string.expense_split_equal else R.string.expense_split_none),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (expense.notes.isNotBlank()) {
                    Text(
                        text = expense.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = moneyText(expense.amountMinor, currency),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.End,
            )
            if (expense.pendingSync) {
                Icon(
                    Icons.Rounded.CloudUpload,
                    contentDescription = stringResource(R.string.reminders_waiting_to_sync),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun BudgetDialog(
    currency: String,
    currencyLocked: Boolean,
    budgetMinor: Long?,
    onSave: (currency: String, budgetMinor: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var code by rememberSaveable { mutableStateOf(currency) }
    var amountText by rememberSaveable { mutableStateOf(budgetMinor?.let { Money.toEditText(it, currency) }.orEmpty()) }

    val currencyOk = Money.isKnownCurrency(code)
    // A blank amount means "no budget". The amount is read with the decimals of the currency being chosen.
    var amountError: Int? = null
    var parsed: Long? = null
    if (currencyOk && amountText.isNotBlank()) {
        val minor = Money.parse(amountText, Money.fractionDigits(code))
        when {
            minor == null -> amountError = R.string.budget_err_amount
            minor <= 0 -> amountError = R.string.budget_err_amount_zero
            minor > Money.MAX_MINOR -> amountError = R.string.budget_err_amount_big
            else -> parsed = minor
        }
    }
    val canSave = currencyOk && amountError == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.budget_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().filter { c -> c in 'A'..'Z' }.take(3) },
                    label = { Text(stringResource(R.string.budget_field_currency)) },
                    enabled = !currencyLocked,
                    isError = code.length == 3 && !currencyOk,
                    supportingText = {
                        Text(
                            stringResource(
                                when {
                                    currencyLocked -> R.string.budget_currency_locked
                                    code.length == 3 && !currencyOk -> R.string.budget_err_currency
                                    else -> R.string.budget_currency_hint
                                },
                            ),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(stringResource(R.string.budget_field_amount)) },
                    isError = amountError != null,
                    supportingText = { Text(stringResource(amountError ?: R.string.budget_amount_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(code, parsed) }, enabled = canSave) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
