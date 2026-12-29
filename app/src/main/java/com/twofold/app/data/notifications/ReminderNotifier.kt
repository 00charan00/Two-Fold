package com.twofold.app.data.notifications

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.twofold.app.MainActivity
import com.twofold.app.R
import com.twofold.app.domain.model.Reminder
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** False when the user (or the system) has turned notifications off for the app. */
    fun canPost(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Shows the reminder. Silently does nothing if notifications are off; the app guides the user to enable them. */
    @SuppressLint("MissingPermission") // guarded by canPost()
    fun post(reminder: Reminder) {
        if (!canPost()) return
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val due = DateFormat.getTimeFormat(context).format(Date(reminder.dueAt.toEpochMilli()))
        val body = reminder.description.ifBlank { context.getString(R.string.notif_due_at, due) }
        val notification = NotificationCompat.Builder(context, NotificationChannels.REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(reminder.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        NotificationManagerCompat.from(context).notify(reminder.id.hashCode(), notification)
    }
}
