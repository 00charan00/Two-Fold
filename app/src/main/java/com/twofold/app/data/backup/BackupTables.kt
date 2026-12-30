package com.twofold.app.data.backup

import com.twofold.app.data.local.BucketItemEntity
import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.local.HolidayEntity
import com.twofold.app.data.local.ItineraryItemEntity
import com.twofold.app.data.local.LeaveEntity
import com.twofold.app.data.local.OfficeExceptionEntity
import com.twofold.app.data.local.OfficePatternEntity
import com.twofold.app.data.local.PackingItemEntity
import com.twofold.app.data.local.PackingTemplateEntity
import com.twofold.app.data.local.PlaceEntity
import com.twofold.app.data.local.ReminderEntity
import com.twofold.app.data.local.SubscriptionEntity
import com.twofold.app.data.local.TripBudgetEntity
import com.twofold.app.data.local.TripEntity
import com.twofold.app.data.local.WatchItemEntity

/**
 * Describes one kind of record in a backup: which local table it comes from, which column is its id, and the rules that
 * decide whether a record may be restored by the person doing the restore. The [name] is the Room table name and also
 * the key in the file. Adding a new module means adding a line to [BackupTables.all], in an order where a record's parent
 * comes before it.
 */
data class BackupTable(
    val name: String,
    val entity: Class<*>,
    /** The column that holds the record's id (the document id in Firestore). */
    val idColumn: String,
    /** A column holding the person the record belongs to. Records of the other partner are skipped (their own to restore). */
    val ownerColumn: String? = null,
    /** True for records that have a `scope` column: a `personal` one must belong to the person restoring. */
    val hasScope: Boolean = false,
    /** (parent table, column holding the parent's id). A record whose parent is neither here nor in the file is skipped. */
    val parent: Pair<String, String>? = null,
    /** Columns that must hold the uid of one of the two partners. */
    val memberColumns: List<String> = emptyList(),
    /** Columns replaced with the restoring person's uid, because the server only accepts records created by the signed-in user. */
    val reassign: List<String> = emptyList(),
)

object BackupTables {
    private val shared = listOf("createdBy")
    private val scoped = listOf("createdBy", "ownerUid")

    /** In restore order: parents before the records that point at them. */
    val all: List<BackupTable> = listOf(
        BackupTable("trips", TripEntity::class.java, "id", reassign = shared),
        BackupTable("reminders", ReminderEntity::class.java, "id", hasScope = true, reassign = scoped),
        BackupTable("bucket_items", BucketItemEntity::class.java, "id", hasScope = true, reassign = scoped),
        BackupTable("places", PlaceEntity::class.java, "id", hasScope = true, reassign = scoped),
        BackupTable("watch_items", WatchItemEntity::class.java, "id", hasScope = true, reassign = scoped),
        BackupTable("subscriptions", SubscriptionEntity::class.java, "id", memberColumns = listOf("paidBy"), reassign = shared),
        BackupTable("holidays", HolidayEntity::class.java, "id", reassign = shared),
        BackupTable("packing_templates", PackingTemplateEntity::class.java, "id", reassign = shared),
        BackupTable("itinerary_items", ItineraryItemEntity::class.java, "id", parent = "trips" to "tripId", reassign = shared),
        BackupTable("packing_items", PackingItemEntity::class.java, "id", parent = "trips" to "tripId", reassign = shared),
        BackupTable(
            "expenses", ExpenseEntity::class.java, "id", parent = "trips" to "tripId",
            memberColumns = listOf("paidBy"), reassign = shared,
        ),
        BackupTable("trip_budgets", TripBudgetEntity::class.java, "tripId", parent = "trips" to "tripId", reassign = shared),
        BackupTable("office_patterns", OfficePatternEntity::class.java, "uid", ownerColumn = "uid"),
        BackupTable("office_exceptions", OfficeExceptionEntity::class.java, "id", ownerColumn = "uid"),
        BackupTable("leaves", LeaveEntity::class.java, "id", ownerColumn = "uid"),
    )

    fun byName(name: String): BackupTable? = all.firstOrNull { it.name == name }
}
