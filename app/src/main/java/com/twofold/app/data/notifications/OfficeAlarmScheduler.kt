package com.twofold.app.data.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.twofold.app.data.local.HolidayDao
import com.twofold.app.data.local.LeaveDao
import com.twofold.app.data.local.OfficeExceptionDao
import com.twofold.app.data.local.OfficePatternDao
import com.twofold.app.data.local.OfficeScheduleDao
import com.twofold.app.data.office.toDomain
import com.twofold.app.domain.OfficeChangeDetector
import com.twofold.app.domain.OfficeReminderPlanner
import com.twofold.app.domain.model.OfficeBoard
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the office schedule into at most ONE device alarm: the next moment something may need showing. When it fires
 * (or anything changes, or the phone restarts) [sync] shows whatever is due, remembers it, and arms the next alarm, so
 * the chain continues without a long list of alarms to keep in step. Idempotent and cheap; safe to call at any time.
 */
@Singleton
class OfficeAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: OfficeReminderStore,
    private val notifier: OfficeNotifier,
    private val patterns: OfficePatternDao,
    private val schedules: OfficeScheduleDao,
    private val exceptions: OfficeExceptionDao,
    private val holidays: HolidayDao,
    private val leaves: LeaveDao,
    private val clock: Clock,
) {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    suspend fun sync() = lock.withLock {
        val now = clock.instant()
        val zone = clock.zone
        val board = loadBoard()
        val settings = store.settings.value

        reportPartnerChanges(board, settings.scheduleChangeAlerts, now.atZone(zone).toLocalDate(), now)

        var plan = OfficeReminderPlanner.plan(board, settings, now, zone, store.notifiedKeys())
        if (plan.due.isNotEmpty()) {
            for (notice in plan.due) {
                notifier.post(notice)
                store.markNotified(notice.key, now)
            }
            plan = OfficeReminderPlanner.plan(board, settings, now, zone, store.notifiedKeys())
        }
        store.pruneNotified(now.minus(Duration.ofDays(KEEP_MARKERS_DAYS)))

        val next = plan.nextWakeUp
        if (next == null) cancel() else arm(next)
    }

    /**
     * Compares what this phone last saw of the partner's schedule with what it holds now, remembers the new picture, and
     * (when the switch is on) says what changed. The picture is kept up to date even with the switch off, so turning it on
     * later does not dump old changes. Nothing is reported on the first look.
     */
    private fun reportPartnerChanges(board: OfficeBoard, alertsOn: Boolean, today: java.time.LocalDate, now: Instant) {
        val me = board.meUid ?: return
        val report = OfficeChangeDetector.detect(store.changeSnapshot(me), board, today)
        store.saveChangeSnapshot(me, report.snapshot)
        if (alertsOn && report.changes.isNotEmpty()) notifier.postChanges(board.partnerName, report.changes, now)
    }

    private suspend fun loadBoard(): OfficeBoard {
        val identity = store.identity()
        return OfficeBoard(
            meUid = identity.meUid,
            partnerUid = identity.partnerUid,
            meName = null,
            partnerName = identity.partnerName,
            patterns = patterns.observeAll().first().mapNotNull { it.toDomain() }.associateBy { it.uid },
            exceptions = exceptions.observeAll().first().mapNotNull { it.toDomain() },
            holidays = holidays.observeAll().first().mapNotNull { it.toDomain() },
            leaves = leaves.observeAll().first().mapNotNull { it.toDomain() },
            periods = schedules.observeAll().first().mapNotNull { it.toDomain() },
        )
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
            // Exact-alarm access was revoked between the check and the call: fall back to an inexact alarm.
            Log.w(TAG, "Exact alarm refused; using an inexact one", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    private fun cancel() {
        alarmManager.cancel(pendingIntent())
    }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, OfficeAlarmReceiver::class.java)
            .setAction(OfficeAlarmReceiver.ACTION_FIRE)
            .setData(Uri.parse("twofold://office-notifications"))
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val TAG = "OfficeScheduler"
        const val REQUEST_CODE = 7001
        const val KEEP_MARKERS_DAYS = 60L
    }
}
