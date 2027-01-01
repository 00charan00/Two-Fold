package com.twofold.app.feature.trips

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.PackingCategory
import com.twofold.app.ui.components.DropdownField

/** Edits a packing template: its name, and its items with their categories. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateEditScreen(
    onClose: () -> Unit,
    viewModel: TemplateEditViewModel = hiltViewModel(),
) {
    val form by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(form.finished) { if (form.finished) onClose() }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.template_edit_title), style = MaterialTheme.typography.titleLarge) },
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
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().imePadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "name") {
                OutlinedTextField(
                    value = form.name,
                    onValueChange = viewModel::onNameChange,
                    label = { Text(stringResource(R.string.template_edit_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "hint") {
                Text(
                    text = stringResource(R.string.template_edit_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item(key = "items-title") {
                Text(
                    text = stringResource(R.string.template_edit_items) + " (${form.rows.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
            }
            items(form.rows, key = { it.key }) { row ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = row.name,
                            onValueChange = { viewModel.onRowNameChange(row.key, it) },
                            label = { Text(stringResource(R.string.packing_item_name)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { viewModel.removeRow(row.key) }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.template_edit_remove_cd, row.name),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    DropdownField(
                        label = stringResource(R.string.packing_field_category),
                        value = stringResource(row.category.labelRes()),
                        options = PackingCategory.entries,
                        optionLabel = { stringResource(it.labelRes()) },
                        onSelect = { viewModel.onRowCategoryChange(row.key, it) },
                    )
                    HorizontalDivider()
                }
            }
            item(key = "add") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = form.draft,
                            onValueChange = viewModel::onDraftChange,
                            label = { Text(stringResource(R.string.template_edit_add_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { viewModel.addDraft() }),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::addDraft) {
                            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.template_edit_add))
                        }
                    }
                    DropdownField(
                        label = stringResource(R.string.packing_field_category),
                        value = stringResource(form.draftCategory.labelRes()),
                        options = PackingCategory.entries,
                        optionLabel = { stringResource(it.labelRes()) },
                        onSelect = viewModel::onDraftCategoryChange,
                    )
                }
            }
            form.errorRes?.let { error ->
                item(key = "error") {
                    Text(text = stringResource(error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item(key = "save") {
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
            }
        }
    }
}
