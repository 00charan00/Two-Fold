package com.twofold.app

import android.app.Application
import com.twofold.app.core.sync.SyncCoordinator
import com.twofold.app.data.notifications.NotificationChannels
import com.twofold.app.data.notifications.OfficeNotificationCoordinator
import com.twofold.app.data.notifications.ReminderNotificationCoordinator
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

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
        syncCoordinator.start()
        reminderNotifications.start()
        officeNotifications.start()
    }
}
