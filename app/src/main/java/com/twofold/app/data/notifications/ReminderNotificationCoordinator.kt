package com.twofold.app.data.notifications

import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.data.local.ReminderDao
import com.twofold.app.data.reminders.toDomain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps device alarms in step with the local database whenever it changes (a reminder is added, edited,
 * completed or deleted here or by the partner, or the user signs out and the database is wiped).
 * Reads Room directly so it works from the moment the process starts, before any session or network is ready.
 */
@Singleton
class ReminderNotificationCoordinator @Inject constructor(
    private val dao: ReminderDao,
    private val scheduler: AlarmReminderScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) {
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            dao.observeEverything()
                .map { rows -> rows.map { it.toDomain() } }
                .debounce(DEBOUNCE_MS) // a sync burst or a quick edit should cause one re-schedule, not many
                .collect { scheduler.sync(it) }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 300L
    }
}
