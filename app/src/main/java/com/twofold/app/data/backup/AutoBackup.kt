package com.twofold.app.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.ActiveSpaceStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.time.Clock
import java.time.LocalDate
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** File names of automatic backups and which old ones to delete. Pure, so it is tested without a phone. */
object AutoBackupNaming {
    const val PREFIX = "twofold-auto-"
    const val KEEP = 7

    fun fileName(date: LocalDate, encrypted: Boolean): String = PREFIX + date + (if (encrypted) "-encrypted" else "") + ".json"

    /**
     * The names to delete so that only the newest [keep] automatic backups stay. Only files that start with [PREFIX] are ever
     * considered, so nothing the person saved or put in the folder themselves is touched. The date inside the name orders them.
     */
    fun toDelete(names: List<String>, keep: Int = KEEP): List<String> =
        names.filter { it.startsWith(PREFIX) }.sortedDescending().drop(keep)
}

/** Why the last automatic backup did not happen. The screen turns it into words. */
enum class AutoBackupProblem { NO_FOLDER, FOLDER_GONE, PASSWORD_LOST, NO_SPACE, FAILED }

sealed interface AutoBackupOutcome {
    data class Saved(val records: Int) : AutoBackupOutcome
    data object NotSetUp : AutoBackupOutcome
    data class Problem(val problem: AutoBackupProblem) : AutoBackupOutcome
}

/** Keeps a short secret (the backup password) on this phone, encrypted with a key that never leaves the Android Keystore. */
@Singleton
class SecretBox @Inject constructor() {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val b64 = Base64.getEncoder()
        return b64.encodeToString(cipher.iv) + ":" + b64.encodeToString(sealed)
    }

    /** The secret, or null when it cannot be opened (for example the Keystore key was lost after a restore of the phone). */
    fun open(sealed: String): String? = try {
        val parts = sealed.split(":")
        val b64 = Base64.getDecoder()
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, b64.decode(parts[0])))
        String(cipher.doFinal(b64.decode(parts[1])), Charsets.UTF_8)
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "twofold-backup-password"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
    }
}

/** What the person chose for automatic backups. Kept on this phone only (a folder on this phone is a per-phone choice). */
data class AutoBackupSettings(
    val enabled: Boolean = false,
    /** The folder (a Storage Access Framework tree) the person picked, or null. */
    val folder: String? = null,
    val everyDays: Int = 1,
    val hasPassword: Boolean = false,
    val lastSuccessMs: Long? = null,
    val lastProblem: AutoBackupProblem? = null,
)

@Singleton
class AutoBackupStore @Inject constructor(
    @ApplicationContext context: Context,
    private val secrets: SecretBox,
) {
    private val prefs = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AutoBackupSettings> = _settings.asStateFlow()

    private fun read() = AutoBackupSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        folder = prefs.getString(KEY_FOLDER, null),
        everyDays = prefs.getInt(KEY_DAYS, 1),
        hasPassword = prefs.getString(KEY_PASSWORD, null) != null,
        lastSuccessMs = if (prefs.contains(KEY_LAST_OK)) prefs.getLong(KEY_LAST_OK, 0L) else null,
        lastProblem = prefs.getString(KEY_PROBLEM, null)?.let { name -> AutoBackupProblem.entries.firstOrNull { it.name == name } },
    )

    private fun commit(edit: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(edit).apply()
        _settings.value = read()
    }

    fun setFolder(uri: String) = commit { putString(KEY_FOLDER, uri) }
    fun setEnabled(on: Boolean) = commit { putBoolean(KEY_ENABLED, on) }
    fun setEveryDays(days: Int) = commit { putInt(KEY_DAYS, days) }

    /** An empty [password] removes it. */
    fun setPassword(password: String) = commit {
        if (password.isEmpty()) remove(KEY_PASSWORD) else putString(KEY_PASSWORD, secrets.seal(password))
    }

    /** Null when there is no password; throws nothing. [PasswordState.Lost] when one was set but cannot be opened any more. */
    fun password(): PasswordState {
        val sealed = prefs.getString(KEY_PASSWORD, null) ?: return PasswordState.None
        val plain = secrets.open(sealed) ?: return PasswordState.Lost
        return PasswordState.Set(plain)
    }

    fun recordSuccess(nowMs: Long) = commit { putLong(KEY_LAST_OK, nowMs); remove(KEY_PROBLEM) }
    fun recordProblem(problem: AutoBackupProblem) = commit { putString(KEY_PROBLEM, problem.name) }

    sealed interface PasswordState {
        data object None : PasswordState
        data object Lost : PasswordState
        data class Set(val value: String) : PasswordState
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_FOLDER = "folder"
        const val KEY_DAYS = "everyDays"
        const val KEY_PASSWORD = "password"
        const val KEY_LAST_OK = "lastSuccessMs"
        const val KEY_PROBLEM = "problem"
    }
}

/** Makes one automatic backup into the chosen folder. Never overwrites a file, and only ever deletes its own old ones. */
@Singleton
class AutoBackupRunner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val service: BackupService,
    private val store: AutoBackupStore,
    private val holder: ActiveSpaceHolder,
    private val spaceStore: ActiveSpaceStore,
    private val clock: Clock,
) {
    suspend fun run(): AutoBackupOutcome {
        val settings = store.settings.value
        val folder = settings.folder
        if (!settings.enabled) return AutoBackupOutcome.NotSetUp
        if (folder == null) return fail(AutoBackupProblem.NO_FOLDER)
        // An automatic backup must never silently fall back to an unprotected file when a password was chosen.
        val password = when (val state = store.password()) {
            AutoBackupStore.PasswordState.None -> null
            AutoBackupStore.PasswordState.Lost -> return fail(AutoBackupProblem.PASSWORD_LOST)
            is AutoBackupStore.PasswordState.Set -> state.value.toCharArray()
        }
        val space = holder.space.value ?: spaceStore.current() ?: return fail(AutoBackupProblem.NO_SPACE)
        val (bytes, records) = service.exportBytes(password, space).getOrElse { return fail(AutoBackupProblem.FAILED) }
        return try {
            write(Uri.parse(folder), AutoBackupNaming.fileName(LocalDate.now(clock), password != null), bytes)
            store.recordSuccess(clock.millis())
            AutoBackupOutcome.Saved(records)
        } catch (e: FolderGone) {
            fail(AutoBackupProblem.FOLDER_GONE)
        } catch (e: IOException) {
            Log.e(TAG, "Automatic backup failed", e)
            fail(AutoBackupProblem.FAILED)
        } catch (e: SecurityException) {
            fail(AutoBackupProblem.FOLDER_GONE)
        }
    }

    private fun fail(problem: AutoBackupProblem): AutoBackupOutcome {
        store.recordProblem(problem)
        return AutoBackupOutcome.Problem(problem)
    }

    private class FolderGone : Exception()

    private fun write(tree: Uri, name: String, bytes: ByteArray) {
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        // createDocument never replaces an existing file: if the name is taken the provider picks another one.
        val created = try {
            DocumentsContract.createDocument(resolver, parent, "application/json", name)
        } catch (e: IllegalArgumentException) {
            throw FolderGone()
        } catch (e: java.io.FileNotFoundException) {
            throw FolderGone()
        } ?: throw FolderGone()
        (resolver.openOutputStream(created, "wt") ?: throw IOException("Cannot open the new file")).use { it.write(bytes) }
        prune(tree)
    }

    private fun prune(tree: Uri) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val byName = LinkedHashMap<String, String>()
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { cursor ->
            while (cursor.moveToNext()) byName[cursor.getString(1)] = cursor.getString(0)
        }
        for (name in AutoBackupNaming.toDelete(byName.keys.toList())) {
            val id = byName[name] ?: continue
            try {
                DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id))
            } catch (e: Exception) {
                // An old file that cannot be deleted is left alone; the new backup is already safe.
                Log.w(TAG, "Could not delete an old automatic backup", e)
            }
        }
    }

    private companion object {
        const val TAG = "AutoBackupRunner"
    }
}

/** Runs [AutoBackupRunner] every day or week. WorkManager is allowed to pick a convenient moment (it is not exact on purpose). */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun runner(): AutoBackupRunner
    }

    override suspend fun doWork(): Result {
        val runner = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java).runner()
        return when (val outcome = runner.run()) {
            // A problem the person has to fix (folder, password) is shown on the screen; retrying would not help.
            is AutoBackupOutcome.Problem -> if (outcome.problem == AutoBackupProblem.FAILED) Result.retry() else Result.success()
            else -> Result.success()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "auto-backup"

        /** Starts, changes or stops the repeating job to match the settings. Safe to call at every start. */
        fun apply(context: Context, settings: AutoBackupSettings) {
            val manager = WorkManager.getInstance(context)
            if (!settings.enabled || settings.folder == null) {
                manager.cancelUniqueWork(UNIQUE_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(settings.everyDays.toLong(), TimeUnit.DAYS).build()
            manager.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
