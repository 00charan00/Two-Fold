package com.twofold.app.data.notifications

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.twofold.app.MainActivity
import com.twofold.app.R
import com.twofold.app.domain.ChangeAction
import com.twofold.app.domain.ChangeTopic
import com.twofold.app.domain.OfficeChangeDetector
import com.twofold.app.domain.OfficeNotice
import com.twofold.app.domain.ScheduleChange
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.WorkMode
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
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
    fun post(notice: OfficeNotice) {
        val (title, body) = when (notice) {
            is OfficeNotice.LeaveTomorrow -> leaveText(notice)
            is OfficeNotice.Morning -> morningText(notice)
            is OfficeNotice.HolidayTomorrow -> (
                notice.ownerName?.let { context.getString(R.string.office_notif_partner_holiday_title, it) }
                    ?: context.getString(R.string.office_notif_holiday_title)
                ) to context.getString(R.string.office_notif_holiday_body, notice.name, date(notice.date))
        }
        show(notice.key.hashCode(), title, body)
    }

    /**
     * Says what changed in the partner's schedule: a title naming them, then up to [OfficeChangeDetector.MAX_LISTED]
     * lines and a count of the rest. Each report gets its own notification (the id comes from [at]), so two reports in a
     * row are both kept.
     */
    fun postChanges(partnerName: String?, changes: List<ScheduleChange>, at: Instant) {
        val name = partnerName ?: context.getString(R.string.budget_partner_fallback)
        val listed = changes.take(OfficeChangeDetector.MAX_LISTED).map { changeLine(it) }
        val more = changes.size - listed.size
        val lines = if (more > 0) listed + context.getString(R.string.office_notif_changes_more, more) else listed
        show("changes:${at.toEpochMilli()}".hashCode(), context.getString(R.string.office_notif_changes_title, name), lines.joinToString("\n"))
    }

    private fun changeLine(change: ScheduleChange): String = when (change.topic) {
        ChangeTopic.USUAL_WEEK -> context.getString(R.string.office_notif_change_week)
        ChangeTopic.DAY -> {
            val day = date(change.date ?: LocalDate.now())
            if (change.action == ChangeAction.REMOVED || change.mode == null) {
                context.getString(R.string.office_notif_change_day_back, day)
            } else {
                context.getString(R.string.office_notif_change_day, day, context.getString(change.mode.labelRes()))
            }
        }
        ChangeTopic.LEAVE -> {
            val start = change.date ?: LocalDate.now()
            val end = change.endDate ?: start
            val range = if (start == end) date(start) else context.getString(R.string.office_schedule_range, date(start), date(end))
            val what = leaveTitle(change.leaveKind ?: LeaveKind.OTHER, change.detail)
            context.getString(
                when (change.action) {
                    ChangeAction.ADDED -> R.string.office_notif_change_leave_added
                    ChangeAction.CHANGED -> R.string.office_notif_change_leave_changed
                    ChangeAction.REMOVED -> R.string.office_notif_change_leave_removed
                },
                what,
                range,
            )
        }
        ChangeTopic.HOLIDAY -> context.getString(
            when (change.action) {
                ChangeAction.ADDED -> R.string.office_notif_change_holiday_added
                ChangeAction.CHANGED -> R.string.office_notif_change_holiday_changed
                ChangeAction.REMOVED -> R.string.office_notif_change_holiday_removed
            },
            change.detail,
            date(change.date ?: LocalDate.now()),
        )
    }

    @SuppressLint("MissingPermission") // guarded by canPost()
    private fun show(id: Int, title: String, body: String) {
        if (!canPost()) return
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
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun leaveText(notice: OfficeNotice.LeaveTomorrow): Pair<String, String> {
        val kind = leaveTitle(notice.kind, notice.typeName)
        val range = if (notice.start == notice.end) {
            date(notice.start)
        } else {
            context.getString(R.string.office_schedule_range, date(notice.start), date(notice.end))
        }
        val first = context.getString(R.string.office_notif_leave_body, kind, range)
        val body = if (notice.note.isBlank()) first else first + "\n" + notice.note
        val title = notice.ownerName?.let { context.getString(R.string.office_notif_partner_leave_title, it) }
            ?: context.getString(R.string.office_notif_leave_title)
        return title to body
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
            status.leaveKind?.let { leaveTitle(it, status.leaveName) }.orEmpty(),
        )
        DayKind.OFFICE -> context.getString(R.string.office_kind_office)
        DayKind.HOME -> context.getString(R.string.office_kind_home)
        DayKind.OFF -> context.getString(R.string.office_kind_off)
        DayKind.UNSET -> context.getString(R.string.office_kind_unset)
    }

    private fun date(day: LocalDate): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()).format(day)

    private fun WorkMode.labelRes(): Int = when (this) {
        WorkMode.OFFICE -> R.string.office_kind_office
        WorkMode.HOME -> R.string.office_kind_home
        WorkMode.OFF -> R.string.office_kind_off
    }

    private fun LeaveKind.labelRes(): Int = when (this) {
        LeaveKind.ANNUAL -> R.string.office_leave_annual
        LeaveKind.SICK -> R.string.office_leave_sick
        LeaveKind.CASUAL -> R.string.office_leave_casual
        LeaveKind.OTHER -> R.string.office_leave_other
        LeaveKind.BEREAVEMENT -> R.string.office_leave_bereavement
        LeaveKind.EARNED -> R.string.office_leave_earned
    }

    /** The person's own name for an "other" leave that has one, otherwise the kind's name. */
    private fun leaveTitle(kind: LeaveKind, typeName: String): String =
        if (kind == LeaveKind.OTHER && typeName.isNotBlank()) typeName else context.getString(kind.labelRes())
}
