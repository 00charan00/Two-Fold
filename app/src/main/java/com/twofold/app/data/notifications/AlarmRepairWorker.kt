package com.twofold.app.data.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.twofold.app.data.local.ReminderDao
import com.twofold.app.data.reminders.toDomain
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/**
 * A safety net for the reminder alarms. Reminders, the office notes, renewal reminders and special-day reminders all
 * ride on exact alarms, and some phone makers' battery savers quietly drop alarms of apps that were not opened for a
 * while. About twice a day this job re-plans every alarm from the local database (the same work the app does after a
 * restart or a time-zone change), so a dropped alarm is back within hours instead of staying lost until the app is
 * next opened. Alarms stay the thing that fires at the exact minute; WorkManager only repairs them (it cannot be
 * exact, which is why it is not used to show the reminders themselves).
 */
class AlarmRepairWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun reminderDao(): ReminderDao
        fun reminderScheduler(): AlarmReminderScheduler
        fun officeScheduler(): OfficeAlarmScheduler
        fun renewalScheduler(): RenewalAlarmScheduler
        fun dateScheduler(): DateAlarmScheduler
        fun healthScheduler(): HealthAlarmScheduler
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java)
        var failed = false
        // One failing scheduler must not stop the others from being repaired.
        failed = !attempt("reminders") { deps.reminderScheduler().sync(deps.reminderDao().getEverything().map { it.toDomain() }) } || failed
        failed = !attempt("office") { deps.officeScheduler().sync() } || failed
        failed = !attempt("renewals") { deps.renewalScheduler().sync() } || failed
        failed = !attempt("special days") { deps.dateScheduler().sync() } || failed
        failed = !attempt("health") { deps.healthScheduler().sync() } || failed
        return if (failed) Result.retry() else Result.success()
    }

    private suspend fun attempt(name: String, block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: Exception) {
        Log.e(TAG, "Could not repair the $name alarms", e)
        false
    }

    companion object {
        private const val TAG = "AlarmRepairWorker"
        private const val UNIQUE_NAME = "alarm-repair"
        private const val EVERY_HOURS = 12L

        /** Queues the repeating job. Safe to call on every start: an existing schedule is kept, not duplicated. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AlarmRepairWorker>(EVERY_HOURS, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
