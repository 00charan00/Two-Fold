package com.twofold.app.domain

import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.OfficeBoard
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The optional office notifications this device shows. Kept on the device (not synced): each phone decides for itself
 * whether it wants to be nudged.
 */
data class OfficeReminderSettings(
    /** "Your leave starts tomorrow" (and your partner's), the evening before a block of leave begins. */
    val leaveReminders: Boolean = true,
    /** "Office day today" / "Work-from-home day today", each working morning at [morningMinuteOfDay]. Off by default. */
    val morningReminder: Boolean = false,
    /** Minutes after midnight, local time. */
    val morningMinuteOfDay: Int = DEFAULT_MORNING_MINUTE,
    /** "Holiday tomorrow": the evening before a holiday, the important dates of the office calendar. */
    val holidayReminders: Boolean = true,
    /** "Your partner changed their schedule", when a change by your partner arrives on this phone. */
    val scheduleChangeAlerts: Boolean = true,
) {
    /** True when any of the notifications is on (so the permission guidance is worth showing). */
    val anyEnabled: Boolean get() = needsAlarm || scheduleChangeAlerts

    /** True when a notification is tied to a time of day, so an alarm has to be armed for it. */
    val needsAlarm: Boolean get() = leaveReminders || morningReminder || holidayReminders

    /** The same settings with an out-of-range time pulled back to a valid minute of the day. */
    fun normalized(): OfficeReminderSettings = copy(morningMinuteOfDay = morningMinuteOfDay.coerceIn(0, MINUTES_PER_DAY - 1))

    companion object {
        const val DEFAULT_MORNING_MINUTE = 8 * 60
        const val MINUTES_PER_DAY = 24 * 60
    }
}

/** One notification that is due now, with everything needed to word it. */
sealed interface OfficeNotice {
    /** Stable identity: the same event always has the same key, so it is shown at most once. */
    val key: String

    data class LeaveTomorrow(
        override val key: String,
        val kind: LeaveKind,
        val start: LocalDate,
        val end: LocalDate,
        val note: String,
        /** The leave's own name when it is an "other" leave that has one. */
        val typeName: String = "",
        /** The partner's name when this is the partner's leave; null for the signed-in person's own leave. */
        val ownerName: String? = null,
    ) : OfficeNotice

    /**
     * A company or public holiday starts tomorrow. [ownerName] is the partner's name when it is the partner's holiday
     * (they work at a different office); null for the signed-in person's own holiday.
     */
    data class HolidayTomorrow(
        override val key: String,
        val date: LocalDate,
        val name: String,
        val ownerName: String? = null,
    ) : OfficeNotice

    data class Morning(
        override val key: String,
        val date: LocalDate,
        val mine: DayStatus,
        /** The partner's status the same day, or null when we do not know it (no usual week saved, or not paired yet). */
        val partner: DayStatus?,
        val partnerName: String?,
    ) : OfficeNotice
}

/**
 * What to do right now: show [due] immediately, then wake up again at [nextWakeUp] (null when nothing is enabled, so
 * no alarm is needed).
 */
data class OfficePlan(val due: List<OfficeNotice>, val nextWakeUp: Instant?)

/**
 * Decides which office notifications are due and when to look again. Pure: no clock, no device, so every rule below is
 * unit-tested. The scheduler runs it, shows what is due, remembers the keys, and arms one alarm for [OfficePlan.nextWakeUp].
 */
object OfficeReminderPlanner {
    /** Evening before leave starts at which the heads-up is shown. */
    val LEAVE_NOTICE_TIME: LocalTime = LocalTime.of(18, 0)

    /** A morning notification that was missed (phone off, Doze) is still worth showing for this long, then dropped. */
    const val MORNING_GRACE_HOURS = 3L

    /** How far ahead working mornings are looked for. The scheduler also wakes up at this horizon to look again. */
    const val LOOKAHEAD_DAYS = 30L

    fun plan(
        board: OfficeBoard,
        settings: OfficeReminderSettings,
        now: Instant,
        zone: ZoneId,
        alreadyNotified: Set<String>,
    ): OfficePlan {
        if (!settings.needsAlarm) return OfficePlan(emptyList(), null)
        val me = board.meUid
        val today = now.atZone(zone).toLocalDate()
        val due = ArrayList<OfficeNotice>()
        val upcoming = ArrayList<Instant>()

        // Until we know who "me" is, nothing can be said; look again at the horizon (the app also re-plans on every change).
        if (me != null) {
            if (settings.leaveReminders) {
                leaveNotices(board, me, null, today, now, zone, alreadyNotified, due, upcoming)
                board.partnerUid?.let { partner ->
                    leaveNotices(board, partner, board.partnerName ?: "", today, now, zone, alreadyNotified, due, upcoming)
                }
            }
            if (settings.holidayReminders) {
                holidayNotices(board, me, null, today, now, zone, alreadyNotified, due, upcoming)
                board.partnerUid?.let { partner ->
                    holidayNotices(board, partner, board.partnerName ?: "", today, now, zone, alreadyNotified, due, upcoming)
                }
            }
            if (settings.morningReminder) morningNotices(board, settings, today, now, zone, alreadyNotified, due, upcoming)
        }

        val horizon = today.plusDays(LOOKAHEAD_DAYS).atTime(0, 5).atZone(zone).toInstant()
        val next = (upcoming + horizon).filter { it.isAfter(now) }.minOrNull() ?: horizon
        return OfficePlan(due, next)
    }

    /** Leave of [uid] (the signed-in person when [ownerName] is null, otherwise the partner called [ownerName]). */
    private fun leaveNotices(
        board: OfficeBoard,
        uid: String,
        ownerName: String?,
        today: LocalDate,
        now: Instant,
        zone: ZoneId,
        notified: Set<String>,
        due: MutableList<OfficeNotice>,
        upcoming: MutableList<Instant>,
    ) {
        for (leave in board.leavesOf(uid)) {
            // Only leave that has not started yet; once it has begun, "starts tomorrow" would be wrong.
            if (!leave.startDate.isAfter(today)) continue
            val key = leaveKey(leave.id, leave.startDate)
            if (key in notified) continue
            val trigger = leave.startDate.minusDays(1).atTime(LEAVE_NOTICE_TIME).atZone(zone).toInstant()
            // Leave you just added after the notice time has passed needs no nudge: you obviously know about it.
            if (!leave.createdAt.isBefore(trigger)) continue
            if (now.isBefore(trigger)) {
                upcoming += trigger
            } else {
                due += OfficeNotice.LeaveTomorrow(
                    key, leave.kind, leave.startDate, leave.endDate, leave.note, leave.typeName, ownerName?.ifBlank { null },
                )
            }
        }
    }

    /**
     * Holidays of [uid] that have not started yet get a heads-up the evening before, like leave does ([ownerName] is null
     * for the signed-in person's own holidays, otherwise the partner's name).
     */
    private fun holidayNotices(
        board: OfficeBoard,
        uid: String,
        ownerName: String?,
        today: LocalDate,
        now: Instant,
        zone: ZoneId,
        notified: Set<String>,
        due: MutableList<OfficeNotice>,
        upcoming: MutableList<Instant>,
    ) {
        for (holiday in board.holidaysOf(uid)) {
            if (!holiday.date.isAfter(today)) continue
            val key = holidayKey(holiday.id, holiday.date)
            if (key in notified) continue
            val trigger = holiday.date.minusDays(1).atTime(LEAVE_NOTICE_TIME).atZone(zone).toInstant()
            // A holiday added after the notice time has passed needs no nudge: whoever added it knows (and the app told the other).
            if (!holiday.updatedAt.isBefore(trigger)) continue
            if (now.isBefore(trigger)) {
                upcoming += trigger
            } else {
                due += OfficeNotice.HolidayTomorrow(key, holiday.date, holiday.name, ownerName?.ifBlank { null })
            }
        }
    }

    private fun morningNotices(
        board: OfficeBoard,
        settings: OfficeReminderSettings,
        today: LocalDate,
        now: Instant,
        zone: ZoneId,
        notified: Set<String>,
        due: MutableList<OfficeNotice>,
        upcoming: MutableList<Instant>,
    ) {
        val time = LocalTime.of(settings.morningMinuteOfDay / 60, settings.morningMinuteOfDay % 60)
        for (offset in 0..LOOKAHEAD_DAYS) {
            val date = today.plusDays(offset)
            val key = morningKey(date)
            if (key in notified) continue
            val mine = board.mine(date)
            // Only days you actually work somewhere: no "good morning" on a weekend, holiday or leave day.
            if (mine.kind != DayKind.OFFICE && mine.kind != DayKind.HOME) continue
            val trigger = date.atTime(time).atZone(zone).toInstant()
            when {
                now.isBefore(trigger) -> {
                    upcoming += trigger
                    return // later mornings are armed one at a time, after this one fires
                }
                now.isBefore(trigger.plusSeconds(MORNING_GRACE_HOURS * 3600)) -> {
                    val partner = board.partners(date).takeIf { it.kind != DayKind.UNSET }
                    due += OfficeNotice.Morning(key, date, mine, partner, board.partnerName)
                }
            }
        }
    }

    fun leaveKey(leaveId: String, start: LocalDate) = "leave:$leaveId:$start"

    fun morningKey(date: LocalDate) = "morning:$date"

    fun holidayKey(holidayId: String, date: LocalDate) = "holiday:$holidayId:$date"
}
