package com.twofold.app.feature.watch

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
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.model.WatchType
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.feature.trips.formatTripDate
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchEditScreen(
    onClose: () -> Unit,
    viewModel: WatchEditViewModel = hiltViewModel(),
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
                        stringResource(if (form.isNew) R.string.watch_new else R.string.watch_edit),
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
                    text = stringResource(if (form.scope == ItemScope.SHARED) R.string.watch_scope_shared_hint else R.string.watch_scope_mine_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = form.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text(stringResource(R.string.watch_field_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DropdownField(
                label = stringResource(R.string.watch_field_type),
                value = stringResource(form.type.labelRes()),
                options = WatchType.entries,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = viewModel::onTypeChange,
            )
            OutlinedTextField(
                value = form.genre,
                onValueChange = viewModel::onGenreChange,
                label = { Text(stringResource(R.string.watch_field_genre)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.language,
                onValueChange = viewModel::onLanguageChange,
                label = { Text(stringResource(R.string.watch_field_language)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.platform,
                onValueChange = viewModel::onPlatformChange,
                label = { Text(stringResource(R.string.watch_field_platform)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.year,
                onValueChange = viewModel::onYearChange,
                label = { Text(stringResource(R.string.watch_field_year)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.description,
                onValueChange = viewModel::onDescriptionChange,
                label = { Text(stringResource(R.string.watch_field_description)) },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            DropdownField(
                label = stringResource(R.string.watch_field_status),
                value = stringResource(form.status.labelRes()),
                options = WatchStatus.entries,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = viewModel::onStatusChange,
            )
            if (form.status == WatchStatus.WATCHED) {
                ClickableField(
                    label = stringResource(R.string.watch_field_watched_on),
                    value = form.watchedOn?.formatTripDate().orEmpty(),
                    onClick = { showDatePicker = true },
                )
            }
            if (form.status != WatchStatus.WANT) {
                RatingPicker(rating = form.rating, onTap = viewModel::onRatingTap)
            }

            OutlinedTextField(
                value = form.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.watch_field_notes)) },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.watch_hint_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            initial = form.watchedOn ?: LocalDate.now(),
            onPick = { date ->
                viewModel.onWatchedOnChange(date)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.watch_delete_title)) },
            text = { Text(stringResource(R.string.watch_delete_body)) },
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

@Composable
private fun RatingPicker(rating: Int, onTap: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.place_field_rating), style = MaterialTheme.typography.labelLarge)
        Row {
            for (star in 1..5) {
                IconButton(onClick = { onTap(star) }) {
                    Icon(
                        if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (star == 1) {
                            stringResource(R.string.place_rating_star_one)
                        } else {
                            stringResource(R.string.place_rating_star, star)
                        },
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.place_rating_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
