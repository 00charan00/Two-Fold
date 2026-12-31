package com.twofold.app.data.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.twofold.app.data.local.SubscriptionDao
import com.twofold.app.data.subscriptions.toDomain
import com.twofold.app.domain.RenewalReminderPlanner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the subscriptions into at most ONE device alarm: the next moment a renewal reminder is due. When it fires (or a
 * subscription or the setting changes, or the phone restarts) [sync] shows whatever is due, remembers it, and arms the
 * next alarm. Same idea as [OfficeAlarmScheduler]; idempotent and safe to call at any time.
 */
@Singleton
class RenewalAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: RenewalReminderStore,
    private val notifier: RenewalNotifier,
    private val subscriptions: SubscriptionDao,
    private val clock: Clock,
) {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    suspend fun sync() = lock.withLock {
        val now = clock.instant()
        val subs = subscriptions.getEverything().mapNotNull { it.toDomain() }
        val settings = store.settings.value

        var plan = RenewalReminderPlanner.plan(subs, settings, now, clock.zone, store.shownKeys())
        if (plan.due.isNotEmpty()) {
            for (notice in plan.due) {
                notifier.post(notice)
                store.markShown(notice.key, now)
            }
            plan = RenewalReminderPlanner.plan(subs, settings, now, clock.zone, store.shownKeys())
        }
        store.pruneShown(now.minus(Duration.ofDays(KEEP_MARKERS_DAYS)))

        val next = plan.nextWakeUp
        if (next == null) cancel() else arm(next)
    }

    private fun arm(trigger: Instant) {
        val operation = pendingIntent()
        val at = trigger.toEpochMilli()
        try {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm refused; using an inexact one", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    private fun cancel() {
        alarmManager.cancel(pendingIntent())
    }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, RenewalAlarmReceiver::class.java)
            .setAction(RenewalAlarmReceiver.ACTION_FIRE)
            .setData(Uri.parse("twofold://renewal-notifications"))
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val TAG = "RenewalScheduler"
        const val REQUEST_CODE = 7002
        const val KEEP_MARKERS_DAYS = 120L
    }
}
