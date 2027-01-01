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

    @Inject
    lateinit var loveNoteExpiry: com.twofold.app.data.lovenotes.LoveNoteExpiry

    @Inject
    lateinit var autoBackupStore: com.twofold.app.data.backup.AutoBackupStore

    @Inject
    lateinit var appVisits: com.twofold.app.data.appvisits.AppVisitCoordinator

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
        loveNoteExpiry.start()
        appVisits.start()
        com.twofold.app.data.notifications.AlarmRepairWorker.schedule(this)
        com.twofold.app.data.backup.AutoBackupWorker.apply(this, autoBackupStore.settings.value)
    }
}
