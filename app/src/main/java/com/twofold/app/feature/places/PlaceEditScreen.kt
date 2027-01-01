package com.twofold.app.feature.places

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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.ui.components.CategoryDropdown
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.feature.trips.formatTripDate
import com.twofold.app.ui.components.ClickableField
import com.twofold.app.ui.components.DropdownField
import java.time.LocalDate

/** Which date the picker is currently editing. */
private enum class DateTarget { PLANNED, VISITED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceEditScreen(
    onClose: () -> Unit,
    viewModel: PlaceEditViewModel = hiltViewModel(),
) {
    val form by viewModel.state.collectAsStateWithLifecycle()
    var pickerTarget by rememberSaveable { mutableStateOf<DateTarget?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(form.finished) { if (form.finished) onClose() }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Text(
                        stringResource(if (form.isNew) R.string.place_new else R.string.place_edit),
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
                    text = stringResource(if (form.scope == ItemScope.SHARED) R.string.place_scope_shared_hint else R.string.place_scope_mine_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = form.name,
                onValueChange = viewModel::onNameChange,
                label = { Text(stringResource(R.string.place_field_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            CategoryDropdown(
                label = stringResource(R.string.place_field_category),
                selected = form.category,
                customText = form.customCategory,
                options = PlaceCategory.entries,
                optionLabel = { stringResource(it.labelRes()) },
                customValue = PlaceCategory.OTHER,
                onChange = viewModel::onCategoryChange,
            )
            OutlinedTextField(
                value = form.area,
                onValueChange = viewModel::onAreaChange,
                label = { Text(stringResource(R.string.place_field_area)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.address,
                onValueChange = viewModel::onAddressChange,
                label = { Text(stringResource(R.string.place_field_address)) },
                minLines = 1,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.mapLink,
                onValueChange = viewModel::onMapLinkChange,
                label = { Text(stringResource(R.string.place_field_map_link)) },
                supportingText = { Text(stringResource(R.string.place_map_link_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                minLines = 1,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            val statuses = PlaceStatus.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                statuses.forEachIndexed { index, status ->
                    SegmentedButton(
                        selected = form.status == status,
                        onClick = { viewModel.onStatusChange(status) },
                        shape = SegmentedButtonDefaults.itemShape(index, statuses.size),
                    ) { Text(stringResource(status.labelRes())) }
                }
            }

            if (form.status == PlaceStatus.WANT) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ClickableField(
                        label = stringResource(R.string.place_field_planned_on),
                        value = form.plannedOn?.formatTripDate().orEmpty(),
                        onClick = { pickerTarget = DateTarget.PLANNED },
                        modifier = Modifier.weight(1f),
                    )
                    if (form.plannedOn != null) {
                        TextButton(onClick = { viewModel.onPlannedOnChange(null) }) {
                            Text(stringResource(R.string.place_planned_clear))
                        }
                    }
                }
            } else {
                ClickableField(
                    label = stringResource(R.string.place_field_visited_on),
                    value = form.visitedOn?.formatTripDate().orEmpty(),
                    onClick = { pickerTarget = DateTarget.VISITED },
                )
                RatingPicker(rating = form.rating, onTap = viewModel::onRatingTap)
            }

            FavouriteRow(checked = form.favourite, onChange = viewModel::onFavouriteChange)

            OutlinedTextField(
                value = form.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.place_field_notes)) },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.place_hint_privacy),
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

    pickerTarget?.let { target ->
        val current = if (target == DateTarget.PLANNED) form.plannedOn else form.visitedOn
        TripDatePickerDialog(
            initial = current ?: LocalDate.now(),
            onPick = { date ->
                if (target == DateTarget.PLANNED) viewModel.onPlannedOnChange(date) else viewModel.onVisitedOnChange(date)
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.place_delete_title)) },
            text = { Text(stringResource(R.string.place_delete_body)) },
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

@Composable
private fun FavouriteRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.place_field_favourite), style = MaterialTheme.typography.bodyLarge)
        // The whole row is the toggle target (one clear control for screen readers), so the switch itself is not separate.
        Switch(checked = checked, onCheckedChange = null)
    }
}
