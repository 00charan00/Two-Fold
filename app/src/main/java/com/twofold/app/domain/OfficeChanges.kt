package com.twofold.app.domain

import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.WorkMode
import java.time.DayOfWeek
import java.time.LocalDate

/** What kind of record changed. */
enum class ChangeTopic { USUAL_WEEK, DAY, LEAVE, HOLIDAY }

/** How it changed. */
enum class ChangeAction { ADDED, CHANGED, REMOVED }

/**
 * One thing that changed in your partner's schedule (or in the shared holidays) since this phone last looked. [date] is
 * the day it is about (the first day, for leave); null for the usual week. [detail] is the new mode, leave name or holiday
 * name, ready to show; for a removal it describes what was removed.
 */
data class ScheduleChange(
    val topic: ChangeTopic,
    val action: ChangeAction,
    val date: LocalDate?,
    val detail: String,
    /** For a one-day change: the new mode (null when removed, or for other topics). */
    val mode: WorkMode? = null,
    /** For leave: its end date. */
    val endDate: LocalDate? = null,
    val leaveKind: LeaveKind? = null,
)

/**
 * One remembered record: [key] identifies it ("exc|2027-03-03", "leave|<id>", "hol|<id>", "week"), [value] is everything
 * that, if it differs, counts as a change, and [until] is the last day it matters (the day itself, or a leave's last day;
 * null for the usual week, which always matters).
 */
data class ChangeEntry(val key: String, val value: String, val until: LocalDate?, val change: ScheduleChange)

/** What changed, and the picture to remember for the next comparison. */
data class ChangeReport(val snapshot: Map<String, ChangeEntry>, val changes: List<ScheduleChange>)

/**
 * Notices when your partner changes their schedule. Each phone remembers a picture ("snapshot") of the partner's usual
 * week, their one-day changes and leave from today on, and the holidays the partner added; comparing it with the current
 * data gives the changes. Pure, so the rules below are unit-tested; the scheduler stores the snapshot and shows the result.
 *
 * What it deliberately does not report: the very first look (there is nothing to compare with, and nothing is "new" to
 * someone who just installed the app), anything in the past, and the signed-in person's own edits.
 */
object OfficeChangeDetector {
    /** Longest list of changes shown in one notification; the rest are counted. */
    const val MAX_LISTED = 4

    fun snapshotOf(board: OfficeBoard, today: LocalDate): Map<String, ChangeEntry> {
        val me = board.meUid
        val partner = board.partnerUid
        val result = LinkedHashMap<String, ChangeEntry>()

        board.patternOf(partner)?.let { pattern ->
            val value = DayOfWeek.entries.joinToString(",") { pattern.modeOn(it).name }
            result["week"] = ChangeEntry("week", value, null, ScheduleChange(ChangeTopic.USUAL_WEEK, ChangeAction.CHANGED, null, ""))
        }
        // The partner's quarter schedules (a usual week that starts on a date and can alternate): any change is "their usual week".
        val periods = board.periodsOf(partner)
        if (periods.isNotEmpty()) {
            val value = periods.joinToString(";") { p ->
                "${p.startDate}|${p.anchorWeek}|" + p.weeks.joinToString("/") { week ->
                    DayOfWeek.entries.joinToString("") { day -> (week[day] ?: WorkMode.OFF).name.take(1) }
                }
            }
            result["schedules"] = ChangeEntry("schedules", value, null, ScheduleChange(ChangeTopic.USUAL_WEEK, ChangeAction.CHANGED, null, ""))
        }
        for (leave in board.leavesOf(partner)) {
            if (leave.endDate.isBefore(today)) continue
            val key = "leave|${leave.id}"
            val value = "${leave.startDate}|${leave.endDate}|${leave.kind}|${leave.typeName}|${leave.part}"
            result[key] = ChangeEntry(
                key, value, leave.endDate,
                ScheduleChange(
                    ChangeTopic.LEAVE, ChangeAction.CHANGED, leave.startDate, leave.typeName,
                    endDate = leave.endDate, leaveKind = leave.kind,
                ),
            )
        }
        for (holiday in board.holidays) {
            if (holiday.date.isBefore(today) || holiday.createdBy == me) continue
            val key = "hol|${holiday.id}"
            result[key] = ChangeEntry(
                key, "${holiday.date}|${holiday.name}", holiday.date,
                ScheduleChange(ChangeTopic.HOLIDAY, ChangeAction.CHANGED, holiday.date, holiday.name),
            )
        }
        for (exception in board.exceptionsOf(partner)) {
            if (exception.date.isBefore(today)) continue
            val key = "exc|${exception.date}"
            result[key] = ChangeEntry(
                key, "${exception.mode}|${exception.note}", exception.date,
                ScheduleChange(ChangeTopic.DAY, ChangeAction.CHANGED, exception.date, exception.note, mode = exception.mode),
            )
        }
        return result
    }

    /**
     * Compares [previous] with what the board holds now. [previous] null means "never looked": nothing is reported, the
     * current picture is simply remembered. A removed record is only reported while it is still today or later (a day that
     * has passed dropping off the picture is not a change). Changes come out in date order, usual-week changes first.
     */
    fun detect(previous: Map<String, ChangeEntry>?, board: OfficeBoard, today: LocalDate): ChangeReport {
        val current = snapshotOf(board, today)
        if (previous == null) return ChangeReport(current, emptyList())

        val changes = ArrayList<ScheduleChange>()
        for ((key, entry) in current) {
            val before = previous[key]
            when {
                before == null -> changes += entry.change.copy(action = ChangeAction.ADDED)
                before.value != entry.value -> changes += entry.change.copy(action = ChangeAction.CHANGED)
            }
        }
        for ((key, entry) in previous) {
            if (key in current) continue
            // Something that has simply finished (its last day has passed) dropping off the picture is not a change. A leave
            // that is still running stays in the picture until its last day, so a missing one really was cancelled.
            val until = entry.until
            if (until != null && until.isBefore(today)) continue
            changes += entry.change.copy(action = ChangeAction.REMOVED)
        }
        val ordered = changes.sortedWith(compareBy<ScheduleChange>({ it.topic != ChangeTopic.USUAL_WEEK }, { it.date ?: LocalDate.MIN }))
        return ChangeReport(current, ordered)
    }
}
