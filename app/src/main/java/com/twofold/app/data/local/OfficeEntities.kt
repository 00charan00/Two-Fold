package com.twofold.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/officePatterns/{uid}`: one person's usual week. The document id is the owner's uid,
 * so [uid] is the primary key. Each day holds `office`, `home` or `off`. [pendingSync] is true from a local write until
 * the server confirms it.
 */
@Entity(tableName = "office_patterns", indices = [Index("coupleId")])
data class OfficePatternEntity(
    @PrimaryKey val uid: String,
    val coupleId: String,
    val mon: String,
    val tue: String,
    val wed: String,
    val thu: String,
    val fri: String,
    val sat: String,
    val sun: String,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/**
 * Local copy of `couples/{coupleId}/officeSchedules/{uid}_{startDate}`: a usual week that starts on [startDate] and can repeat
 * over [repeatWeeks] weeks (1 to 4; the office gives new days every quarter, and one week can have 3 office days, the next 2).
 * [anchorWeek] says which week of the repeat the week containing [startDate] is (0 = the first). Each week is seven letters,
 * Monday first: `o` office, `h` home, `x` off. Weeks after [repeatWeeks] are kept as `xxxxxxx` and ignored.
 */
@Entity(tableName = "office_schedules", indices = [Index("coupleId"), Index("uid")])
data class OfficeScheduleEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val uid: String,
    val startDate: String,
    val repeatWeeks: Int,
    val anchorWeek: Int,
    val w1: String,
    val w2: String,
    val w3: String,
    val w4: String,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/**
 * Local copy of `couples/{coupleId}/officeExceptions/{uid}_{date}`: a one-off change for one person on one day. The id
 * is built from the owner and the date, so there is at most one per person per day. [date] is date-only ISO text.
 */
@Entity(tableName = "office_exceptions", indices = [Index("coupleId"), Index("uid")])
data class OfficeExceptionEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val uid: String,
    val date: String,
    val mode: String,
    val note: String,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/** Local copy of `couples/{coupleId}/holidays/{id}`. Shared by both partners. [date] is date-only ISO text. */
@Entity(tableName = "holidays", indices = [Index("coupleId")])
data class HolidayEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val date: String,
    val name: String,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/** Local copy of `couples/{coupleId}/leaves/{id}`. Dates are date-only ISO text, both ends inclusive. */
@Entity(tableName = "leaves", indices = [Index("coupleId"), Index("uid")])
data class LeaveEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val uid: String,
    val startDate: String,
    val endDate: String,
    val kind: String,
    val note: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
    /** The custom name of an "other" leave. Added in database version 11; older leave has none. */
    @ColumnInfo(defaultValue = "''") val typeName: String = "",
    /** `full`, `first` or `second` (a half day). Added in database version 22; older leave is a full-day leave. */
    @ColumnInfo(defaultValue = "'full'") val part: String = "full",
)

/**
 * Local copy of `couples/{coupleId}/leaveAllowances/{uid}_{year}`: one person's leave entitlement for one calendar year.
 * Amounts are whole hundredths of a day (100 = one day, 50 = a half day). [earned] holds the twelve months of Earned leave
 * credited, January first, as comma-separated amounts. The switches say which leave kinds the person's office has.
 */
@Entity(tableName = "leave_allowances", indices = [Index("coupleId"), Index("uid")])
data class LeaveAllowanceEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val uid: String,
    val year: Int,
    val onAnnual: Boolean,
    val onCasual: Boolean,
    val onSick: Boolean,
    val onBereavement: Boolean,
    val onEarned: Boolean,
    val annual: Int,
    val casual: Int,
    val sick: Int,
    val bereavement: Int,
    val earned: String,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
