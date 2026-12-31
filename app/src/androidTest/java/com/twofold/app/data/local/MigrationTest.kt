package com.twofold.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on a phone or emulator. Proves the upgrade path of the local database: a database shaped exactly as the very
 * first version of the app made it is upgraded through every migration to the current version with the app's real
 * migration code, and Room itself checks, when it opens the result, that every table and column matches what the app
 * expects. The person's data must still be there afterwards.
 *
 * The first-version database is rebuilt from the exported schema file (`app/schemas/.../1.json`, shipped to this test
 * as an asset), so no test-only library is needed. Run with: gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testContext: Context = InstrumentationRegistry.getInstrumentation().context
    private val dbName = "migration-test.db"

    @Before
    fun clean() {
        context.deleteDatabase(dbName)
    }

    @After
    fun tidy() {
        context.deleteDatabase(dbName)
    }

    /** Creates the database file as version [version] of the app would have, straight from its exported schema. */
    private fun createFromSchema(version: Int): SQLiteDatabase {
        val json = testContext.assets.open("com.twofold.app.data.local.TwoFoldDatabase/$version.json")
            .bufferedReader().use { it.readText() }
        val database = JSONObject(json).getJSONObject("database")
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices")
            if (indices != null) {
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
        }
        db.version = version
        return db
    }

    private fun openCurrent(): TwoFoldDatabase =
        Room.databaseBuilder(context, TwoFoldDatabase::class.java, dbName).addMigrations(*ALL_MIGRATIONS).build()

    @Test
    fun everyMigration_fromVersion1_toTheLatest_isAcceptedByRoom_andKeepsData() {
        createFromSchema(1).apply {
            execSQL(
                "INSERT INTO reminders (id, coupleId, scope, ownerUid, title, description, dueAtMs, anchorAtMs, " +
                    "recurrenceUnit, recurrenceInterval, remindBeforeMinutes, completed, completedAtMs, createdBy, " +
                    "createdAtMs, updatedAtMs, pendingSync) VALUES ('r1', 'couple1', 'shared', 'alice', 'Buy flowers', '', " +
                    "1, 1, 'none', 1, 0, 0, NULL, 'alice', 1, 1, 0)",
            )
            close()
        }

        val db = openCurrent()
        try {
            // Opening runs every migration and then Room's own schema check; it throws if a table or column is off.
            val sqlite = db.openHelper.writableDatabase
            assertEquals(LATEST_VERSION, sqlite.version)

            sqlite.query("SELECT title FROM reminders WHERE id = 'r1'").use { cursor ->
                assertEquals(1, cursor.count)
                cursor.moveToFirst()
                assertEquals("Buy flowers", cursor.getString(0))
            }
            // The tables added in later versions exist and start empty.
            for (table in listOf(
                "important_dates", "love_notes", "delete_requests", "subscriptions", "watch_items", "places",
                "periods", "cycle_settings", "weights", "heights", "medications", "medication_logs", "vault_entries", "vault_meta",
            )) {
                sqlite.query("SELECT COUNT(*) FROM $table").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("$table should start empty", 0, cursor.getInt(0))
                }
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun upgradingFromVersion17_addsThePeriodAndHealthTables_andKeepsData() {
        createFromSchema(17).apply {
            execSQL(
                "INSERT INTO reminders (id, coupleId, scope, ownerUid, title, description, dueAtMs, anchorAtMs, " +
                    "recurrenceUnit, recurrenceInterval, remindBeforeMinutes, completed, completedAtMs, createdBy, " +
                    "createdAtMs, updatedAtMs, pendingSync) VALUES ('r1', 'couple1', 'shared', 'alice', 'Buy flowers', '', " +
                    "1, 1, 'none', 1, 0, 0, NULL, 'alice', 1, 1, 0)",
            )
            close()
        }
        val db = openCurrent()
        try {
            val sqlite = db.openHelper.writableDatabase
            assertEquals(LATEST_VERSION, sqlite.version)
            sqlite.query("SELECT COUNT(*) FROM reminders WHERE id = 'r1'").use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
            // `start` and `end` are SQL words: a period must survive being written and read through the real DAO.
            kotlinx.coroutines.runBlocking {
                db.periodDao().upsert(
                    PeriodEntity("p1", "couple1", "alice", "2027-03-01", "2027-03-05", "MEDIUM", false, "", "2027-03-01=HEAVY", 1, 1, true),
                )
                db.periodDao().upsert(
                    PeriodEntity("p2", "couple1", "alice", "2027-04-01", null, "LIGHT", true, "", "", 1, 1, true),
                )
                val all = db.periodDao().getAll()
                assertEquals(listOf("p1", "p2"), all.map { it.id })
                assertEquals("2027-03-05", all[0].end)
                assertEquals(null, all[1].end)
                assertEquals(2, db.periodDao().observePendingCount().first())
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun theMigrationsFormAnUnbrokenChain() {
        // Each version N must have a migration N -> N+1, or an upgrade would crash on a real phone.
        val steps = ALL_MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals((1 until LATEST_VERSION).map { it to it + 1 }, steps)
    }

    @Test
    fun theExportedSchemaOfTheLatestVersionIsShippedWithTheTests() {
        // Guards the test set-up itself: if the schema asset were missing, the upgrade test above could not run.
        val names = testContext.assets.list("com.twofold.app.data.local.TwoFoldDatabase").orEmpty().toList()
        assertTrue("1.json and $LATEST_VERSION.json must be present, found $names", "1.json" in names && "$LATEST_VERSION.json" in names)
    }

    private companion object {
        /** Keep equal to `@Database(version = ...)` in TwoFoldDatabase. */
        const val LATEST_VERSION = 19
    }
}
