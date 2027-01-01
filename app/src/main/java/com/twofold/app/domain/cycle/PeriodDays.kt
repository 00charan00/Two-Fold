package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import java.time.LocalDate

/**
 * Which calendar days belong to a logged period, and the rules for the per-day flow stored on it. This is the single
 * definition used by the calendar, Home, the cycle engine and the fertility estimate.
 *
 * A period with an end date covers start..end. A period that has started but not ended ("open") covers the user's usual
 * period length ([bounds] `openDays`), or up to the last day with recorded flow if that is later, and never more than
 * [OPEN_PERIOD_MAX_DAYS]. Days after today in an open period are only expected, so the calendar shows them as predicted.
 */
object PeriodDays {
    /** An open period can grow to at most this many days (matching [CycleEngine.isOngoing]). */
    const val OPEN_PERIOD_MAX_DAYS = 14

    private fun parse(s: String?) = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** The dates a period covers. [openDays] is the usual period length, used only while the period has no end. */
    fun bounds(p: PeriodRecord, openDays: Int): ClosedRange<LocalDate>? {
        val s = parse(p.start) ?: return null
        val e = if (p.end != null) parse(p.end) ?: return null else {
            val usual = s.plusDays(openDays.coerceIn(1, OPEN_PERIOD_MAX_DAYS) - 1L)
            val lastFlow = p.dailyFlow.keys.mapNotNull(::parse).filter { !it.isBefore(s) }.maxOrNull()
            minOf(maxOf(usual, lastFlow ?: usual), s.plusDays(OPEN_PERIOD_MAX_DAYS - 1L))
        }
        return if (e.isBefore(s)) null else s..e
    }

    /** The furthest an open period could extend (14 days); a closed period's own dates. Used to keep or drop flow. */
    private fun reach(p: PeriodRecord): ClosedRange<LocalDate>? {
        val s = parse(p.start) ?: return null
        val e = if (p.end != null) parse(p.end) ?: return null else s.plusDays(OPEN_PERIOD_MAX_DAYS - 1L)
        return if (e.isBefore(s)) null else s..e
    }

    /** Dates whose flow can be recorded: the period's days, and for an open period any day up to 14 days in, up to [today]. */
    fun editable(p: PeriodRecord, today: LocalDate): ClosedRange<LocalDate>? {
        val b = reach(p) ?: return null
        val limit = if (p.end == null) minOf(b.endInclusive, today) else b.endInclusive
        return if (limit.isBefore(b.start)) null else b.start..limit
    }

    fun flowOn(p: PeriodRecord, date: LocalDate): DailyFlow? =
        p.dailyFlow[date.toString()]?.let { name -> DailyFlow.entries.firstOrNull { it.name == name } }

    /**
     * Drops flow entries for dates that can no longer belong to the period (or whose value isn't a known flow). Entries
     * for dates that remain are kept exactly as they are; nothing is ever moved to another date.
     */
    fun pruned(p: PeriodRecord): PeriodRecord {
        if (p.dailyFlow.isEmpty()) return p
        val b = reach(p)
        val valid = DailyFlow.entries.map { it.name }.toSet()
        val kept = p.dailyFlow.filter { (k, v) -> v in valid && b != null && parse(k)?.let { it in b } == true }
        return if (kept.size == p.dailyFlow.size) p else p.copy(dailyFlow = kept)
    }

    /**
     * The period that ends on [date] when the user taps "Period ended": the latest period that started on or before
     * [date] and no more than 14 days earlier, with its end moved to [date] (longer or shorter than before). Null if none.
     */
    fun endedOn(periods: List<PeriodRecord>, date: LocalDate): PeriodRecord? {
        val p = periods.filter { r -> parse(r.start)?.let { !it.isAfter(date) && !date.isAfter(it.plusDays(OPEN_PERIOD_MAX_DAYS - 1L)) } == true }
            .maxByOrNull { it.start } ?: return null
        return pruned(p.copy(end = date.toString()))
    }

    /** Why [setDay] refused a change. The screen turns this into text from `strings.xml`. */
    enum class DayEditError {
        /** The day has not arrived yet. */
        FUTURE_DAY,
        /** The day is not an editable day of its period. */
        NOT_EDITABLE,
        /** The period's own dates cannot be read. */
        UNREADABLE_PERIOD,
        /** "None" is not a period day: choose how heavy the flow was. */
        NEEDS_FLOW,
    }

    /** Result of [setDay]: the new full list of periods, or an [error] and no change. */
    class DayEdit(val periods: List<PeriodRecord> = emptyList(), val error: DayEditError? = null)

    /** Last day of the period that has actually happened (an open period runs up to [today]). */
    private fun lastDay(p: PeriodRecord, today: LocalDate, openDays: Int): LocalDate? {
        val b = bounds(p, openDays) ?: return null
        return if (p.end == null) minOf(b.endInclusive, today) else b.endInclusive
    }

    /**
     * Marks one day as a period day with [flow], or with a null [flow] makes it not a period day:
     *  - a later day of a period still in progress (within 14 days) just records flow, which extends it to that day;
     *  - a day next to a logged period extends it (and joins two periods if it closes the gap between them);
     *  - a day away from every period starts a new one-day period;
     *  - removing the first or last day shortens the period, removing a middle day splits it, removing the only day deletes it.
     * Days that haven't arrived yet can't be recorded. [openDays] is the usual period length (see [bounds]).
     */
    fun setDay(periods: List<PeriodRecord>, date: LocalDate, flow: DailyFlow?, today: LocalDate, openDays: Int, newId: () -> String): DayEdit {
        if (date.isAfter(today)) return DayEdit(error = DayEditError.FUTURE_DAY)
        val containing = periods.firstOrNull { bounds(it, openDays)?.contains(date) == true }
        if (containing != null) {
            val others = periods.filterNot { it.id == containing.id }
            if (flow != null) {
                val updated = withFlow(containing, date, flow, today) ?: return DayEdit(error = DayEditError.NOT_EDITABLE)
                return DayEdit(others + updated)
            }
            val last = lastDay(containing, today, openDays) ?: return DayEdit(error = DayEditError.UNREADABLE_PERIOD)
            val day = date.toString()
            return DayEdit(
                when {
                    day == containing.start && date == last -> others
                    day == containing.start -> others + pruned(containing.copy(start = date.plusDays(1).toString()))
                    date == last -> others + pruned(containing.copy(end = date.minusDays(1).toString()))
                    else -> {
                        val first = pruned(containing.copy(end = date.minusDays(1).toString()))
                        val secondStart = date.plusDays(1)
                        val secondFlow = flowOn(containing, secondStart)?.takeIf { it != DailyFlow.NONE }
                        val second = pruned(
                            containing.copy(
                                id = newId(), start = secondStart.toString(),
                                flow = secondFlow?.name ?: containing.flow, spotting = secondFlow == DailyFlow.SPOTTING,
                            ),
                        )
                        others + first + second
                    }
                }.sortedBy { it.start },
            )
        }
        // Not currently a period day.
        if (flow == null) return DayEdit(periods)
        if (flow == DailyFlow.NONE) return DayEdit(error = DayEditError.NEEDS_FLOW)
        // A period still in progress grows to this day by recording its flow; it stays open until "Period ended".
        periods.firstOrNull { it.end == null && editable(it, today)?.contains(date) == true }?.let { open ->
            val updated = withFlow(open, date, flow, today) ?: return DayEdit(error = DayEditError.NOT_EDITABLE)
            return DayEdit(periods.map { if (it.id == open.id) updated else it })
        }
        val key = date.toString()
        val prev = periods.firstOrNull { lastDay(it, today, openDays) == date.minusDays(1) }
        val next = periods.firstOrNull { it.start == date.plusDays(1).toString() }
        fun headline(p: PeriodRecord) = p.copy(flow = flow.name, spotting = flow == DailyFlow.SPOTTING)
        val result = when {
            prev != null && next != null && prev.id != next.id -> {
                val end = next.end ?: lastDay(next, today, openDays)?.toString()
                val merged = prev.copy(end = end, dailyFlow = prev.dailyFlow + next.dailyFlow + (key to flow.name))
                periods.filterNot { it.id == prev.id || it.id == next.id } + pruned(merged)
            }
            prev != null -> periods.filterNot { it.id == prev.id } + pruned(prev.copy(end = key, dailyFlow = prev.dailyFlow + (key to flow.name)))
            next != null -> periods.filterNot { it.id == next.id } + pruned(headline(next.copy(start = key, dailyFlow = next.dailyFlow + (key to flow.name))))
            else -> periods + headline(PeriodRecord(newId(), key, key, dailyFlow = mapOf(key to flow.name)))
        }
        return DayEdit(result.sortedBy { it.start })
    }

    /**
     * The day that "Add next day" adds to a finished period: the day after its end, as long as that day has already
     * arrived. Null for a period still in progress (its days are recorded through the flow buttons) and when the next
     * day is still in the future.
     */
    fun nextDayToAdd(p: PeriodRecord, today: LocalDate): LocalDate? {
        val end = parse(p.end) ?: return null
        val next = end.plusDays(1)
        return if (next.isAfter(today)) null else next
    }

    /** Sets (or, with a null [flow], clears) the flow for [date]. Returns null if [date] isn't an editable day of the period. */
    fun withFlow(p: PeriodRecord, date: LocalDate, flow: DailyFlow?, today: LocalDate): PeriodRecord? {
        if (editable(p, today)?.contains(date) != true) return null
        val map = p.dailyFlow.toMutableMap()
        if (flow == null) map.remove(date.toString()) else map[date.toString()] = flow.name
        var out = p.copy(dailyFlow = map)
        // The period's headline flow follows its first day, so existing summaries and exports stay consistent.
        if (date.toString() == p.start && flow != null && flow != DailyFlow.NONE) {
            out = out.copy(flow = flow.name, spotting = flow == DailyFlow.SPOTTING)
        }
        return out
    }
}
