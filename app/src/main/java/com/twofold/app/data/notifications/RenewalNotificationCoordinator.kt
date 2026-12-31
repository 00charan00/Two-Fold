package com.twofold.app.data.notifications

import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.data.local.SubscriptionDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the renewal alarm in step with the subscriptions and the setting: re-plans whenever either changes (here or by the partner). */
@Singleton
class RenewalNotificationCoordinator @Inject constructor(
    private val subscriptions: SubscriptionDao,
    private val store: RenewalReminderStore,
    private val scheduler: RenewalAlarmScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) {
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            combine(subscriptions.observeEverything(), store.settings) { _, _ -> }
                .debounce(DEBOUNCE_MS) // a sync burst or a quick edit should cause one re-plan, not many
                .collect { scheduler.sync() }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 400L
    }
}
