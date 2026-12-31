package com.twofold.app.data.notifications

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.twofold.app.MainActivity
import com.twofold.app.R
import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.data.importantdates.toDomain
import com.twofold.app.data.local.ImportantDateDao
import com.twofold.app.domain.DateNotice
import com.twofold.app.domain.DateReminderPlanner
import com.twofold.app.domain.DateReminderSettings
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Device-local storage for special-day reminders: the switch, the number of days before, and which were already shown. Not synced. */
@Singleton
class DateReminderStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("date_notifications", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<DateReminderSettings> = _settings.asStateFlow()

    fun updateSettings(transform: (DateReminderSettings) -> DateReminderSettings) {
        val next = transform(_settings.value).normalized()
        prefs.edit().putBoolean(KEY_ENABLED, next.enabled).putInt(KEY_DAYS, next.daysBefore).apply()
        _settings.value = next
    }

    private fun readSettings() = DateReminderSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        daysBefore = prefs.getInt(KEY_DAYS, DateReminderSettings.DEFAULT_DAYS_BEFORE),
    ).normalized()

    fun shownKeys(): Set<String> =
        prefs.all.keys.filter { it.startsWith(SHOWN_PREFIX) }.mapTo(HashSet()) { it.removePrefix(SHOWN_PREFIX) }

    fun markShown(key: String, at: Instant) {
        prefs.edit().putLong(SHOWN_PREFIX + key, at.toEpochMilli()).apply()
    }

    /** Forgets markers older than [olderThan], so the list does not grow for ever. */
    fun pruneShown(olderThan: Instant) {
        val stale = prefs.all.entries
            .filter { it.key.startsWith(SHOWN_PREFIX) && ((it.value as? Long) ?: 0L) < olderThan.toEpochMilli() }
            .map { it.key }
        if (stale.isNotEmpty()) prefs.edit().apply { stale.forEach(::remove) }.apply()
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_DAYS = "days_before"
        const val SHOWN_PREFIX = "shown_"
    }
}

/** Shows the special-day reminders. All wording lives in strings.xml; this class only fills it in. */
@Singleton
class DateNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Silently does nothing if notifications are off; the Reminders screen already guides the user. */
    @SuppressLint("MissingPermission") // POST_NOTIFICATIONS is requested by the Reminders screen; without it this is a no-op
    fun post(notice: DateNotice) {
        val whenText = when (notice.daysLeft) {
            0 -> context.getString(R.string.dates_notif_when_today)
            1 -> context.getString(R.string.dates_notif_when_tomorrow)
            else -> context.resources.getQuantityString(R.plurals.dates_notif_when_days, notice.daysLeft, notice.daysLeft)
        }
        val title = context.getString(R.string.dates_notif_title, notice.title, whenText)
        val years = notice.years
        val body = if (years != null && years > 0) {
            context.resources.getQuantityString(R.plurals.dates_notif_body_years, years, years)
        } else {
            context.getString(R.string.dates_notif_body)
        }
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, NotificationChannels.DATES)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        NotificationManagerCompat.from(context).notify(notice.key.hashCode(), notification)
    }
}

/**
 * Turns the special days into at most ONE device alarm: the next moment a reminder is due. When it fires (or a date or
 * the setting changes, or the phone restarts) [sync] shows whatever is due, remembers it, and arms the next alarm.
 * Same idea as [RenewalAlarmScheduler]; idempotent and safe to call at any time.
 */
@Singleton
class DateAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: DateReminderStore,
    private val notifier: DateNotifier,
    private val dates: ImportantDateDao,
    private val clock: Clock,
) {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    suspend fun sync() = lock.withLock {
        val now = clock.instant()
        val items = dates.getEverything().mapNotNull { it.toDomain() }
        val settings = store.settings.value

        var plan = DateReminderPlanner.plan(items, settings, now, clock.zone, store.shownKeys())
        if (plan.due.isNotEmpty()) {
            for (notice in plan.due) {
                notifier.post(notice)
                store.markShown(notice.key, now)
            }
            plan = DateReminderPlanner.plan(items, settings, now, clock.zone, store.shownKeys())
        }
        store.pruneShown(now.minus(Duration.ofDays(KEEP_MARKERS_DAYS)))

        val next = plan.nextWakeUp
        if (next == null) alarmManager.cancel(pendingIntent()) else arm(next)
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

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, DateAlarmReceiver::class.java)
            .setAction(DateAlarmReceiver.ACTION_FIRE)
            .setData(Uri.parse("twofold://date-notifications"))
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val TAG = "DateScheduler"
        const val REQUEST_CODE = 7003
        const val KEEP_MARKERS_DAYS = 400L
    }
}

/** Fired by the single special-days alarm: shows whatever is due and arms the next alarm. Reads nothing from the intent. */
@AndroidEntryPoint
class DateAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: DateAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                scheduler.sync()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle special-day alarm", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.twofold.app.action.DATE_FIRE"
        private const val TAG = "DateAlarm"
    }
}

/** Keeps the alarm in step with the special days and the setting: re-plans whenever either changes (here or by the partner). */
@Singleton
class DateNotificationCoordinator @Inject constructor(
    private val dates: ImportantDateDao,
    private val store: DateReminderStore,
    private val scheduler: DateAlarmScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) {
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            combine(dates.observeEverything(), store.settings) { _, _ -> }
                .debounce(DEBOUNCE_MS)
                .collect { scheduler.sync() }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 400L
    }
}
