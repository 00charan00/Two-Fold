package com.twofold.app.feature.subscriptions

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.BillingFrequency
import com.twofold.app.domain.model.BillingInterval
import com.twofold.app.domain.model.IntervalUnit
import com.twofold.app.domain.model.SubscriptionCategory
import com.twofold.app.domain.model.SubscriptionLogic
import com.twofold.app.domain.model.SubscriptionStatus
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionEditScreen(
    onClose: () -> Unit,
    viewModel: SubscriptionEditViewModel = hiltViewModel(),
) {
    val form by viewModel.state.collectAsStateWithLifecycle()
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(form.finished) { if (form.finished) onClose() }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Text(
                        stringResource(if (form.isNew) R.string.subs_new else R.string.subs_edit),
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
                label = { Text(stringResource(R.string.subs_field_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = form.amountText,
                    onValueChange = viewModel::onAmountChange,
                    label = { Text(stringResource(R.string.subs_field_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(2f),
                )
                OutlinedTextField(
                    value = form.currency,
                    onValueChange = viewModel::onCurrencyChange,
                    label = { Text(stringResource(R.string.subs_field_currency)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            DropdownField(
                label = stringResource(R.string.subs_field_frequency),
                value = stringResource(form.frequency.labelRes()),
                options = BillingFrequency.entries.toList(),
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = viewModel::onFrequencyChange,
            )
            if (form.frequency == BillingFrequency.CUSTOM) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = form.customEveryText,
                        onValueChange = viewModel::onCustomEveryChange,
                        label = { Text(stringResource(R.string.subs_field_every)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    DropdownField(
                        label = stringResource(R.string.subs_field_unit),
                        value = stringResource(form.customUnit.labelRes()),
                        options = IntervalUnit.entries.toList(),
                        optionLabel = { stringResource(it.labelRes()) },
                        onSelect = viewModel::onCustomUnitChange,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // What the amount works out to per month and per year, shown apart from the amount that is actually paid.
            val minor = form.amountMinor
            if (minor != null && minor > 0) {
                val interval = SubscriptionLogic.interval(
                    form.frequency,
                    form.customEveryText.toIntOrNull() ?: 1,
                    form.customUnit,
                )
                if (isValidInterval(form.frequency, interval)) {
                    val currency = form.currency.trim().uppercase()
                    Text(
                        text = stringResource(
                            R.string.subs_calculated_hint,
                            moneyText(SubscriptionLogic.monthlyMinor(minor, interval), currency),
                            moneyText(SubscriptionLogic.yearlyMinor(minor, interval), currency),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ClickableField(
                label = stringResource(R.string.subs_field_next),
                value = form.nextBilling.formatSubscriptionDate(),
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth(),
            )
            DropdownField(
                label = stringResource(R.string.subs_field_category),
                value = stringResource(form.category.labelRes()),
                options = SubscriptionCategory.entries.toList(),
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = viewModel::onCategoryChange,
            )

            Text(stringResource(R.string.subs_field_paid_by), style = MaterialTheme.typography.labelLarge)
            val payers = listOfNotNull(
                form.myUid to stringResource(R.string.expense_you),
                form.partnerUid?.let { it to (form.partnerName ?: stringResource(R.string.budget_partner_fallback)) },
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                payers.forEachIndexed { index, (uid, name) ->
                    SegmentedButton(
                        selected = form.paidBy == uid,
                        onClick = { viewModel.onPaidByChange(uid) },
                        shape = SegmentedButtonDefaults.itemShape(index, payers.size),
                    ) { Text(name) }
                }
            }

            DropdownField(
                label = stringResource(R.string.subs_field_status),
                value = stringResource(form.status.labelRes()),
                options = SubscriptionStatus.entries.toList(),
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = viewModel::onStatusChange,
            )
            OutlinedTextField(
                value = form.paymentMethod,
                onValueChange = viewModel::onPaymentChange,
                label = { Text(stringResource(R.string.subs_field_payment)) },
                supportingText = { Text(stringResource(R.string.subs_payment_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.subs_field_notes)) },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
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

    if (showDatePicker) {
        TripDatePickerDialog(
            initial = form.nextBilling,
            onPick = {
                viewModel.onNextBillingChange(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.subs_delete_title)) },
            text = { Text(stringResource(R.string.subs_delete_body)) },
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

/** A custom interval must be 1 to 365 before a calculated equivalent makes sense. */
private fun isValidInterval(frequency: BillingFrequency, interval: BillingInterval): Boolean =
    frequency != BillingFrequency.CUSTOM || interval.count in 1..365
