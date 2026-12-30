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
)
