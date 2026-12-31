package com.twofold.app.data.notifications

import android.content.Context
import com.twofold.app.domain.RenewalSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Device-local storage for the renewal reminders: the switch, the number of days before, and which were already shown. Not synced. */
@Singleton
class RenewalReminderStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("renewal_notifications", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<RenewalSettings> = _settings.asStateFlow()

    fun updateSettings(transform: (RenewalSettings) -> RenewalSettings) {
        val next = transform(_settings.value).normalized()
        prefs.edit().putBoolean(KEY_ENABLED, next.enabled).putInt(KEY_DAYS, next.daysBefore).apply()
        _settings.value = next
    }

    private fun readSettings() = RenewalSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        daysBefore = prefs.getInt(KEY_DAYS, RenewalSettings.DEFAULT_DAYS_BEFORE),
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
