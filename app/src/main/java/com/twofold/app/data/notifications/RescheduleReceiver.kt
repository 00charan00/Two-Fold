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
import javax.inject.Inject

/**
 * Alarms do not survive a reboot, and the meaning of "9:00" changes with the clock or time zone, so all alarms
 * (reminders and the office alarm) are rebuilt from the local database on: boot, app update, time change and
 * time-zone change.
 *
 * This receiver is exported only so the system can deliver these broadcasts. It ignores every other action and
 * reads nothing from the intent: the worst a forged broadcast can do is trigger a harmless re-sync.
 */
@AndroidEntryPoint
class RescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var dao: ReminderDao
    @Inject lateinit var scheduler: AlarmReminderScheduler
    @Inject lateinit var officeScheduler: OfficeAlarmScheduler
    @Inject lateinit var renewalScheduler: RenewalAlarmScheduler
    @Inject lateinit var dateScheduler: DateAlarmScheduler
    @Inject lateinit var healthScheduler: HealthAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                scheduler.sync(dao.getEverything().map { it.toDomain() })
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reschedule reminders", e)
            }
            try {
                officeScheduler.sync()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reschedule office notifications", e)
            }
            try {
                renewalScheduler.sync()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reschedule renewal reminders", e)
            }
            try {
                dateScheduler.sync()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reschedule special-day reminders", e)
            }
            try {
                healthScheduler.sync()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reschedule health reminders", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "RescheduleReceiver"
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
