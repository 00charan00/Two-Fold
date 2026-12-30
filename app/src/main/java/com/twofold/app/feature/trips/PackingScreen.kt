package com.twofold.app.feature.trips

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.size
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.PackingItem
import com.twofold.app.domain.model.PackingTemplate
import com.twofold.app.domain.model.PackingValidation
import com.twofold.app.domain.model.TemplateValidation
import com.twofold.app.domain.model.TemplateValidationError

/** A trip's packing checklist, with templates: add from one, or save this list as one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackingScreen(
    onBack: () -> Unit,
    viewModel: PackingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var showTemplates by rememberSaveable { mutableStateOf(false) }
    var showSaveTemplate by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PackingItem?>(null) }

    // The trip was deleted (by your partner, or from its edit screen): there is nothing left to show.
    LaunchedEffect(state.missing) { if (state.missing) onBack() }

    // Tell the user what a template action (or a failure) did.
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it.text(context)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.packing_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.packing_menu))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.packing_from_template)) },
                                onClick = {
                                    menuOpen = false
                                    showTemplates = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.packing_save_template)) },
                                onClick = {
                                    menuOpen = false
                                    showSaveTemplate = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item(key = "add") {
                AddRow(
                    text = state.draft,
                    errorRes = state.draftErrorRes,
                    onChange = viewModel::onDraftChange,
                    onAdd = viewModel::addDraft,
                )
            }
            if (state.progress.total > 0) {
                item(key = "progress") { ProgressCard(state) }
            }
            if (state.items.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.packing_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            }
            items(state.items, key = { it.id }) { item ->
                PackingRow(
                    item = item,
                    onToggle = { viewModel.setPacked(item, !item.packed) },
                    onClick = { editing = item },
                )
            }
        }
    }

    editing?.let { item ->
        EditItemDialog(
            item = item,
            onSave = { name ->
                viewModel.rename(item, name)
                editing = null
            },
            onDelete = {
                viewModel.delete(item)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }

    if (showTemplates) {
        TemplatePickerDialog(
            templates = state.templates,
            onPick = {
                viewModel.applyTemplate(it)
                showTemplates = false
            },
            onDelete = viewModel::deleteTemplate,
            onDismiss = { showTemplates = false },
        )
    }

    if (showSaveTemplate) {
        SaveTemplateDialog(
            itemNames = state.items.map { it.name },
            onSave = { name ->
                viewModel.saveAsTemplate(name)
                showSaveTemplate = false
            },
            onDismiss = { showSaveTemplate = false },
        )
    }
}

/** The words for a message. Resolved when the message arrives, because they depend on its numbers and names. */
private fun PackingMessage.text(context: Context): String = when (this) {
    is PackingMessage.FromTemplate -> when {
        added == 0 -> context.getString(R.string.packing_msg_nothing_new, templateName)
        skipped == 0 -> context.getString(R.string.packing_msg_added, added, templateName)
        else -> context.getString(R.string.packing_msg_added_skipped, added, templateName, skipped)
    }
    is PackingMessage.SavedTemplate -> context.getString(R.string.packing_msg_saved, name)
    is PackingMessage.Failed -> context.getString(messageRes)
}

@Composable
private fun AddRow(text: String, errorRes: Int?, onChange: (String) -> Unit, onAdd: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.packing_add_hint)) },
            isError = errorRes != null,
            supportingText = errorRes?.let { { Text(stringResource(it)) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onAdd, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.packing_add))
        }
    }
}

@Composable
private fun ProgressCard(state: PackingUiState) {
    val progress = state.progress
    val summary = stringResource(R.string.packing_progress, progress.packed, progress.total, progress.percent)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { contentDescription = summary },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (progress.isComplete) stringResource(R.string.packing_all_packed) else summary,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            LinearProgressIndicator(progress = { progress.percent / 100f }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PackingRow(item: PackingItem, onToggle: () -> Unit, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = item.packed,
            onCheckedChange = { onToggle() },
            modifier = Modifier.semantics { contentDescription = item.name },
        )
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (item.packed) TextDecoration.LineThrough else null,
            color = if (item.packed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        if (item.pendingSync) {
            Icon(
                Icons.Rounded.CloudUpload,
                contentDescription = stringResource(R.string.reminders_waiting_to_sync),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp).size(18.dp),
            )
        }
    }
}

@Composable
private fun EditItemDialog(item: PackingItem, onSave: (String) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(item.id) { mutableStateOf(item.name) }
    val error = PackingValidation.validateName(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.packing_edit_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.packing_item_name)) },
                isError = error != null,
                supportingText = error?.let { { Text(stringResource(it.messageRes())) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = error == null) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
            }
        },
    )
}

@Composable
private fun TemplatePickerDialog(
    templates: List<PackingTemplate>,
    onPick: (PackingTemplate) -> Unit,
    onDelete: (PackingTemplate) -> Unit,
    onDismiss: () -> Unit,
) {
    var toDelete by remember { mutableStateOf<PackingTemplate?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.packing_from_template)) },
        text = {
            if (templates.isEmpty()) {
                Text(stringResource(R.string.packing_templates_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn {
                    items(templates, key = { it.id }) { template ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onPick(template) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(template.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.packing_template_items, template.items.size, template.items.size,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { toDelete = template }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.packing_template_delete_cd, template.name),
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )

    toDelete?.let { template ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.packing_template_delete_title)) },
            text = { Text(stringResource(R.string.packing_template_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(template)
                    toDelete = null
                }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun SaveTemplateDialog(itemNames: List<String>, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val error = TemplateValidation.validate(name, itemNames)
    // Don't scold about an empty name before the user has typed anything; do explain a list that cannot be saved.
    val shownError = if (name.isBlank() && error == TemplateValidationError.NameEmpty) null else error
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.packing_save_template_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.packing_save_template_name)) },
                    isError = shownError != null,
                    supportingText = shownError?.let { { Text(stringResource(it.messageRes())) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.packing_save_template_hint, itemNames.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name) }, enabled = error == null) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
