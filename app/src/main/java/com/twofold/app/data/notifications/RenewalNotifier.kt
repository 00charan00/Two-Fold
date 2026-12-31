package com.twofold.app.data.notifications

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.twofold.app.MainActivity
import com.twofold.app.R
import com.twofold.app.domain.RenewalNotice
import com.twofold.app.domain.model.Money
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Shows the subscription renewal reminders. All wording lives in strings.xml; this class only fills it in. */
@Singleton
class RenewalNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Shows [notice]. Silently does nothing if notifications are off; the Reminders screen already guides the user. */
    @SuppressLint("MissingPermission") // POST_NOTIFICATIONS is requested by the Reminders screen; without it this is a no-op
    fun post(notice: RenewalNotice) {
        val locale = Locale.getDefault()
        val whenText = when (notice.daysLeft) {
            0 -> context.getString(R.string.subs_notif_when_today)
            1 -> context.getString(R.string.subs_notif_when_tomorrow)
            else -> context.resources.getQuantityString(R.plurals.subs_notif_when_days, notice.daysLeft, notice.daysLeft)
        }
        val title = context.getString(R.string.subs_notif_title, notice.name, whenText)
        val body = context.getString(
            R.string.subs_notif_body,
            Money.format(notice.amountMinor, notice.currency, locale),
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(notice.billingDate),
        )
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, NotificationChannels.RENEWALS)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        NotificationManagerCompat.from(context).notify(notice.key.hashCode(), notification)
    }
}
