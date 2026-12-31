package com.twofold.app

import android.app.Application
import com.twofold.app.core.sync.SyncCoordinator
import com.twofold.app.data.notifications.NotificationChannels
import com.twofold.app.data.notifications.OfficeNotificationCoordinator
import com.twofold.app.data.notifications.ReminderNotificationCoordinator
import com.twofold.app.data.notifications.RenewalNotificationCoordinator
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class TwoFoldApplication : Application() {

    @Inject
    lateinit var syncCoordinator: SyncCoordinator

    @Inject
    lateinit var reminderNotifications: ReminderNotificationCoordinator

    @Inject
    lateinit var officeNotifications: OfficeNotificationCoordinator

    @Inject
    lateinit var renewalNotifications: RenewalNotificationCoordinator

    @Inject
    lateinit var dateNotifications: com.twofold.app.data.notifications.DateNotificationCoordinator

    @Inject
    lateinit var healthNotifications: com.twofold.app.data.notifications.HealthNotificationCoordinator

    @Inject
    lateinit var aboutYouApplier: com.twofold.app.data.couple.AboutYouApplier

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
        syncCoordinator.start()
        reminderNotifications.start()
        officeNotifications.start()
        renewalNotifications.start()
        dateNotifications.start()
        healthNotifications.start()
        aboutYouApplier.start()
        com.twofold.app.data.notifications.AlarmRepairWorker.schedule(this)
    }
}
