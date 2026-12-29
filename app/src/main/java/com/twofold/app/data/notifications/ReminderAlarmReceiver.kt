package com.twofold.app.data.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.twofold.app.data.local.ReminderDao
import com.twofold.app.data.reminders.toDomain
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Fired by the alarm for one reminder: shows its notification, then re-arms (the next occurrence, if repeating). */
@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var dao: ReminderDao
    @Inject lateinit var notifier: ReminderNotifier
    @Inject lateinit var scheduler: AlarmReminderScheduler
    @Inject lateinit var store: NotifiedStore

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val id = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val trigger = intent.getLongExtra(EXTRA_TRIGGER_MS, NO_TRIGGER).takeIf { it != NO_TRIGGER }?.let(Instant::ofEpochMilli)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val reminder = dao.get(id)?.toDomain()
                if (reminder != null && !reminder.completed) {
                    notifier.post(reminder)
                    // Remember what we notified for, so a later re-sync does not show it a second time.
                    store.markNotified(id, trigger ?: reminder.dueAt)
                }
                scheduler.sync(dao.getEverything().map { it.toDomain() })
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle reminder alarm", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.twofold.app.action.REMINDER_FIRE"
        const val EXTRA_REMINDER_ID = "reminderId"
        const val EXTRA_TRIGGER_MS = "triggerMs"
        private const val NO_TRIGGER = -1L
        private const val TAG = "ReminderAlarm"
    }
}
