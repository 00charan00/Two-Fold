package com.twofold.app.data.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.twofold.app.R

/** The single place notification channels are defined (every module's notifications go through here). */
object NotificationChannels {
    const val REMINDERS = "reminders"
    const val OFFICE = "office_schedule"
    const val RENEWALS = "subscription_renewals"
    const val DATES = "special_days"
    const val HEALTH = "health"

    /** Safe to call repeatedly; the system ignores an existing channel. */
    fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                REMINDERS,
                context.getString(R.string.notif_channel_reminders),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_reminders_description)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                OFFICE,
                context.getString(R.string.notif_channel_office),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_office_description)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                RENEWALS,
                context.getString(R.string.notif_channel_renewals),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_renewals_description)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                DATES,
                context.getString(R.string.notif_channel_dates),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_dates_description)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                HEALTH,
                context.getString(R.string.notif_channel_health),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_health_description)
            },
        )
    }
}
