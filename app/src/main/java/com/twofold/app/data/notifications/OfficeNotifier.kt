package com.twofold.app.data.notifications

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.twofold.app.MainActivity
import com.twofold.app.R
import com.twofold.app.domain.OfficeNotice
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.LeaveKind
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Shows the office notifications. All wording lives in strings.xml; this class only picks and fills them in. */
@Singleton
class OfficeNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun canPost(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Shows [notice]. Silently does nothing if notifications are off; the Reminders screen already guides the user. */
    @SuppressLint("MissingPermission") // guarded by canPost()
    fun post(notice: OfficeNotice) {
        if (!canPost()) return
        val (title, body) = when (notice) {
            is OfficeNotice.LeaveTomorrow -> leaveText(notice)
            is OfficeNotice.Morning -> morningText(notice)
        }
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, NotificationChannels.OFFICE)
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

    private fun leaveText(notice: OfficeNotice.LeaveTomorrow): Pair<String, String> {
        val kind = context.getString(notice.kind.labelRes())
        val range = if (notice.start == notice.end) {
            date(notice.start)
        } else {
            context.getString(R.string.office_free_range, date(notice.start), date(notice.end))
        }
        val first = context.getString(R.string.office_notif_leave_body, kind, range)
        val body = if (notice.note.isBlank()) first else first + "\n" + notice.note
        return context.getString(R.string.office_notif_leave_title) to body
    }

    private fun morningText(notice: OfficeNotice.Morning): Pair<String, String> {
        val title = context.getString(
            if (notice.mine.kind == DayKind.HOME) R.string.office_notif_morning_home else R.string.office_notif_morning_office,
        )
        val lines = listOfNotNull(
            notice.mine.label.takeIf { it.isNotBlank() },
            notice.partner?.let {
                val name = notice.partnerName ?: context.getString(R.string.budget_partner_fallback)
                context.getString(R.string.office_notif_partner_line, name, describe(it))
            },
        )
        val body = lines.joinToString("\n").ifEmpty { context.getString(R.string.office_notif_morning_default) }
        return title to body
    }

    /** "Office", "Holiday: Holi", "Leave (Sick)" in words, matching the screens. */
    private fun describe(status: DayStatus): String = when (status.kind) {
        DayKind.HOLIDAY ->
            if (status.label.isBlank()) context.getString(R.string.office_kind_holiday)
            else context.getString(R.string.office_holiday_named, status.label)
        DayKind.LEAVE -> context.getString(
            R.string.office_leave_described,
            status.leaveKind?.let { context.getString(it.labelRes()) }.orEmpty(),
        )
        DayKind.OFFICE -> context.getString(R.string.office_kind_office)
        DayKind.HOME -> context.getString(R.string.office_kind_home)
        DayKind.OFF -> context.getString(R.string.office_kind_off)
        DayKind.UNSET -> context.getString(R.string.office_kind_unset)
    }

    private fun date(day: LocalDate): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()).format(day)

    private fun LeaveKind.labelRes(): Int = when (this) {
        LeaveKind.ANNUAL -> R.string.office_leave_annual
        LeaveKind.SICK -> R.string.office_leave_sick
        LeaveKind.OTHER -> R.string.office_leave_other
    }
}
