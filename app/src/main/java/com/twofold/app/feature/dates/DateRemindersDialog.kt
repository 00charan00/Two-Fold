package com.twofold.app.feature.dates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.data.notifications.DateReminderStore
import com.twofold.app.domain.DateReminderSettings
import com.twofold.app.feature.reminders.ReminderPermissionsCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Reads and writes this phone's special-day reminder setting. Changes apply at once; the coordinator re-plans the alarm. */
@HiltViewModel
class DateRemindersViewModel @Inject constructor(
    private val store: DateReminderStore,
) : ViewModel() {
    val settings: StateFlow<DateReminderSettings> = store.settings

    fun setEnabled(enabled: Boolean) = store.updateSettings { it.copy(enabled = enabled) }

    fun setDaysBefore(days: Int) = store.updateSettings { it.copy(daysBefore = days) }
}

/** The switch and "how early" choice for special-day reminders. Nothing to save: each change applies immediately. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DateRemindersDialog(onDismiss: () -> Unit, viewModel: DateRemindersViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dates_reminders_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.dates_reminders_hint), style = MaterialTheme.typography.bodySmall)
                if (settings.enabled) ReminderPermissionsCard()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = settings.enabled, role = Role.Switch, onValueChange = viewModel::setEnabled),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.dates_reminders_switch),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = settings.enabled, onCheckedChange = null, modifier = Modifier.padding(start = 4.dp))
                }
                if (settings.enabled) {
                    Text(stringResource(R.string.dates_reminders_when), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DateReminderSettings.OPTIONS.forEach { days ->
                            FilterChip(
                                selected = settings.daysBefore == days,
                                onClick = { viewModel.setDaysBefore(days) },
                                label = {
                                    Text(
                                        if (days == 0) {
                                            stringResource(R.string.dates_reminders_on_the_day)
                                        } else {
                                            pluralStringResource(R.plurals.dates_reminders_days_before, days, days)
                                        },
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dates_reminders_done)) } },
    )
}
