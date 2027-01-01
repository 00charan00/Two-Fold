package com.twofold.app.data.backup

import com.twofold.app.data.local.BucketItemEntity
import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.local.HolidayEntity
import com.twofold.app.data.local.ItineraryItemEntity
import com.twofold.app.data.local.LeaveEntity
import com.twofold.app.data.local.OfficeExceptionEntity
import com.twofold.app.data.local.PackingItemEntity
import com.twofold.app.data.local.PackingTemplateEntity
import com.twofold.app.data.local.PlaceEntity
import com.twofold.app.data.local.ReminderEntity
import com.twofold.app.data.local.SubscriptionEntity
import com.twofold.app.data.local.TripBudgetEntity
import com.twofold.app.data.local.TripEntity
import com.twofold.app.data.local.WatchItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupTest {
    private val me = "alice"
    private val partner = "bob"
    private val couple = "couple1"
    private val members = setOf(me, partner)

    // ---- one sample of every entity. The rows are made by reflection over the entity's fields (test code only), so a column
    // that a builder forgets to read shows up as a difference in the round trip below.

    private val classes: Map<String, Class<*>> = mapOf(
        "trips" to TripEntity::class.java,
        "reminders" to ReminderEntity::class.java,
        "bucket_items" to BucketItemEntity::class.java,
        "places" to PlaceEntity::class.java,
        "watch_items" to WatchItemEntity::class.java,
        "subscriptions" to SubscriptionEntity::class.java,
        "holidays" to HolidayEntity::class.java,
        "important_dates" to com.twofold.app.data.local.ImportantDateEntity::class.java,
        "love_notes" to com.twofold.app.data.local.LoveNoteEntity::class.java,
        "vault_entries" to com.twofold.app.data.local.VaultEntryEntity::class.java,
        "packing_templates" to PackingTemplateEntity::class.java,
        "itinerary_items" to ItineraryItemEntity::class.java,
        "packing_items" to PackingItemEntity::class.java,
        "expenses" to ExpenseEntity::class.java,
        "trip_budgets" to TripBudgetEntity::class.java,
        "office_exceptions" to OfficeExceptionEntity::class.java,
        "leaves" to LeaveEntity::class.java,
        "leave_allowances" to com.twofold.app.data.local.LeaveAllowanceEntity::class.java,
        "office_schedules" to com.twofold.app.data.local.OfficeScheduleEntity::class.java,
        "periods" to com.twofold.app.data.local.PeriodEntity::class.java,
        "cycle_settings" to com.twofold.app.data.local.CycleSettingsEntity::class.java,
        "weights" to com.twofold.app.data.local.WeightEntity::class.java,
        "heights" to com.twofold.app.data.local.HeightEntity::class.java,
        "medications" to com.twofold.app.data.local.MedicationEntity::class.java,
        "medication_logs" to com.twofold.app.data.local.MedicationLogEntity::class.java,
    )

    private fun tableOf(entity: Class<*>): BackupTable = BackupTables.byName(classes.entries.first { it.value == entity }.key)!!

    private fun build(entity: Class<*>, row: BackupRow): Any = tableOf(entity).let { it.build(RowReader(it.name, row)) }

    private fun toRow(entity: Any): BackupRow {
        val row = LinkedHashMap<String, Any?>()
        for (field in entity.javaClass.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) && !it.isSynthetic }) {
            if (field.name == "pendingSync") continue
            field.isAccessible = true
            // The file holds whole numbers as Long and decimals as Double (that is what JSON gives back).
            row[field.name] = field.get(entity).let { if (it is Int) it.toLong() else if (it is Float) it.toDouble() else it }
        }
        return row
    }

    private fun sampleRow(entity: Class<*>): MutableMap<String, Any?> {
        val row = LinkedHashMap<String, Any?>()
        var counter = 0L
        for (field in entity.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) && !it.isSynthetic }) {
            if (field.name == "pendingSync") continue
            counter++
            row[field.name] = when (field.type) {
                String::class.java -> when (field.name) {
                    "coupleId" -> couple
                    "createdBy", "ownerUid", "uid", "paidBy", "authorUid" -> me
                    "scope" -> "shared"
                    else -> "x-${field.name}"
                }
                // Every number differs, so a builder that reads the wrong column is caught.
                Long::class.javaPrimitiveType, Long::class.javaObjectType -> 1_700_000_000_000L + counter
                Int::class.javaPrimitiveType, Int::class.javaObjectType -> 100L + counter
                Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> true
                // Decimals (weight, height): exactly representable so the round trip compares equal.
                Float::class.javaPrimitiveType, Float::class.javaObjectType -> 20.5 + counter
                else -> error("unexpected type ${field.type}")
            }
        }
        // Key columns get distinct, recognisable ids.
        for (id in listOf("id", "tripId")) if (row.containsKey(id)) row[id] = "${entity.simpleName}-$id"
        return row
    }

    private fun sample(entity: Class<*>, overrides: Map<String, Any?> = emptyMap()): Any = build(entity, sampleRow(entity).apply { putAll(overrides) })

    @Test
    fun everyTableRoundTripsThroughARow() {
        for (table in BackupTables.all) {
            val entity = classes.getValue(table.name)
            val row = sampleRow(entity)
            assertTrue("${table.name} must have its id column", row.containsKey(table.idColumn))
            val built = build(entity, row)
            // Every column of the entity is read from the right place: the entity's own columns equal the record.
            assertEquals(table.name, row, toRow(built))
        }
    }

    @Test
    fun theEntityListCoversEveryTableOfTheDatabase() {
        // 25 synced tables, no more and no fewer, with unique names. Update this when a module is added.
        assertEquals(25, BackupTables.all.size)
        assertEquals(BackupTables.all.size, BackupTables.all.map { it.name }.toSet().size)
    }

    @Test
    fun nullableColumnsAndColumnDefaultsAreHandled() {
        val watch = sample(WatchItemEntity::class.java, mapOf("releaseYear" to null, "watchedOn" to null)) as WatchItemEntity
        assertNull(watch.releaseYear)
        assertNull(watch.watchedOn)
        val row = toRow(watch)
        assertTrue(row.containsKey("releaseYear"))
        // A leave written before "typeName" existed is still readable only if the column is present, so it must be exported.
        assertTrue(toRow(sample(LeaveEntity::class.java)).containsKey("typeName"))
    }

    @Test
    fun missingOrWrongValuesAreReportedByName() {
        val good = toRow(sample(TripEntity::class.java))
        try {
            build(TripEntity::class.java, good - "name")
            fail("a missing name must be rejected")
        } catch (e: BackupException.Malformed) {
            assertTrue(e.detail, "name" in e.detail)
        }
        try {
            build(TripEntity::class.java, good + ("name" to null))
            fail("an empty name must be rejected")
        } catch (e: BackupException.Malformed) {
            assertTrue(e.detail, e.detail.isNotBlank())
        }
        try {
            build(ExpenseEntity::class.java, toRow(sample(ExpenseEntity::class.java)) + ("amountMinor" to "12"))
            fail("text where a number belongs must be rejected")
        } catch (e: BackupException.Malformed) {
            assertTrue(e.detail, "amountMinor" in e.detail)
        }
        try {
            build(ExpenseEntity::class.java, toRow(sample(ExpenseEntity::class.java)) + ("amountMinor" to 1.5))
            fail("a fraction where a whole number belongs must be rejected")
        } catch (e: BackupException.Malformed) {
            assertTrue(e.detail, "whole number" in e.detail)
        }
    }

    // ---- the file format

    private fun fileWith(tables: Map<String, List<BackupRow>>) = BackupFile(
        schemaVersion = BackupCodec.CURRENT_VERSION,
        createdAt = "2026-12-31T10:00:00Z",
        appVersion = "1.0",
        coupleId = couple,
        exportedByUid = me,
        exportedByName = "Alice",
        tables = tables,
    )

    @Test
    fun aFileSurvivesEncodeAndDecode() {
        val trip = toRow(sample(TripEntity::class.java))
        val watch = toRow(sample(WatchItemEntity::class.java, mapOf("releaseYear" to null)))
        val decoded = BackupCodec.decode(BackupCodec.encode(fileWith(mapOf("trips" to listOf(trip), "watch_items" to listOf(watch))))).getOrThrow()
        assertEquals(couple, decoded.coupleId)
        assertEquals("Alice", decoded.exportedByName)
        assertEquals(trip, decoded.tables["trips"]!![0])
        assertEquals(watch, decoded.tables["watch_items"]!![0])
        assertNull(decoded.tables["watch_items"]!![0]["releaseYear"])
        // The same entity comes back after the file round trip.
        assertEquals(sample(TripEntity::class.java), build(TripEntity::class.java, decoded.tables["trips"]!![0]))
    }

    private fun failure(text: String): BackupException = BackupCodec.decode(text).exceptionOrNull() as BackupException

    @Test
    fun badFilesGetMeaningfulErrors() {
        assertTrue(failure("not json at all") is BackupException.NotJson)
        assertTrue(failure("") is BackupException.NotJson)
        assertTrue(failure("""{"hello":"world"}""") is BackupException.NotABackup)
        assertTrue(failure("""{"format":"other-app","schemaVersion":1}""") is BackupException.NotABackup)
        assertTrue(failure("""{"format":"twofold-backup"}""") is BackupException.Unsupported)
        assertTrue(failure("""{"format":"twofold-backup","schemaVersion":0}""") is BackupException.Unsupported)
        val tooNew = failure("""{"format":"twofold-backup","schemaVersion":99}""")
        assertTrue(tooNew is BackupException.TooNew)
        assertEquals(99, (tooNew as BackupException.TooNew).version)
    }

    @Test
    fun damagedStructureIsRejected() {
        val head = """{"format":"twofold-backup","schemaVersion":1,"coupleId":"c","""
        assertTrue(failure(head + """"x":1}""") is BackupException.Malformed) // no tables
        assertTrue(failure(head + """"tables":{"trips":5}}""") is BackupException.Malformed) // not a list
        assertTrue(failure(head + """"tables":{"trips":[5]}}""") is BackupException.Malformed) // record not an object
        assertTrue(failure(head + """"tables":{"trips":[{"id":[1]}]}}""") is BackupException.Malformed) // list as a value
        assertTrue(failure("""{"format":"twofold-backup","schemaVersion":1,"tables":{}}""") is BackupException.Malformed) // no couple
        assertTrue(BackupCodec.decode(head + """"tables":{}}""").isSuccess)
    }

    // ---- what a restore does

    private fun plan(
        tables: Map<String, List<BackupRow>>,
        existing: Map<String, Set<String>> = emptyMap(),
    ) = RestorePlanner.plan(fileWith(tables), couple, me, members, existing)

    private fun row(entity: Class<*>, overrides: Map<String, Any?> = emptyMap()): BackupRow =
        toRow(sample(entity, overrides))

    private fun TablePlan.skippedFor(reason: SkipReason) = skipped[reason] ?: 0

    private fun RestorePlan.of(name: String) = tables.first { it.table.name == name }

    @Test
    fun restoreAddsMissingRecordsAndNeverTouchesExistingOnes() {
        val a = row(TripEntity::class.java, mapOf("id" to "t1"))
        val b = row(TripEntity::class.java, mapOf("id" to "t2"))
        val plan = plan(mapOf("trips" to listOf(a, b)), existing = mapOf("trips" to setOf("t1")))
        val trips = plan.of("trips")
        assertEquals(1, trips.toAdd.size)
        assertEquals("t2", (trips.toAdd[0] as TripEntity).id)
        assertEquals(1, trips.alreadyHere)
        assertEquals(0, trips.skippedTotal)
    }

    @Test
    fun restoringTheSameFileAgainAddsNothing() {
        val a = row(TripEntity::class.java, mapOf("id" to "t1"))
        val second = plan(mapOf("trips" to listOf(a)), existing = mapOf("trips" to setOf("t1")))
        assertEquals(0, second.toAddTotal)
        assertEquals(1, second.alreadyHereTotal)
    }

    @Test
    fun restoredRecordsBelongToThePersonRestoring() {
        val trip = row(TripEntity::class.java, mapOf("id" to "t1", "createdBy" to partner, "coupleId" to "someone-else"))
        val place = row(PlaceEntity::class.java, mapOf("id" to "p1", "ownerUid" to partner, "createdBy" to partner, "scope" to "shared"))
        val plan = plan(mapOf("trips" to listOf(trip), "places" to listOf(place)))
        val restoredTrip = plan.of("trips").toAdd.single() as TripEntity
        assertEquals(me, restoredTrip.createdBy)
        assertEquals(couple, restoredTrip.coupleId)
        val restoredPlace = plan.of("places").toAdd.single() as PlaceEntity
        assertEquals(me, restoredPlace.ownerUid)
        assertEquals(me, restoredPlace.createdBy)
        assertFalse(restoredTrip.pendingSync)
    }

    @Test
    fun privateItemsOfThePartnerAreSkippedButMineAreRestored() {
        val mine = row(WatchItemEntity::class.java, mapOf("id" to "w1", "scope" to "personal", "ownerUid" to me))
        val theirs = row(WatchItemEntity::class.java, mapOf("id" to "w2", "scope" to "personal", "ownerUid" to partner))
        val shared = row(WatchItemEntity::class.java, mapOf("id" to "w3", "scope" to "shared", "ownerUid" to partner))
        val watch = plan(mapOf("watch_items" to listOf(mine, theirs, shared))).of("watch_items")
        assertEquals(listOf("w1", "w3"), watch.toAdd.map { (it as WatchItemEntity).id })
        assertEquals(1, watch.skippedFor(SkipReason.OTHER_PARTNERS_PRIVATE))
    }

    @Test
    fun partnersScheduleIsSkippedButMineIsRestored() {
        val schedule = row(com.twofold.app.data.local.OfficeScheduleEntity::class.java, mapOf("id" to "${me}_2027-04-01", "uid" to me))
        val theirSchedule = row(com.twofold.app.data.local.OfficeScheduleEntity::class.java, mapOf("id" to "${partner}_2027-04-01", "uid" to partner))
        val leave = row(LeaveEntity::class.java, mapOf("id" to "l1", "uid" to partner))
        val exception = row(OfficeExceptionEntity::class.java, mapOf("id" to "e1", "uid" to me))
        // You work at different offices, so a holiday and a leave allowance belong to one person as well.
        val myHoliday = row(HolidayEntity::class.java, mapOf("id" to "h1", "createdBy" to me))
        val theirHoliday = row(HolidayEntity::class.java, mapOf("id" to "h2", "createdBy" to partner))
        val myAllowance = row(com.twofold.app.data.local.LeaveAllowanceEntity::class.java, mapOf("id" to "${me}_2027", "uid" to me))
        val theirAllowance = row(com.twofold.app.data.local.LeaveAllowanceEntity::class.java, mapOf("id" to "${partner}_2027", "uid" to partner))
        val plan = plan(
            mapOf(
                "office_schedules" to listOf(schedule, theirSchedule),
                "leaves" to listOf(leave),
                "office_exceptions" to listOf(exception),
                "holidays" to listOf(myHoliday, theirHoliday),
                "leave_allowances" to listOf(myAllowance, theirAllowance),
            ),
        )
        assertEquals(listOf("h1"), plan.of("holidays").toAdd.map { (it as HolidayEntity).id })
        assertEquals(1, plan.of("holidays").skippedFor(SkipReason.OTHER_PARTNERS_SCHEDULE))
        assertEquals(listOf("${me}_2027"), plan.of("leave_allowances").toAdd.map { (it as com.twofold.app.data.local.LeaveAllowanceEntity).id })
        assertEquals(1, plan.of("leave_allowances").skippedFor(SkipReason.OTHER_PARTNERS_SCHEDULE))
        assertEquals(1, plan.of("office_schedules").toAdd.size)
        assertEquals(1, plan.of("office_schedules").skippedFor(SkipReason.OTHER_PARTNERS_SCHEDULE))
        assertEquals(0, plan.of("leaves").toAdd.size)
        assertEquals(1, plan.of("leaves").skippedFor(SkipReason.OTHER_PARTNERS_SCHEDULE))
        assertEquals(1, plan.of("office_exceptions").toAdd.size)
    }

    @Test
    fun childrenNeedTheirTripFromTheAppOrTheFile() {
        val trip = row(TripEntity::class.java, mapOf("id" to "tNew"))
        val inFile = row(ItineraryItemEntity::class.java, mapOf("id" to "i1", "tripId" to "tNew"))
        val inApp = row(PackingItemEntity::class.java, mapOf("id" to "k1", "tripId" to "tOld"))
        val orphan = row(ExpenseEntity::class.java, mapOf("id" to "x1", "tripId" to "tGone", "paidBy" to me))
        val budgetOrphan = row(TripBudgetEntity::class.java, mapOf("tripId" to "tGone"))
        val plan = plan(
            mapOf(
                "trips" to listOf(trip),
                "itinerary_items" to listOf(inFile),
                "packing_items" to listOf(inApp),
                "expenses" to listOf(orphan),
                "trip_budgets" to listOf(budgetOrphan),
            ),
            existing = mapOf("trips" to setOf("tOld")),
        )
        assertEquals(1, plan.of("itinerary_items").toAdd.size)
        assertEquals(1, plan.of("packing_items").toAdd.size)
        assertEquals(1, plan.of("expenses").skippedFor(SkipReason.MISSING_PARENT))
        assertEquals(1, plan.of("trip_budgets").skippedFor(SkipReason.MISSING_PARENT))
    }

    @Test
    fun aPersonWhoIsNotAPartnerIsRefused() {
        val stranger = row(ExpenseEntity::class.java, mapOf("id" to "x1", "tripId" to "t1", "paidBy" to "mallory"))
        val ok = row(ExpenseEntity::class.java, mapOf("id" to "x2", "tripId" to "t1", "paidBy" to partner))
        val trip = row(TripEntity::class.java, mapOf("id" to "t1"))
        val expenses = plan(mapOf("trips" to listOf(trip), "expenses" to listOf(stranger, ok))).of("expenses")
        assertEquals(listOf("x2"), expenses.toAdd.map { (it as ExpenseEntity).id })
        assertEquals(1, expenses.skippedFor(SkipReason.UNKNOWN_PERSON))
    }

    @Test
    fun damagedAndDuplicateRecordsAreCountedNotCrashed() {
        val good = row(HolidayEntity::class.java, mapOf("id" to "h1"))
        val noName = row(HolidayEntity::class.java, mapOf("id" to "h2")) - "name"
        val noId = row(HolidayEntity::class.java) - "id"
        val dup = row(HolidayEntity::class.java, mapOf("id" to "h1"))
        val holidays = plan(mapOf("holidays" to listOf(good, noName, noId, dup))).of("holidays")
        assertEquals(1, holidays.toAdd.size)
        assertEquals(2, holidays.skippedFor(SkipReason.UNREADABLE))
        assertEquals(1, holidays.skippedFor(SkipReason.DUPLICATE_IN_FILE))
        assertTrue(holidays.problems.isNotEmpty())
        assertTrue(holidays.problems.size <= 5)
    }

    @Test
    fun unknownTablesInTheFileAreIgnoredAndMissingOnesAreEmpty() {
        val plan = plan(mapOf("future_module" to listOf(mapOf("id" to "z"))))
        assertEquals(0, plan.toAddTotal)
        assertTrue(plan.isEmpty)
    }

    @Test
    fun everyEntityKindCanBeRestoredFromItsOwnRow() {
        // A whole backup with one record of every kind restores completely.
        val trip = row(TripEntity::class.java, mapOf("id" to "t1"))
        val tables = BackupTables.all.associate { table ->
            table.name to listOf(
                when (table.name) {
                    "trips" -> trip
                    else -> row(
                        classes.getValue(table.name),
                        buildMap {
                            table.parent?.let { (parentTable, column) ->
                                put(column, if (parentTable == "trips") "t1" else "${classes.getValue(parentTable).simpleName}-id")
                            }
                            if (table.name == "trip_budgets") put("tripId", "t1")
                        },
                    )
                },
            )
        }
        val plan = plan(tables)
        assertEquals(25, plan.toAddTotal)
        assertEquals(0, plan.skippedTotal)
        // Spot-check types that carry other record kinds.
        assertTrue(plan.of("reminders").toAdd.single() is ReminderEntity)
        assertTrue(plan.of("bucket_items").toAdd.single() is BucketItemEntity)
        assertTrue(plan.of("subscriptions").toAdd.single() is SubscriptionEntity)
        assertTrue(plan.of("packing_templates").toAdd.single() is PackingTemplateEntity)
    }
}
