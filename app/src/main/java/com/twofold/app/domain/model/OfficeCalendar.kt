package com.twofold.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** How the combined office calendar is laid out. */
enum class CalendarView { MONTH, WEEK, AGENDA }

/** Whose schedule the calendar shows. */
enum class PeopleFilter { BOTH, ME, PARTNER }

/**
 * What the calendar is narrowed down to. [kinds] empty means every kind of day; otherwise only days where a shown person
 * is doing one of those kinds (office, home, off, leave, holiday) stand out (month and week) or are listed (agenda).
 */
data class CalendarFilter(
    val people: PeopleFilter = PeopleFilter.BOTH,
    val kinds: Set<DayKind> = emptySet(),
) {
    val showsMe: Boolean get() = people != PeopleFilter.PARTNER
    val showsPartner: Boolean get() = people != PeopleFilter.ME

    /** True when something narrows the calendar: one person only, or a chosen set of kinds. */
    val isActive: Boolean get() = people != PeopleFilter.BOTH || kinds.isNotEmpty()

    fun toggled(kind: DayKind): CalendarFilter = copy(kinds = if (kind in kinds) kinds - kind else kinds + kind)
}

/** One day of the agenda: what each person is doing. */
data class AgendaDay(val date: LocalDate, val mine: DayStatus, val partners: DayStatus)

object CalendarLogic {
    /** Does a day with these two statuses pass [filter]? Only the shown people count; no chosen kinds means every day passes. */
    fun matches(filter: CalendarFilter, mine: DayStatus, partners: DayStatus): Boolean {
        if (filter.kinds.isEmpty()) return true
        return (filter.showsMe && mine.kind in filter.kinds) || (filter.showsPartner && partners.kind in filter.kinds)
    }

    /** The first day of the week that contains [date], where weeks start on [firstDay] (Monday, Sunday, ...). */
    fun weekStart(date: LocalDate, firstDay: DayOfWeek): LocalDate = date.with(TemporalAdjusters.previousOrSame(firstDay))

    /** The seven dates of the week that starts on [start]. */
    fun weekDays(start: LocalDate): List<LocalDate> = List(7) { start.plusDays(it.toLong()) }

    /**
     * The days from [from] for [days] days (counting [from]) that pass [filter], oldest first. With no kinds chosen that
     * is every day; with kinds chosen, only the days where a shown person is doing one of them.
     */
    fun agenda(board: OfficeBoard, from: LocalDate, days: Int, filter: CalendarFilter): List<AgendaDay> {
        if (days <= 0) return emptyList()
        return OfficeLogic.datesBetween(from, from.plusDays(days - 1L))
            .map { AgendaDay(it, board.mine(it), board.partners(it)) }
            .filter { matches(filter, it.mine, it.partners) }
    }
}
