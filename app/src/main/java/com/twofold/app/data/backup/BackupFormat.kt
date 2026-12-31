package com.twofold.app.data.backup

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One record of a backup: column name to value. Values are only ever String, Long, Double, Boolean or null. */
typealias BackupRow = Map<String, Any?>

/**
 * A whole backup as it is written to and read from a file. See `BACKUP_FORMAT.md` for the layout.
 * [tables] maps a table name (see [BackupTables]) to its records.
 */
data class BackupFile(
    val schemaVersion: Int,
    /** ISO-8601 instant the backup was made. */
    val createdAt: String,
    val appVersion: String,
    val coupleId: String,
    val exportedByUid: String,
    val exportedByName: String,
    val tables: Map<String, List<BackupRow>>,
)

/** Why a backup file was refused. [detail] is for the person reading the message; it never contains personal data. */
sealed class BackupException(message: String) : Exception(message) {
    class NotJson : BackupException("The file is not a valid JSON file")
    class NotABackup : BackupException("The file is not a Two Fold backup")
    class TooNew(val version: Int) : BackupException("The backup was made by a newer version of the app (format $version)")
    class Unsupported(val version: Int) : BackupException("Backup format $version is not supported")
    class TooLarge : BackupException("The file is too large to be a backup")
    class Malformed(val detail: String) : BackupException("The backup is damaged: $detail")
    class WrongSpace : BackupException("The backup belongs to a different couple space")
    class NoActiveSpace : BackupException("No active couple space")
    class PasswordNeeded : BackupException("The backup is protected with a password")
    class WrongPassword : BackupException("The password is wrong, or the file was changed")
}

/**
 * Reads and writes the JSON text of a backup. Plain JSON on purpose: the file is meant to stay readable without this app.
 * Older formats are brought up to date by [migrate] (there is only one format so far, so it does nothing yet).
 */
object BackupCodec {
    const val FORMAT = "twofold-backup"
    const val CURRENT_VERSION = 1
    const val MAX_BYTES = 20 * 1024 * 1024

    fun encode(file: BackupFile): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("schemaVersion", file.schemaVersion)
        root.put("createdAt", file.createdAt)
        root.put("appVersion", file.appVersion)
        root.put("coupleId", file.coupleId)
        root.put("exportedBy", JSONObject().put("uid", file.exportedByUid).put("displayName", file.exportedByName))
        val counts = JSONObject()
        val tables = JSONObject()
        for ((name, rows) in file.tables) {
            counts.put(name, rows.size)
            val array = JSONArray()
            for (row in rows) {
                val obj = JSONObject()
                for ((column, value) in row) {
                    // JSONObject.put(key, null) would remove the key, so null is written explicitly.
                    obj.put(column, value ?: JSONObject.NULL)
                }
                array.put(obj)
            }
            tables.put(name, array)
        }
        root.put("counts", counts)
        root.put("checksum", BackupChecksum.of(file.tables))
        root.put("tables", tables)
        return root.toString(2)
    }

    /** Structure and version checks only. Record contents are checked by the restore planner. */
    fun decode(text: String): Result<BackupFile> = try {
        Result.success(parse(text))
    } catch (e: BackupException) {
        Result.failure(e)
    }

    private fun parse(text: String): BackupFile {
        if (text.length > MAX_BYTES) throw BackupException.TooLarge()
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupException.NotJson()
        }
        if (root.optString("format") != FORMAT) throw BackupException.NotABackup()
        val version = root.optInt("schemaVersion", -1)
        if (version < 1) throw BackupException.Unsupported(version)
        if (version > CURRENT_VERSION) throw BackupException.TooNew(version)
        val migrated = migrate(root, version)

        val tablesJson = migrated.optJSONObject("tables") ?: throw BackupException.Malformed("the list of tables is missing")
        val tables = LinkedHashMap<String, List<BackupRow>>()
        for (name in tablesJson.keys()) {
            val array = tablesJson.optJSONArray(name) ?: throw BackupException.Malformed("\"$name\" is not a list")
            tables[name] = (0 until array.length()).map { index ->
                val obj = array.optJSONObject(index) ?: throw BackupException.Malformed("record ${index + 1} of \"$name\" is not an object")
                readRow(name, index, obj)
            }
        }
        // Files made before the checksum existed have none and are accepted as they are.
        val expected = migrated.optString("checksum")
        if (expected.isNotBlank() && expected != BackupChecksum.of(tables)) {
            throw BackupException.Malformed("the checksum does not match, so the file was changed or damaged")
        }
        val by = migrated.optJSONObject("exportedBy")
        return BackupFile(
            schemaVersion = CURRENT_VERSION,
            createdAt = migrated.optString("createdAt"),
            appVersion = migrated.optString("appVersion"),
            coupleId = migrated.optString("coupleId").also {
                if (it.isBlank()) throw BackupException.Malformed("the couple space is missing")
            },
            exportedByUid = by?.optString("uid").orEmpty(),
            exportedByName = by?.optString("displayName").orEmpty(),
            tables = tables,
        )
    }

    private fun readRow(table: String, index: Int, obj: JSONObject): BackupRow {
        val row = LinkedHashMap<String, Any?>()
        for (key in obj.keys()) {
            row[key] = when (val value = obj.get(key)) {
                JSONObject.NULL -> null
                is String -> value
                is Boolean -> value
                is Int -> value.toLong()
                is Long -> value
                is Double -> value
                else -> throw BackupException.Malformed("record ${index + 1} of \"$table\" has an unreadable value for \"$key\"")
            }
        }
        return row
    }

    /**
     * Brings a backup made with an older [from] format up to [CURRENT_VERSION]. Every future format change adds a step
     * here, so old backups keep restoring. There is nothing to do yet because format 1 is the first.
     */
    private fun migrate(root: JSONObject, from: Int): JSONObject {
        check(from <= CURRENT_VERSION)
        return root
    }
}
