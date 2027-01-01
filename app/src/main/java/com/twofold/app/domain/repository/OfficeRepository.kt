package com.twofold.app.domain.repository

import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveAllowance
import com.twofold.app.domain.model.LeaveAllowanceEdit
import com.twofold.app.domain.model.LeaveEdit
import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.PatternPeriodEdit
import com.twofold.app.domain.model.WeeklyPattern
import com.twofold.app.domain.model.WorkMode
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The couple's office schedules. Reads come from the local database and update live; writes are saved locally at once
 * (`pendingSync`) and synchronised in the background. Both partners' data is readable. Patterns, one-day exceptions,
 * leave and holidays can only be changed for the signed-in person (the security rules enforce this too): you work at
 * different offices, so each holiday belongs to whoever added it.
 * Failures carry a [com.twofold.app.domain.model.OfficeException].
 */
interface OfficeRepository {
    /** Every saved pattern, keyed by the owner's uid. A person without an entry has not set a pattern yet. */
    fun observePatterns(): Flow<Map<String, WeeklyPattern>>

    /** Everyone's quarter schedules (a usual week that starts on a date and can alternate over several weeks). */
    fun observeSchedules(): Flow<List<PatternPeriod>>

    fun observeExceptions(): Flow<List<DayException>>

    fun observeHolidays(): Flow<List<Holiday>>

    fun observeLeaves(): Flow<List<Leave>>

    /** Everyone's yearly leave allowances (one per person per year). */
    fun observeAllowances(): Flow<List<LeaveAllowance>>

    /** Saves the signed-in person's usual week. A no-op change writes nothing. */
    suspend fun savePattern(modes: Map<DayOfWeek, WorkMode>): Result<Unit>

    /**
     * Saves one of the signed-in person's quarter schedules. [replacing] is the start date of the schedule being edited (null
     * when adding): changing the start date moves it, and it is refused with `ScheduleStartTaken` if another of my schedules
     * already starts on the new date. A no-op edit writes nothing.
     */
    suspend fun saveSchedule(edit: PatternPeriodEdit, replacing: LocalDate? = null): Result<Unit>

    /** Removes my quarter schedule that starts on [startDate]. */
    suspend fun deleteSchedule(startDate: LocalDate): Result<Unit>

    /** Sets (creates or changes) the signed-in person's exception for [date]. */
    suspend fun setException(date: LocalDate, mode: WorkMode, note: String): Result<Unit>

    /** Removes the signed-in person's exception for [date]; succeeds when there is none. */
    suspend fun clearException(date: LocalDate): Result<Unit>

    /** Returns the new holiday's ID. */
    suspend fun addHoliday(date: LocalDate, name: String): Result<String>

    suspend fun updateHoliday(id: String, date: LocalDate, name: String): Result<Unit>

    suspend fun deleteHoliday(id: String): Result<Unit>

    /** Returns the new leave's ID. Fails with `LeaveOverlaps` if it overlaps the person's other leave. */
    suspend fun addLeave(edit: LeaveEdit): Result<String>

    suspend fun updateLeave(id: String, edit: LeaveEdit): Result<Unit>

    suspend fun deleteLeave(id: String): Result<Unit>

    /**
     * Saves the signed-in person's leave allowance for [year] (their switches, typed days and Earned months). A no-op change
     * writes nothing. Nothing carries over from a previous year: each year's numbers are typed in.
     */
    suspend fun saveAllowance(year: Int, edit: LeaveAllowanceEdit): Result<Unit>
}
