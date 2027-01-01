package com.twofold.app.data.backup

import android.content.Context
import android.net.Uri
import com.google.firebase.firestore.DocumentReference
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.bucket.toFirestoreCreate
import com.twofold.app.data.cycle.toFirestoreCreate
import com.twofold.app.data.expenses.toFirestoreCreate
import com.twofold.app.data.itinerary.toFirestoreCreate
import com.twofold.app.data.local.BucketItemEntity
import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.importantdates.toFirestoreCreate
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
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.data.local.WatchItemEntity
import com.twofold.app.data.office.toFirestoreCreate
import com.twofold.app.data.packing.toFirestoreCreate
import com.twofold.app.data.places.toFirestoreCreate
import com.twofold.app.data.reminders.toFirestoreCreate
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.data.subscriptions.toFirestoreCreate
import com.twofold.app.data.trips.toFirestoreCreate
import com.twofold.app.data.watch.toFirestoreCreate
import com.twofold.app.data.vault.toFirestoreCreate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** The document a restored entity is written to, and what is written there. Same shapes as a normal save. */
private fun FirestorePaths.target(coupleId: String, entity: Any): Pair<DocumentReference, Map<String, Any?>> = when (entity) {
    is TripEntity -> trip(coupleId, entity.id) to entity.toFirestoreCreate()
    is ReminderEntity -> reminder(coupleId, entity.id) to entity.toFirestoreCreate()
    is BucketItemEntity -> bucketItem(coupleId, entity.id) to entity.toFirestoreCreate()
    is PlaceEntity -> place(coupleId, entity.id) to entity.toFirestoreCreate()
    is WatchItemEntity -> watchItem(coupleId, entity.id) to entity.toFirestoreCreate()
    is SubscriptionEntity -> subscription(coupleId, entity.id) to entity.toFirestoreCreate()
    is HolidayEntity -> holiday(coupleId, entity.id) to entity.toFirestoreCreate()
    is ImportantDateEntity -> importantDate(coupleId, entity.id) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.LoveNoteEntity -> loveNote(coupleId, entity.authorUid) to
        com.twofold.app.data.lovenotes.loveNoteCreateFields(entity)
    is com.twofold.app.data.local.VaultEntryEntity -> vaultEntries(coupleId).document(entity.id) to entity.toFirestoreCreate()
    is PackingTemplateEntity -> packingTemplate(coupleId, entity.id) to entity.toFirestoreCreate()
    is ItineraryItemEntity -> itineraryItem(coupleId, entity.id) to entity.toFirestoreCreate()
    is PackingItemEntity -> packingItem(coupleId, entity.id) to entity.toFirestoreCreate()
    is ExpenseEntity -> expense(coupleId, entity.id) to entity.toFirestoreCreate()
    is TripBudgetEntity -> tripBudget(coupleId, entity.tripId) to entity.toFirestoreCreate()
    is OfficePatternEntity -> officePattern(coupleId, entity.uid) to entity.toFirestoreCreate()
    is OfficeExceptionEntity -> officeException(coupleId, entity.id) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.OfficeScheduleEntity -> officeSchedule(coupleId, entity.id) to entity.toFirestoreCreate()
    is LeaveEntity -> leave(coupleId, entity.id) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.LeaveAllowanceEntity -> leaveAllowance(coupleId, entity.id) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.PeriodEntity -> periods(coupleId).document(entity.id) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.CycleSettingsEntity -> cycleSettings(coupleId).document(entity.ownerUid) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.WeightEntity -> weights(coupleId).document(entity.id) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.HeightEntity -> heights(coupleId).document(entity.id) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.MedicationEntity -> medications(coupleId).document(entity.id) to entity.toFirestoreCreate()
    is com.twofold.app.data.local.MedicationLogEntity -> medicationLogs(coupleId).document(entity.id) to entity.toFirestoreCreate()
    else -> error("No restore target for ${entity.javaClass.simpleName}")
}

/** What an export produced, for the "Saved" message. */
data class ExportSummary(val records: Int)

/**
 * Exports the couple's data to a file and restores it again, using the Storage Access Framework (the person picks the file,
 * so the app needs no storage permission). Export reads the local database, which holds exactly what this person is allowed
 * to see: the shared records and their own private ones. Restore only ever *adds*: records already on the phone are kept as
 * they are, and what is added goes through Firestore like any other save, so it reaches the partner and respects the rules.
 */
@Singleton
class BackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: TwoFoldDatabase,
    private val holder: ActiveSpaceHolder,
    private val directory: MemberDirectory,
    private val paths: FirestorePaths,
    private val tracker: WriteTracker,
    private val clock: Clock,
) {

    /** The file's bytes (plain JSON, or encrypted when [password] is not empty) and how many records are in it. */
    suspend fun exportBytes(password: CharArray?, space: ActiveSpace? = holder.space.value): Result<Pair<ByteArray, Int>> =
        withContext(Dispatchers.IO) {
            try {
                val active = space ?: return@withContext Result.failure(BackupException.NoActiveSpace())
                val tables = LinkedHashMap<String, List<BackupRow>>()
                for (table in BackupTables.all) tables[table.name] = readRows(table, active)
                val file = BackupFile(
                    schemaVersion = BackupCodec.CURRENT_VERSION,
                    createdAt = clock.instant().toString(),
                    appVersion = appVersion(),
                    coupleId = active.coupleId,
                    exportedByUid = active.uid,
                    exportedByName = directory.names.value[active.uid].orEmpty(),
                    tables = tables,
                )
                val plain = BackupCodec.encode(file)
                val text = if (password != null && password.isNotEmpty()) BackupCrypto.encrypt(plain, password) else plain
                Result.success(text.toByteArray(Charsets.UTF_8) to tables.values.sumOf { it.size })
            } catch (e: java.security.GeneralSecurityException) {
                Result.failure(IOException("Could not encrypt the backup", e))
            }
        }

    suspend fun export(uri: Uri, password: CharArray? = null): Result<ExportSummary> = withContext(Dispatchers.IO) {
        try {
            val (bytes, records) = exportBytes(password).getOrElse { return@withContext Result.failure(it) }
            val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open the file")
            stream.use { it.write(bytes) }
            Result.success(ExportSummary(records))
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /** Reads and checks the chosen file and works out what a restore would do. Changes nothing. */
    suspend fun inspect(uri: Uri, password: CharArray? = null): Result<RestorePlan> = withContext(Dispatchers.IO) {
        try {
            val space = holder.space.value ?: return@withContext Result.failure(BackupException.NoActiveSpace())
            val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open the file")
            val bytes = stream.use { readLimited(it) } ?: return@withContext Result.failure(BackupException.TooLarge())
            var text = String(bytes, Charsets.UTF_8)
            if (BackupCrypto.isEncrypted(text)) {
                if (password == null || password.isEmpty()) return@withContext Result.failure(BackupException.PasswordNeeded())
                text = try {
                    BackupCrypto.decrypt(text, password)
                } catch (e: BackupException) {
                    return@withContext Result.failure(e)
                }
            }
            val file = BackupCodec.decode(text).getOrElse { return@withContext Result.failure(it) }
            if (file.coupleId != space.coupleId) return@withContext Result.failure(BackupException.WrongSpace())
            val members = directory.names.value.keys + space.uid
            val existing = BackupTables.all.associate { it.name to readIds(it, space) }
            Result.success(RestorePlanner.plan(file, space.coupleId, space.uid, members, existing))
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Writes the records of [plan] that are still missing, parents first. The writes are queued by Firestore, so they
     * survive being offline or closing the app; failures show in the sync bar. Returns how many records were handed over.
     */
    fun restore(plan: RestorePlan): Result<Int> {
        val space = holder.space.value ?: return Result.failure(BackupException.NoActiveSpace())
        if (plan.file.coupleId != space.coupleId) return Result.failure(BackupException.WrongSpace())
        var count = 0
        for (tablePlan in plan.tables) {
            for (entity in tablePlan.toAdd) {
                val (reference, data) = paths.target(space.coupleId, entity)
                val task = reference.set(data)
                tracker.track { task.await() }
                count++
            }
        }
        return Result.success(count)
    }

    /** The file's bytes, or null when it is bigger than [BackupCodec.MAX_BYTES] (reading stops there, never loading it all). */
    private fun readLimited(input: java.io.InputStream): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > BackupCodec.MAX_BYTES) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun readRows(table: BackupTable, space: ActiveSpace): List<BackupRow> {
        val rows = ArrayList<BackupRow>()
        db.openHelper.readableDatabase.query("SELECT * FROM `${table.name}` WHERE coupleId = ?", arrayOf(space.coupleId)).use { cursor ->
            val names = cursor.columnNames
            while (cursor.moveToNext()) {
                val row = LinkedHashMap<String, Any?>()
                for (i in names.indices) {
                    // The local "waiting to sync" flag means nothing in another phone's database.
                    if (names[i] == "pendingSync") continue
                    row[names[i]] = when (cursor.getType(i)) {
                        android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                        android.database.Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                        android.database.Cursor.FIELD_TYPE_STRING -> cursor.getString(i)
                        else -> null
                    }
                }
                rows += row
            }
        }
        return rows
    }

    private fun readIds(table: BackupTable, space: ActiveSpace): Set<String> {
        val ids = HashSet<String>()
        db.openHelper.readableDatabase.query(
            "SELECT `${table.idColumn}` FROM `${table.name}` WHERE coupleId = ?",
            arrayOf(space.coupleId),
        ).use { cursor ->
            while (cursor.moveToNext()) ids += cursor.getString(0)
        }
        return ids
    }

    private companion object {
        const val BUFFER_SIZE = 8192
    }

    private fun appVersion(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
        ""
    }
}
