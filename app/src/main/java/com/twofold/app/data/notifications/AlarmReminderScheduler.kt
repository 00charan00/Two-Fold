package com.twofold.app.data.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.twofold.app.domain.AlarmPlan
import com.twofold.app.domain.ReminderQueries
import com.twofold.app.domain.ReminderAlarmPlanner
import com.twofold.app.domain.model.Reminder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the current reminders into device alarms. [sync] is idempotent and cheap, so it is called whenever
 * anything might have changed: data changes, app start, reboot, time or time-zone change, an alarm firing.
 *
 * There is exactly one pending alarm per reminder (its PendingIntent is keyed by the reminder ID and
 * replaced on re-arm), so re-scheduling can never produce duplicate notifications.
 */
@Singleton
class AlarmReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: NotifiedStore,
    private val notifier: ReminderNotifier,
    private val clock: Clock,
) {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    suspend fun sync(all: List<Reminder>) = lock.withLock {
        // The partner's "just me" reminders are in the local database (so they can be seen) but must never ring here.
        // The signed-in uid is read straight from Firebase Auth, which works from the first moment the process runs.
        val reminders = ReminderQueries.alertable(all, FirebaseAuth.getInstance().currentUser?.uid)
        val now = clock.instant()
        val zone = clock.zone
        val armed = mutableSetOf<String>()

        for (reminder in reminders) {
            var plan = ReminderAlarmPlanner.plan(reminder, now, zone, store.lastNotified(reminder.id))
            if (plan is AlarmPlan.FireNow) {
                notifier.post(reminder)
                store.markNotified(reminder.id, plan.trigger)
                plan = ReminderAlarmPlanner.plan(reminder, now, zone, plan.trigger)
            }
            if (plan is AlarmPlan.ArmAt) {
                arm(reminder.id, plan.trigger)
                armed += reminder.id
            }
        }
        (store.armedIds() - armed).forEach(::cancel)
        store.setArmedIds(armed)
        store.prune(reminders.mapTo(HashSet()) { it.id })
    }

    /** True if the device will fire reminders at the exact minute; otherwise they may be delayed a few minutes. */
    fun hasExactAlarmAccess(): Boolean = alarmManager.canScheduleExactAlarms()

    private fun arm(reminderId: String, trigger: Instant) {
        val operation = pendingIntent(reminderId, trigger)
        val at = trigger.toEpochMilli()
        try {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            }
        } catch (e: SecurityException) {
            // Exact-alarm access was revoked between the check and the call: fall back to an inexact alarm.
            Log.w(TAG, "Exact alarm refused; using an inexact one", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    private fun cancel(reminderId: String) {
        alarmManager.cancel(pendingIntent(reminderId, trigger = null))
    }

    private fun pendingIntent(reminderId: String, trigger: Instant?): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setAction(ReminderAlarmReceiver.ACTION_FIRE)
            // The data URI makes the intent unique per reminder; extras are not part of PendingIntent identity.
            .setData(Uri.parse("twofold://reminder/$reminderId"))
            .putExtra(ReminderAlarmReceiver.EXTRA_REMINDER_ID, reminderId)
        if (trigger != null) intent.putExtra(ReminderAlarmReceiver.EXTRA_TRIGGER_MS, trigger.toEpochMilli())
        return PendingIntent.getBroadcast(
            context,
            reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val TAG = "ReminderScheduler"
    }
}
