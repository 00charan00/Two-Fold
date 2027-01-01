package com.twofold.app.feature.bucket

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField
import java.time.Instant
import java.time.ZoneOffset

/** Marks the "New category…" entry in the category menu (it is not a real category). */
private object NewCategoryOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BucketEditScreen(
    onClose: () -> Unit,
    viewModel: BucketEditViewModel = hiltViewModel(),
) {
    val form by viewModel.state.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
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
                        stringResource(if (form.isNew) R.string.bucket_new else R.string.bucket_edit),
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
            val kinds = listOf(BucketKind.BUCKET to R.string.kind_bucket, BucketKind.WISH to R.string.kind_wish)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                kinds.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = form.kind == value,
                        onClick = { viewModel.onKindChange(value) },
                        shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                    ) { com.twofold.app.ui.components.SegmentLabel(label) }
                }
            }

            OutlinedTextField(
                value = form.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text(stringResource(R.string.reminder_field_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.description,
                onValueChange = viewModel::onDescriptionChange,
                label = { Text(stringResource(R.string.bucket_field_description)) },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            if (form.isNew) {
                val scopes = listOf(ItemScope.SHARED to R.string.scope_shared, ItemScope.PERSONAL to R.string.scope_mine)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    scopes.forEachIndexed { index, (value, label) ->
                        SegmentedButton(
                            selected = form.scope == value,
                            onClick = { viewModel.onScopeChange(value) },
                            shape = SegmentedButtonDefaults.itemShape(index, scopes.size),
                        ) { com.twofold.app.ui.components.SegmentLabel(label) }
                    }
                }
                Text(
                    text = stringResource(if (form.scope == ItemScope.SHARED) R.string.bucket_scope_shared_hint else R.string.bucket_scope_mine_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Category: any existing one (built-in or already used by either partner), or a brand-new name.
            val options: List<Any> = categories + NewCategoryOption
            DropdownField(
                label = stringResource(R.string.bucket_field_category),
                value = if (form.customMode) stringResource(R.string.bucket_category_new) else categoryLabel(form.category),
                options = options,
                optionLabel = { option ->
                    if (option is BucketCategory) categoryLabel(option) else stringResource(R.string.bucket_category_new)
                },
                onSelect = { option ->
                    if (option is BucketCategory) viewModel.onCategoryChosen(option) else viewModel.onNewCategory()
                },
            )
            if (form.customMode) {
                OutlinedTextField(
                    value = form.customText,
                    onValueChange = viewModel::onCustomTextChange,
                    label = { Text(stringResource(R.string.bucket_field_category_name)) },
                    supportingText = { Text(stringResource(R.string.bucket_category_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val priorities = BucketPriority.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                priorities.forEachIndexed { index, value ->
                    SegmentedButton(
                        selected = form.priority == value,
                        onClick = { viewModel.onPriorityChange(value) },
                        shape = SegmentedButtonDefaults.itemShape(index, priorities.size),
                    ) { Text(priorityLabel(value)) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ClickableField(
                    label = stringResource(R.string.bucket_field_target),
                    value = form.targetDate?.formatTarget() ?: stringResource(R.string.bucket_no_target),
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f),
                )
                if (form.targetDate != null) {
                    IconButton(onClick = { viewModel.onTargetDateChange(null) }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.bucket_clear_target))
                    }
                }
            }

            OutlinedTextField(
                value = form.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.bucket_field_notes)) },
                minLines = 2,
                maxLines = 6,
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
        // The picker works in UTC milliseconds; a plain calendar date is converted both ways with UTC so it never shifts.
        val initial = (form.targetDate ?: java.time.LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        viewModel.onTargetDateChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.common_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.bucket_delete_title)) },
            text = { Text(stringResource(R.string.bucket_delete_body)) },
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
