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

    // ---- one sample of every entity, built by reflection so a new column cannot be forgotten by these tests

    private fun sample(entity: Class<*>, overrides: Map<String, Any?> = emptyMap()): Any {
        val row = LinkedHashMap<String, Any?>()
        for (field in entity.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) && !it.isSynthetic }) {
            if (field.name == "pendingSync") continue
            row[field.name] = when (field.type) {
                String::class.java -> when (field.name) {
                    "coupleId" -> couple
                    "createdBy", "ownerUid", "uid", "paidBy" -> me
                    "scope" -> "shared"
                    else -> "x-${field.name}"
                }
                Long::class.javaPrimitiveType, Long::class.javaObjectType -> 1_700_000_000_000L
                Int::class.javaPrimitiveType, Int::class.javaObjectType -> 3L
                Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> true
                else -> error("unexpected type ${field.type}")
            }
        }
        // Key columns get distinct, recognisable ids.
        for (id in listOf("id", "tripId")) if (row.containsKey(id)) row[id] = "${entity.simpleName}-$id"
        row.putAll(overrides)
        return EntityCodec.build(entity, row)
    }

    @Test
    fun everyTableRoundTripsThroughARow() {
        for (table in BackupTables.all) {
            val original = sample(table.entity)
            val row = EntityCodec.toRow(original)
            assertFalse("${table.name} must not export pendingSync", row.containsKey("pendingSync"))
            assertTrue("${table.name} must have its id column", row.containsKey(table.idColumn))
            val rebuilt = EntityCodec.build(table.entity, row)
            assertEquals(table.name, original, rebuilt)
        }
    }

    @Test
    fun theEntityListCoversEveryTableOfTheDatabase() {
        // 15 synced tables, no more and no fewer, with unique names. Update this when a module is added.
        assertEquals(15, BackupTables.all.size)
        assertEquals(BackupTables.all.size, BackupTables.all.map { it.name }.toSet().size)
    }

    @Test
    fun nullableColumnsAndColumnDefaultsAreHandled() {
        val watch = sample(WatchItemEntity::class.java, mapOf("releaseYear" to null, "watchedOn" to null)) as WatchItemEntity
        assertNull(watch.releaseYear)
        assertNull(watch.watchedOn)
        val row = EntityCodec.toRow(watch)
        assertTrue(row.containsKey("releaseYear"))
        // A leave written before "typeName" existed is still readable only if the column is present, so it must be exported.
        assertTrue(EntityCodec.toRow(sample(LeaveEntity::class.java)).containsKey("typeName"))
    }

    @Test
    fun missingOrWrongValuesAreReportedByName() {
        val good = EntityCodec.toRow(sample(TripEntity::class.java))
        try {
            EntityCodec.build(TripEntity::class.java, good - "name")
            fail("a missing name must be rejected")
        } catch (e: BackupException.Malformed) {
            assertTrue(e.detail, "name" in e.detail)
        }
        try {
            EntityCodec.build(TripEntity::class.java, good + ("name" to null))
            fail("an empty name must be rejected")
        } catch (e: BackupException.Malformed) {
            assertTrue(e.detail, e.detail.isNotBlank())
        }
        try {
            EntityCodec.build(ExpenseEntity::class.java, EntityCodec.toRow(sample(ExpenseEntity::class.java)) + ("amountMinor" to "12"))
            fail("text where a number belongs must be rejected")
        } catch (e: BackupException.Malformed) {
            assertTrue(e.detail, "amountMinor" in e.detail)
        }
        try {
            EntityCodec.build(ExpenseEntity::class.java, EntityCodec.toRow(sample(ExpenseEntity::class.java)) + ("amountMinor" to 1.5))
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
        val trip = EntityCodec.toRow(sample(TripEntity::class.java))
        val watch = EntityCodec.toRow(sample(WatchItemEntity::class.java, mapOf("releaseYear" to null)))
        val decoded = BackupCodec.decode(BackupCodec.encode(fileWith(mapOf("trips" to listOf(trip), "watch_items" to listOf(watch))))).getOrThrow()
        assertEquals(couple, decoded.coupleId)
        assertEquals("Alice", decoded.exportedByName)
        assertEquals(trip, decoded.tables["trips"]!![0])
        assertEquals(watch, decoded.tables["watch_items"]!![0])
        assertNull(decoded.tables["watch_items"]!![0]["releaseYear"])
        // The same entity comes back after the file round trip.
        assertEquals(sample(TripEntity::class.java), EntityCodec.build(TripEntity::class.java, decoded.tables["trips"]!![0]))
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
        EntityCodec.toRow(sample(entity, overrides))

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
        val pattern = row(OfficePatternEntity::class.java, mapOf("uid" to me))
        val theirPattern = row(OfficePatternEntity::class.java, mapOf("uid" to partner))
        val leave = row(LeaveEntity::class.java, mapOf("id" to "l1", "uid" to partner))
        val exception = row(OfficeExceptionEntity::class.java, mapOf("id" to "e1", "uid" to me))
        val plan = plan(
            mapOf(
                "office_patterns" to listOf(pattern, theirPattern),
                "leaves" to listOf(leave),
                "office_exceptions" to listOf(exception),
            ),
        )
        assertEquals(1, plan.of("office_patterns").toAdd.size)
        assertEquals(1, plan.of("office_patterns").skippedFor(SkipReason.OTHER_PARTNERS_SCHEDULE))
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
                        table.entity,
                        buildMap {
                            table.parent?.let { put(it.second, "t1") }
                            if (table.name == "trip_budgets") put("tripId", "t1")
                        },
                    )
                },
            )
        }
        val plan = plan(tables)
        assertEquals(15, plan.toAddTotal)
        assertEquals(0, plan.skippedTotal)
        // Spot-check types that carry other record kinds.
        assertTrue(plan.of("reminders").toAdd.single() is ReminderEntity)
        assertTrue(plan.of("bucket_items").toAdd.single() is BucketItemEntity)
        assertTrue(plan.of("subscriptions").toAdd.single() is SubscriptionEntity)
        assertTrue(plan.of("packing_templates").toAdd.single() is PackingTemplateEntity)
    }
}
