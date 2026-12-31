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
import com.twofold.app.core.sync.ActiveSpaceStore
import com.twofold.app.data.cycle.toDomain
import com.twofold.app.data.local.MedicationDao
import com.twofold.app.data.local.MedicationLogDao
import com.twofold.app.data.local.WeightDao
import com.twofold.app.domain.HealthNotice
import com.twofold.app.domain.HealthReminderPlanner
import com.twofold.app.domain.HealthReminderSettings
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Device-local storage for the health reminders: the two switches and which reminders were already shown. Not synced. */
@Singleton
class HealthReminderStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("health_notifications", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<HealthReminderSettings> = _settings.asStateFlow()

    fun updateSettings(transform: (HealthReminderSettings) -> HealthReminderSettings) {
        val next = transform(_settings.value)
        prefs.edit().putBoolean(KEY_MEDS, next.medicationEnabled).putBoolean(KEY_WEIGHT, next.weightEnabled).apply()
        _settings.value = next
    }

    private fun readSettings() = HealthReminderSettings(
        medicationEnabled = prefs.getBoolean(KEY_MEDS, true),
        weightEnabled = prefs.getBoolean(KEY_WEIGHT, true),
    )

    fun shownKeys(): Set<String> =
        prefs.all.keys.filter { it.startsWith(SHOWN_PREFIX) }.mapTo(HashSet()) { it.removePrefix(SHOWN_PREFIX) }

    fun markShown(key: String, at: Instant) {
        prefs.edit().putLong(SHOWN_PREFIX + key, at.toEpochMilli()).apply()
    }

    fun pruneShown(olderThan: Instant) {
        val stale = prefs.all.entries
            .filter { it.key.startsWith(SHOWN_PREFIX) && ((it.value as? Long) ?: 0L) < olderThan.toEpochMilli() }
            .map { it.key }
        if (stale.isNotEmpty()) prefs.edit().apply { stale.forEach(::remove) }.apply()
    }

    private companion object {
        const val KEY_MEDS = "medication_enabled"
        const val KEY_WEIGHT = "weight_enabled"
        const val SHOWN_PREFIX = "shown_"
    }
}

/** Shows the medication and weigh-in reminders. All wording lives in strings.xml; this class only fills it in. */
@Singleton
class HealthNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    @SuppressLint("MissingPermission") // POST_NOTIFICATIONS is requested by the Reminders screen; without it this is a no-op
    fun post(notice: HealthNotice) {
        val (title, body) = when (notice) {
            is HealthNotice.Dose -> context.getString(R.string.health_notif_dose_title, notice.name) to
                if (notice.dosage.isBlank()) {
                    context.getString(R.string.health_notif_dose_body, notice.time)
                } else {
                    context.getString(R.string.health_notif_dose_body_dosage, notice.dosage, notice.time)
                }
            is HealthNotice.WeighIn -> context.getString(R.string.health_notif_weigh_title) to
                context.getString(R.string.health_notif_weigh_body)
        }
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, NotificationChannels.HEALTH)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            // Private: a lock screen should not announce what medicine someone takes.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openApp)
            .build()
        NotificationManagerCompat.from(context).notify(notice.key.hashCode(), notification)
    }
}

/**
 * Turns this person's own medications and weights into at most ONE device alarm: the next moment a health reminder is
 * due. When it fires (or a record or a switch changes, or the phone restarts) [sync] shows whatever is due, remembers it,
 * and arms the next alarm. The partner's records are never read for this: reminders only ring for their owner.
 */
@Singleton
class HealthAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: HealthReminderStore,
    private val notifier: HealthNotifier,
    private val medications: MedicationDao,
    private val logs: MedicationLogDao,
    private val weights: WeightDao,
    private val space: ActiveSpaceStore,
    private val clock: Clock,
) {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    suspend fun sync() = lock.withLock {
        val me = space.current()?.uid
        if (me == null) {
            alarmManager.cancel(pendingIntent())
            return@withLock
        }
        val now = clock.instant()
        val meds = medications.observeAll().first().filter { it.ownerUid == me }.mapNotNull { it.toDomain() }
        val answered = logs.observeAll().first().filter { it.ownerUid == me }
            .mapTo(HashSet()) { "${it.medicationId}|${it.date}" }
        val lastWeight = weights.observeAll().first().filter { it.ownerUid == me }
            .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.maxOrNull()
        val settings = store.settings.value

        var plan = HealthReminderPlanner.plan(meds, answered, lastWeight, settings, now, clock.zone, store.shownKeys())
        if (plan.due.isNotEmpty()) {
            for (notice in plan.due) {
                notifier.post(notice)
                store.markShown(notice.key, now)
            }
            plan = HealthReminderPlanner.plan(meds, answered, lastWeight, settings, now, clock.zone, store.shownKeys())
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
        val intent = Intent(context, HealthAlarmReceiver::class.java)
            .setAction(HealthAlarmReceiver.ACTION_FIRE)
            .setData(Uri.parse("twofold://health-notifications"))
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val TAG = "HealthScheduler"
        const val REQUEST_CODE = 7004
        const val KEEP_MARKERS_DAYS = 60L
    }
}

/** Fired by the single health alarm: shows whatever is due and arms the next alarm. Reads nothing from the intent. */
@AndroidEntryPoint
class HealthAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: HealthAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                scheduler.sync()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle health alarm", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.twofold.app.action.HEALTH_FIRE"
        private const val TAG = "HealthAlarm"
    }
}

/** Keeps the alarm in step with the records and the switches: re-plans whenever either changes (here or on sync). */
@Singleton
class HealthNotificationCoordinator @Inject constructor(
    private val medications: MedicationDao,
    private val logs: MedicationLogDao,
    private val weights: WeightDao,
    private val store: HealthReminderStore,
    private val scheduler: HealthAlarmScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) {
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            combine(medications.observeAll(), logs.observeAll(), weights.observeAll(), store.settings) { _, _, _, _ -> }
                .debounce(DEBOUNCE_MS)
                .collect { scheduler.sync() }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 400L
    }
}
