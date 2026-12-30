package com.twofold.app.feature.office

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.OfficeReminderSettings
import com.twofold.app.feature.reminders.ReminderPermissionsCard
import java.time.LocalTime

/**
 * The two optional office notifications: which are on, and the morning time. Changes apply immediately (there is
 * nothing to "save"), and the system-permission guidance from the Reminders screen appears here too when it is needed.
 */
@Composable
internal fun OfficeNotificationsDialog(
    settings: OfficeReminderSettings,
    onLeaveReminders: (Boolean) -> Unit,
    onMorningReminder: (Boolean) -> Unit,
    onMorningTime: (LocalTime) -> Unit,
    onHolidayReminders: (Boolean) -> Unit,
    onScheduleChangeAlerts: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    val minute = settings.morningMinuteOfDay
    val time = LocalTime.of(minute / 60, minute % 60)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.office_notifications_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.office_notifications_hint), style = MaterialTheme.typography.bodySmall)
                if (settings.anyEnabled) ReminderPermissionsCard()
                SwitchRow(
                    title = stringResource(R.string.office_notif_leave_switch),
                    hint = stringResource(R.string.office_notif_leave_switch_hint),
                    checked = settings.leaveReminders,
                    onChange = onLeaveReminders,
                )
                SwitchRow(
                    title = stringResource(R.string.office_notif_holiday_switch),
                    hint = stringResource(R.string.office_notif_holiday_switch_hint),
                    checked = settings.holidayReminders,
                    onChange = onHolidayReminders,
                )
                SwitchRow(
                    title = stringResource(R.string.office_notif_changes_switch),
                    hint = stringResource(R.string.office_notif_changes_switch_hint),
                    checked = settings.scheduleChangeAlerts,
                    onChange = onScheduleChangeAlerts,
                )
                SwitchRow(
                    title = stringResource(R.string.office_notif_morning_switch),
                    hint = stringResource(R.string.office_notif_morning_switch_hint),
                    checked = settings.morningReminder,
                    onChange = onMorningReminder,
                )
                if (settings.morningReminder) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.office_notif_morning_time, formatClock(time)),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { pickingTime = true }) { Text(stringResource(R.string.office_notif_morning_time_change)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.office_notif_done)) } },
    )

    if (pickingTime) {
        MorningTimeDialog(
            initial = time,
            onPick = {
                pickingTime = false
                onMorningTime(it)
            },
            onDismiss = { pickingTime = false },
        )
    }
}

@Composable
private fun SwitchRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // The whole row is the toggle target (one clear control for screen readers), so the switch itself is not separate.
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.padding(start = 4.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MorningTimeDialog(initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun formatClock(time: LocalTime): String {
    val context = LocalContext.current
    val millis = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, time.hour)
        set(java.util.Calendar.MINUTE, time.minute)
    }.timeInMillis
    return DateFormat.getTimeFormat(context).format(java.util.Date(millis))
}
