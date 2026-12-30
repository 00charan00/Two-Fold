package com.twofold.app.data.notifications

import android.content.Context
import com.twofold.app.domain.ChangeEntry
import com.twofold.app.domain.OfficeReminderSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Who the signed-in person and their partner are, remembered so an alarm that starts the app cold can still answer. */
data class OfficeIdentity(val meUid: String?, val partnerUid: String?, val partnerName: String?)

/**
 * Device-local storage for the office notifications: the on/off switches and time, the identity last seen, and which
 * notices were already shown (so one is never shown twice). Not synced.
 */
@Singleton
class OfficeReminderStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("office_notifications", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<OfficeReminderSettings> = _settings.asStateFlow()

    fun updateSettings(transform: (OfficeReminderSettings) -> OfficeReminderSettings) {
        val next = transform(_settings.value).normalized()
        prefs.edit()
            .putBoolean(KEY_LEAVE, next.leaveReminders)
            .putBoolean(KEY_MORNING, next.morningReminder)
            .putInt(KEY_MORNING_MINUTE, next.morningMinuteOfDay)
            .putBoolean(KEY_HOLIDAY, next.holidayReminders)
            .putBoolean(KEY_CHANGES, next.scheduleChangeAlerts)
            .apply()
        _settings.value = next
    }

    private fun readSettings() = OfficeReminderSettings(
        leaveReminders = prefs.getBoolean(KEY_LEAVE, true),
        morningReminder = prefs.getBoolean(KEY_MORNING, false),
        morningMinuteOfDay = prefs.getInt(KEY_MORNING_MINUTE, OfficeReminderSettings.DEFAULT_MORNING_MINUTE),
        holidayReminders = prefs.getBoolean(KEY_HOLIDAY, true),
        scheduleChangeAlerts = prefs.getBoolean(KEY_CHANGES, true),
    ).normalized()

    /**
     * The picture of the partner's schedule this phone last looked at, for [meUid] (null when there is none, or it was
     * saved for someone else, or cannot be read: the detector then treats the next look as the first and reports nothing).
     */
    fun changeSnapshot(meUid: String): Map<String, ChangeEntry>? {
        if (prefs.getString(KEY_SNAPSHOT_UID, null) != meUid) return null
        return prefs.getString(KEY_SNAPSHOT, null)?.let(ChangeSnapshotCodec::decode)
    }

    fun saveChangeSnapshot(meUid: String, snapshot: Map<String, ChangeEntry>) {
        prefs.edit().putString(KEY_SNAPSHOT_UID, meUid).putString(KEY_SNAPSHOT, ChangeSnapshotCodec.encode(snapshot)).apply()
    }

    /** Forgets the picture (on sign-out): the next look is then a first look and reports nothing. */
    fun clearChangeSnapshot() {
        prefs.edit().remove(KEY_SNAPSHOT_UID).remove(KEY_SNAPSHOT).apply()
    }

    fun identity(): OfficeIdentity = OfficeIdentity(
        meUid = prefs.getString(KEY_ME, null),
        partnerUid = prefs.getString(KEY_PARTNER, null),
        partnerName = prefs.getString(KEY_PARTNER_NAME, null),
    )

    /** Remembers the identity when known. A null [meUid] (still loading, or signed out) never erases what was saved. */
    fun rememberIdentity(meUid: String?, partnerUid: String?, partnerName: String?) {
        if (meUid == null) return
        prefs.edit()
            .putString(KEY_ME, meUid)
            .putString(KEY_PARTNER, partnerUid)
            .putString(KEY_PARTNER_NAME, partnerName)
            .apply()
    }

    fun notifiedKeys(): Set<String> =
        prefs.all.keys.filter { it.startsWith(NOTIFIED_PREFIX) }.mapTo(HashSet()) { it.removePrefix(NOTIFIED_PREFIX) }

    fun markNotified(key: String, at: Instant) {
        prefs.edit().putLong(NOTIFIED_PREFIX + key, at.toEpochMilli()).apply()
    }

    /** Forgets markers older than [olderThan], so the list does not grow for ever. */
    fun pruneNotified(olderThan: Instant) {
        val stale = prefs.all.entries
            .filter { it.key.startsWith(NOTIFIED_PREFIX) && ((it.value as? Long) ?: 0L) < olderThan.toEpochMilli() }
            .map { it.key }
        if (stale.isNotEmpty()) prefs.edit().apply { stale.forEach(::remove) }.apply()
    }

    private companion object {
        const val KEY_LEAVE = "leave_reminders"
        const val KEY_MORNING = "morning_reminder"
        const val KEY_MORNING_MINUTE = "morning_minute"
        const val KEY_HOLIDAY = "holiday_reminders"
        const val KEY_CHANGES = "schedule_change_alerts"
        const val KEY_SNAPSHOT_UID = "change_snapshot_uid"
        const val KEY_SNAPSHOT = "change_snapshot"
        const val KEY_ME = "me_uid"
        const val KEY_PARTNER = "partner_uid"
        const val KEY_PARTNER_NAME = "partner_name"
        const val NOTIFIED_PREFIX = "notified_"
    }
}
