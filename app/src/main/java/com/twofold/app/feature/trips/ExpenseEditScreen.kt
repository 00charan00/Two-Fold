package com.twofold.app.feature.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.twofold.app.ui.components.OutlinedTextField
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
import com.twofold.app.domain.model.ExpenseCategory
import com.twofold.app.ui.components.CategoryDropdown
import com.twofold.app.domain.model.ExpenseSplit
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseEditScreen(
    onClose: () -> Unit,
    viewModel: ExpenseEditViewModel = hiltViewModel(),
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
                        stringResource(if (form.isNew) R.string.expense_new else R.string.expense_edit),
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
                value = form.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text(stringResource(R.string.expense_field_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.amountText,
                onValueChange = viewModel::onAmountChange,
                label = { Text(stringResource(R.string.expense_field_amount, form.currency)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Who paid: you or your partner.
            val payers = listOfNotNull(
                form.myUid to stringResource(R.string.expense_you),
                form.partnerUid?.let { it to (form.partnerName ?: stringResource(R.string.budget_partner_fallback)) },
            )
            Text(stringResource(R.string.expense_field_paid_by), style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                payers.forEachIndexed { index, (uid, name) ->
                    SegmentedButton(
                        selected = form.paidBy == uid,
                        onClick = { viewModel.onPaidByChange(uid) },
                        shape = SegmentedButtonDefaults.itemShape(index, payers.size),
                    ) { Text(name) }
                }
            }

            Text(stringResource(R.string.expense_field_split), style = MaterialTheme.typography.labelLarge)
            val splits = listOf(ExpenseSplit.EQUAL to R.string.expense_split_equal, ExpenseSplit.NONE to R.string.expense_split_none)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                splits.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = form.split == value,
                        onClick = { viewModel.onSplitChange(value) },
                        shape = SegmentedButtonDefaults.itemShape(index, splits.size),
                    ) { com.twofold.app.ui.components.SegmentLabel(label) }
                }
            }
            Text(
                text = stringResource(
                    if (form.split == ExpenseSplit.EQUAL) R.string.expense_split_hint_equal else R.string.expense_split_hint_none,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            CategoryDropdown(
                label = stringResource(R.string.expense_field_category),
                selected = form.category,
                customText = form.customCategory,
                options = ExpenseCategory.entries.toList(),
                optionLabel = { categoryLabel(it) },
                customValue = ExpenseCategory.OTHER,
                onChange = viewModel::onCategoryChange,
            )
            ClickableField(
                label = stringResource(R.string.expense_field_date),
                value = form.date.formatTripDate(),
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.expense_field_notes)) },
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
            initial = form.date,
            onPick = {
                viewModel.onDateChange(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.expense_delete_title)) },
            text = { Text(stringResource(R.string.expense_delete_body)) },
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
