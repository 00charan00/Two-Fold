package com.twofold.app.data.backup

import com.twofold.app.data.local.BucketItemEntity
import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.local.HolidayEntity
import com.twofold.app.data.local.ImportantDateEntity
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
 * Describes one kind of record in a backup: which local table it comes from, which column is its id, how to build the
 * local entity from a record, and the rules that decide whether a record may be restored by the person doing the restore.
 * The [name] is the Room table name and also the key in the file. Adding a new module means adding an entry to
 * [BackupTables.all], in an order where a record's parent comes before it, plus a case in `BackupService.target`.
 */
data class BackupTable(
    val name: String,
    /** The column that holds the record's id (the document id in Firestore). */
    val idColumn: String,
    /** Builds the entity from a record. Throws [BackupException.Malformed] naming the column when a value is wrong. */
    val build: (RowReader) -> Any,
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

    private val core: List<BackupTable> = listOf(
        BackupTable(
            "trips", "id", reassign = shared,
            build = { r ->
                TripEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), name = r.str("name"), destination = r.str("destination"),
                    startDate = r.str("startDate"), endDate = r.str("endDate"), notes = r.str("notes"),
                    status = r.str("status", "upcoming"), createdBy = r.str("createdBy"), createdAtMs = r.long("createdAtMs"),
                    updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "reminders", "id", hasScope = true, reassign = scoped,
            build = { r ->
                ReminderEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), scope = r.str("scope"), ownerUid = r.str("ownerUid"),
                    title = r.str("title"), description = r.str("description"), dueAtMs = r.long("dueAtMs"),
                    anchorAtMs = r.long("anchorAtMs"), recurrenceUnit = r.str("recurrenceUnit"),
                    recurrenceInterval = r.int("recurrenceInterval"), remindBeforeMinutes = r.int("remindBeforeMinutes"),
                    completed = r.bool("completed"), completedAtMs = r.longOrNull("completedAtMs"),
                    createdBy = r.str("createdBy"), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"),
                    pendingSync = false,
                )
            },
        ),
        BackupTable(
            "bucket_items", "id", hasScope = true, reassign = scoped,
            build = { r ->
                BucketItemEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), scope = r.str("scope"), ownerUid = r.str("ownerUid"),
                    kind = r.str("kind"), title = r.str("title"), description = r.str("description"), notes = r.str("notes"),
                    category = r.str("category"), priority = r.str("priority"), targetDate = r.strOrNull("targetDate"),
                    completed = r.bool("completed"), completedAtMs = r.longOrNull("completedAtMs"),
                    createdBy = r.str("createdBy"), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"),
                    pendingSync = false,
                )
            },
        ),
        BackupTable(
            "places", "id", hasScope = true, reassign = scoped,
            build = { r ->
                PlaceEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), scope = r.str("scope", "shared"),
                    ownerUid = r.str("ownerUid", ""), name = r.str("name"), category = r.str("category"), area = r.str("area"),
                    address = r.str("address"), mapLink = r.str("mapLink", ""), notes = r.str("notes"), status = r.str("status"),
                    plannedOn = r.strOrNull("plannedOn"), visitedOn = r.strOrNull("visitedOn"), rating = r.int("rating"),
                    favourite = r.bool("favourite"), createdBy = r.str("createdBy"), createdAtMs = r.long("createdAtMs"),
                    updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "watch_items", "id", hasScope = true, reassign = scoped,
            build = { r ->
                WatchItemEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), scope = r.str("scope"), ownerUid = r.str("ownerUid"),
                    title = r.str("title"), type = r.str("type"), genre = r.str("genre"), language = r.str("language"),
                    platform = r.str("platform"), releaseYear = r.intOrNull("releaseYear"), description = r.str("description"),
                    notes = r.str("notes"), status = r.str("status"), rating = r.int("rating"),
                    watchedOn = r.strOrNull("watchedOn"), createdBy = r.str("createdBy"), createdAtMs = r.long("createdAtMs"),
                    updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "subscriptions", "id", memberColumns = listOf("paidBy"), reassign = shared,
            build = { r ->
                SubscriptionEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), name = r.str("name"), amountMinor = r.long("amountMinor"),
                    currency = r.str("currency"), frequency = r.str("frequency"), customEvery = r.int("customEvery"),
                    customUnit = r.str("customUnit"), billingAnchor = r.str("billingAnchor"), nextBilling = r.str("nextBilling"),
                    category = r.str("category"), paymentMethod = r.str("paymentMethod"), paidBy = r.str("paidBy"),
                    notes = r.str("notes"), status = r.str("status"), cancelledOn = r.strOrNull("cancelledOn"),
                    lastRenewedOn = r.strOrNull("lastRenewedOn"), createdBy = r.str("createdBy"),
                    createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "important_dates", "id", reassign = shared,
            build = { r ->
                ImportantDateEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), kind = r.str("kind"), title = r.str("title"),
                    date = r.str("date"), yearly = r.bool("yearly"), createdBy = r.str("createdBy"),
                    createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "love_notes", "authorUid", ownerColumn = "authorUid",
            build = { r ->
                com.twofold.app.data.local.LoveNoteEntity(
                    authorUid = r.str("authorUid"), coupleId = r.str("coupleId"), text = r.str("text"),
                    createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"),
                    heartedAtMs = r.longOrNull("heartedAtMs"), pendingSync = false,
                )
            },
        ),
        // Saved logins are copied as the scrambled text they are stored as: the backup never holds a readable password.
        BackupTable(
            "vault_entries", "id", ownerColumn = "ownerUid",
            build = { r ->
                com.twofold.app.data.local.VaultEntryEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), ownerUid = r.str("ownerUid"), keyId = r.str("keyId"),
                    cipher = r.str("cipher"), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"),
                    pendingSync = false,
                )
            },
        ),
        // A holiday belongs to the person who added it (you work at different offices): a restore brings back only yours.
        BackupTable(
            "holidays", "id", ownerColumn = "createdBy",
            build = { r ->
                HolidayEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), date = r.str("date"), name = r.str("name"),
                    createdBy = r.str("createdBy"), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"),
                    pendingSync = false,
                )
            },
        ),
        BackupTable(
            "packing_templates", "id", reassign = shared,
            build = { r ->
                PackingTemplateEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), name = r.str("name"), itemsText = r.str("itemsText"),
                    createdBy = r.str("createdBy"), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"),
                    pendingSync = false,
                )
            },
        ),
        BackupTable(
            "itinerary_items", "id", parent = "trips" to "tripId", reassign = shared,
            build = { r ->
                ItineraryItemEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), tripId = r.str("tripId"), date = r.str("date"),
                    time = r.strOrNull("time"), title = r.str("title"), place = r.str("place"), notes = r.str("notes"),
                    endTime = r.strOrNull("endTime"), position = r.int("position", 0), createdBy = r.str("createdBy"),
                    createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "packing_items", "id", parent = "trips" to "tripId", reassign = shared,
            build = { r ->
                PackingItemEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), tripId = r.str("tripId"), name = r.str("name"),
                    packed = r.bool("packed"), category = r.str("category", "other"), createdBy = r.str("createdBy"),
                    createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "expenses", "id", parent = "trips" to "tripId", memberColumns = listOf("paidBy"), reassign = shared,
            build = { r ->
                ExpenseEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), tripId = r.str("tripId"), title = r.str("title"),
                    amountMinor = r.long("amountMinor"), paidBy = r.str("paidBy"), split = r.str("split"),
                    category = r.str("category"), date = r.str("date"), notes = r.str("notes", ""),
                    createdBy = r.str("createdBy"), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"),
                    pendingSync = false,
                )
            },
        ),
        BackupTable(
            "trip_budgets", "tripId", parent = "trips" to "tripId", reassign = shared,
            build = { r ->
                TripBudgetEntity(
                    tripId = r.str("tripId"), coupleId = r.str("coupleId"), currency = r.str("currency"),
                    budgetMinor = r.longOrNull("budgetMinor"), createdBy = r.str("createdBy"),
                    createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "office_patterns", "uid", ownerColumn = "uid",
            build = { r ->
                OfficePatternEntity(
                    uid = r.str("uid"), coupleId = r.str("coupleId"), mon = r.str("mon"), tue = r.str("tue"), wed = r.str("wed"),
                    thu = r.str("thu"), fri = r.str("fri"), sat = r.str("sat"), sun = r.str("sun"),
                    updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "office_exceptions", "id", ownerColumn = "uid",
            build = { r ->
                OfficeExceptionEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), uid = r.str("uid"), date = r.str("date"),
                    mode = r.str("mode"), note = r.str("note"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "leaves", "id", ownerColumn = "uid",
            build = { r ->
                LeaveEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), uid = r.str("uid"), startDate = r.str("startDate"),
                    endDate = r.str("endDate"), kind = r.str("kind"), note = r.str("note"), createdAtMs = r.long("createdAtMs"),
                    updatedAtMs = r.long("updatedAtMs"), pendingSync = false, typeName = r.str("typeName", ""),
                    part = r.str("part", "full"),
                )
            },
        ),
        // A person's quarter schedules (a usual week that starts on a date and can alternate). A backup made before them has none.
        BackupTable(
            "office_schedules", "id", ownerColumn = "uid",
            build = { r ->
                com.twofold.app.data.local.OfficeScheduleEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), uid = r.str("uid"), startDate = r.str("startDate"),
                    repeatWeeks = r.int("repeatWeeks"), anchorWeek = r.int("anchorWeek"), w1 = r.str("w1"), w2 = r.str("w2"),
                    w3 = r.str("w3"), w4 = r.str("w4"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        // A person's yearly leave allowance (added with half days and the leave balance). A backup made before it simply has none.
        BackupTable(
            "leave_allowances", "id", ownerColumn = "uid",
            build = { r ->
                com.twofold.app.data.local.LeaveAllowanceEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), uid = r.str("uid"), year = r.int("year"),
                    onAnnual = r.bool("onAnnual"), onCasual = r.bool("onCasual"), onSick = r.bool("onSick"),
                    onBereavement = r.bool("onBereavement"), onEarned = r.bool("onEarned"),
                    annual = r.int("annual"), casual = r.int("casual"), sick = r.int("sick"), bereavement = r.int("bereavement"),
                    earned = r.str("earned"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
    )

    /** Added with the period and health records. A backup made before them simply has none of these tables. */
    private val health: List<BackupTable> = listOf(
        BackupTable(
            "periods", "id", ownerColumn = "ownerUid",
            build = { r ->
                com.twofold.app.data.local.PeriodEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), ownerUid = r.str("ownerUid"), start = r.str("start"),
                    end = r.strOrNull("end"), flow = r.str("flow"), spotting = r.bool("spotting"), notes = r.str("notes"),
                    dailyFlow = r.str("dailyFlow", ""), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"),
                    pendingSync = false,
                )
            },
        ),
        BackupTable(
            "cycle_settings", "ownerUid", ownerColumn = "ownerUid",
            build = { r ->
                com.twofold.app.data.local.CycleSettingsEntity(
                    ownerUid = r.str("ownerUid"), coupleId = r.str("coupleId"), avgCycleLength = r.int("avgCycleLength"),
                    avgPeriodLength = r.int("avgPeriodLength"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                    // Backups made before safe days were shared have no such column: off.
                    safeDays = r.bool("safeDays", false),
                )
            },
        ),
        BackupTable(
            "weights", "id", ownerColumn = "ownerUid",
            build = { r ->
                com.twofold.app.data.local.WeightEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), ownerUid = r.str("ownerUid"), date = r.str("date"),
                    kg = r.float("kg"), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "heights", "id", ownerColumn = "ownerUid",
            build = { r ->
                com.twofold.app.data.local.HeightEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), ownerUid = r.str("ownerUid"), date = r.str("date"),
                    cm = r.float("cm"), createdAtMs = r.long("createdAtMs"), updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "medications", "id", ownerColumn = "ownerUid",
            build = { r ->
                com.twofold.app.data.local.MedicationEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), ownerUid = r.str("ownerUid"), name = r.str("name"),
                    dosage = r.str("dosage"), time = r.str("time"), startDate = r.str("startDate"), endDate = r.strOrNull("endDate"),
                    repeat = r.str("repeat"), notes = r.str("notes"), createdAtMs = r.long("createdAtMs"),
                    updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
        BackupTable(
            "medication_logs", "id", ownerColumn = "ownerUid", parent = "medications" to "medicationId",
            build = { r ->
                com.twofold.app.data.local.MedicationLogEntity(
                    id = r.str("id"), coupleId = r.str("coupleId"), ownerUid = r.str("ownerUid"), medicationId = r.str("medicationId"),
                    date = r.str("date"), status = r.str("status"), time = r.str("time"), createdAtMs = r.long("createdAtMs"),
                    updatedAtMs = r.long("updatedAtMs"), pendingSync = false,
                )
            },
        ),
    )

    /** In restore order: parents before the records that point at them. */
    val all: List<BackupTable> = core + health

    fun byName(name: String): BackupTable? = all.firstOrNull { it.name == name }
}
