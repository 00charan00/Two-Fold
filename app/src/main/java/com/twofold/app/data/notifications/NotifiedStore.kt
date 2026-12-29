package com.twofold.app.data.notifications

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Device-local bookkeeping for notifications: which trigger time each reminder last notified for (so a
 * notification is never shown twice) and which alarms are currently armed (so stale ones can be cancelled).
 * Not synced: every device manages its own notifications.
 */
@Singleton
class NotifiedStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("reminder_notifications", Context.MODE_PRIVATE)

    fun lastNotified(reminderId: String): Instant? =
        prefs.getLong(notifiedKey(reminderId), NONE).takeIf { it != NONE }?.let(Instant::ofEpochMilli)

    fun markNotified(reminderId: String, trigger: Instant) {
        prefs.edit().putLong(notifiedKey(reminderId), trigger.toEpochMilli()).apply()
    }

    fun armedIds(): Set<String> = prefs.getStringSet(KEY_ARMED, emptySet()).orEmpty().toSet()

    fun setArmedIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_ARMED, ids).apply()
    }

    /** Drops the notified-markers of reminders that no longer exist. */
    fun prune(existingIds: Set<String>) {
        val stale = prefs.all.keys.filter { it.startsWith(NOTIFIED_PREFIX) && it.removePrefix(NOTIFIED_PREFIX) !in existingIds }
        if (stale.isNotEmpty()) prefs.edit().apply { stale.forEach(::remove) }.apply()
    }

    private fun notifiedKey(id: String) = NOTIFIED_PREFIX + id

    private companion object {
        const val NOTIFIED_PREFIX = "notified_"
        const val KEY_ARMED = "armed_ids"
        const val NONE = -1L
    }
}
