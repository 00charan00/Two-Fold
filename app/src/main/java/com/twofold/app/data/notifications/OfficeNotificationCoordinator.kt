package com.twofold.app.data.notifications

import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.local.HolidayDao
import com.twofold.app.data.local.LeaveDao
import com.twofold.app.data.local.OfficeExceptionDao
import com.twofold.app.data.local.OfficePatternDao
import com.twofold.app.data.local.OfficeScheduleDao
import com.twofold.app.data.session.MemberDirectory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the office alarm in step with the office data and the switches: re-plans whenever a pattern, one-day change,
 * holiday or leave changes (here or by the partner), a switch or the morning time changes, or who is signed in changes.
 * Also remembers who "me" and the partner are, so an alarm that wakes the app cold can still work without a session.
 */
@Singleton
class OfficeNotificationCoordinator @Inject constructor(
    private val patterns: OfficePatternDao,
    private val schedules: OfficeScheduleDao,
    private val exceptions: OfficeExceptionDao,
    private val holidays: HolidayDao,
    private val leaves: LeaveDao,
    private val store: OfficeReminderStore,
    private val holder: ActiveSpaceHolder,
    private val directory: MemberDirectory,
    private val scheduler: OfficeAlarmScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) {
    @OptIn(FlowPreview::class)
    fun start() {
        val identity = combine(holder.space, directory.names) { space, names ->
            val me = space?.uid
            val partner = names.keys.firstOrNull { it != me }
            Triple(me, partner, partner?.let { names[it] })
        }.distinctUntilChanged().onEach { (me, partner, partnerName) -> store.rememberIdentity(me, partner, partnerName) }

        val data = combine(
            patterns.observeAll(),
            exceptions.observeAll(),
            holidays.observeAll(),
            leaves.observeAll(),
            schedules.observeAll(),
        ) { _, _, _, _, _ -> }

        // Signing out wipes the local data, so the remembered picture of the partner's schedule no longer matches it: forget
        // it, or the refilling data would look like a pile of removals. (Not at start-up: the space is null until the
        // session loads, and the picture must survive that.)
        scope.launch {
            var hadSpace = false
            holder.space.collect { space ->
                if (space == null && hadSpace) store.clearChangeSnapshot()
                hadSpace = space != null
            }
        }

        scope.launch {
            combine(data, store.settings, identity) { _, _, _ -> }
                .debounce(DEBOUNCE_MS) // a sync burst or a quick edit should cause one re-plan, not many
                .collect { scheduler.sync() }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 400L
    }
}
