package com.twofold.app.data.vault

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.data.local.VaultEntryDao
import com.twofold.app.data.local.VaultEntryEntity
import com.twofold.app.data.local.VaultMetaDao
import com.twofold.app.data.local.VaultMetaEntity
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Firestore field names of the vault collections. Keep in sync with `firestore.rules`. */
internal object VaultFields {
    const val OWNER_UID = "ownerUid"
    const val KEY_ID = "keyId"
    const val CIPHER = "cipher"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
    const val WRAPPED_KEY = "wrappedKey"
    const val SALT = "salt"
    const val IV = "iv"
    const val ITERATIONS = "iterations"
    const val CREATED_BY = "createdBy"
}

private fun DocumentSnapshot.millis(field: String): Long? = getTimestamp(field, ServerTimestampBehavior.ESTIMATE)?.toDate()?.time

internal fun DocumentSnapshot.toVaultEntryEntity(coupleId: String, pending: Boolean): VaultEntryEntity? {
    val owner = getString(VaultFields.OWNER_UID) ?: return null
    val keyId = getString(VaultFields.KEY_ID) ?: return null
    val cipher = getString(VaultFields.CIPHER) ?: return null
    val now = System.currentTimeMillis()
    return VaultEntryEntity(
        id = id, coupleId = coupleId, ownerUid = owner, keyId = keyId, cipher = cipher,
        createdAtMs = millis(VaultFields.CREATED_AT) ?: now, updatedAtMs = millis(VaultFields.UPDATED_AT) ?: now, pendingSync = pending,
    )
}

internal fun DocumentSnapshot.toVaultMetaEntity(coupleId: String, pending: Boolean): VaultMetaEntity? {
    val keyId = getString(VaultFields.KEY_ID) ?: return null
    val wrapped = getString(VaultFields.WRAPPED_KEY) ?: return null
    val salt = getString(VaultFields.SALT) ?: return null
    val iv = getString(VaultFields.IV) ?: return null
    val iterations = getLong(VaultFields.ITERATIONS)?.toInt() ?: return null
    return VaultMetaEntity(
        id = id, coupleId = coupleId, keyId = keyId, wrappedKey = wrapped, salt = salt, iv = iv, iterations = iterations,
        updatedAtMs = millis(VaultFields.UPDATED_AT) ?: System.currentTimeMillis(), pendingSync = pending,
    )
}

internal fun VaultEntryEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    VaultFields.OWNER_UID to ownerUid,
    VaultFields.KEY_ID to keyId,
    VaultFields.CIPHER to cipher,
    VaultFields.CREATED_AT to FieldValue.serverTimestamp(),
    VaultFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

internal fun VaultMetaEntity.toFirestoreCreate(createdBy: String): Map<String, Any?> = mapOf(
    VaultFields.KEY_ID to keyId,
    VaultFields.WRAPPED_KEY to wrappedKey,
    VaultFields.SALT to salt,
    VaultFields.IV to iv,
    VaultFields.ITERATIONS to iterations,
    VaultFields.CREATED_BY to createdBy,
    VaultFields.CREATED_AT to FieldValue.serverTimestamp(),
    VaultFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/** Remote side of the vault. An interface so the repository can be tested without Firebase. */
interface VaultRemote {
    /**
     * Creates the vault's meta document, but only if none exists, in one server round trip (a transaction, which cannot
     * be queued offline). Returns false when a vault already exists. Throws when the server cannot be reached.
     */
    suspend fun createMetaIfAbsent(space: ActiveSpace, entity: VaultMetaEntity): Boolean

    /** Locks the same vault key with a new passphrase. The key id never changes (the rules insist). */
    fun updateMeta(space: ActiveSpace, entity: VaultMetaEntity): RemoteWrite

    fun createEntry(space: ActiveSpace, entity: VaultEntryEntity): RemoteWrite

    fun updateEntry(space: ActiveSpace, id: String, keyId: String, cipher: String): RemoteWrite

    fun deleteEntry(space: ActiveSpace, id: String): RemoteWrite
}

@Singleton
class FirestoreVaultRemote @Inject constructor(
    private val paths: FirestorePaths,
) : VaultRemote {
    override suspend fun createMetaIfAbsent(space: ActiveSpace, entity: VaultMetaEntity): Boolean {
        val collection = paths.vaultMeta(space.coupleId)
        val ref = collection.document(FirestorePaths.VAULT_META_ID)
        val data = entity.toFirestoreCreate(space.uid)
        return collection.firestore.runTransaction { transaction ->
            if (transaction.get(ref).exists()) {
                false
            } else {
                transaction.set(ref, data)
                true
            }
        }.await()
    }

    override fun updateMeta(space: ActiveSpace, entity: VaultMetaEntity): RemoteWrite {
        val changes = mapOf(
            VaultFields.WRAPPED_KEY to entity.wrappedKey,
            VaultFields.SALT to entity.salt,
            VaultFields.IV to entity.iv,
            VaultFields.ITERATIONS to entity.iterations,
            VaultFields.UPDATED_AT to FieldValue.serverTimestamp(),
        )
        val task = paths.vaultMeta(space.coupleId).document(entity.id).update(changes)
        return RemoteWrite { task.await() }
    }

    override fun createEntry(space: ActiveSpace, entity: VaultEntryEntity): RemoteWrite {
        val task = paths.vaultEntries(space.coupleId).document(entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun updateEntry(space: ActiveSpace, id: String, keyId: String, cipher: String): RemoteWrite {
        val changes = mapOf(
            VaultFields.KEY_ID to keyId,
            VaultFields.CIPHER to cipher,
            VaultFields.UPDATED_AT to FieldValue.serverTimestamp(),
        )
        val task = paths.vaultEntries(space.coupleId).document(id).update(changes)
        return RemoteWrite { task.await() }
    }

    override fun deleteEntry(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.vaultEntries(space.coupleId).document(id).delete()
        return RemoteWrite { task.await() }
    }
}

@Singleton
class FirestoreVaultEntrySync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: VaultEntryDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.vaultEntries(space.coupleId), db = db, status = status,
        parse = { doc, pending -> doc.toVaultEntryEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll, deleteAll = dao::deleteAll, confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreVaultMetaSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: VaultMetaDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.vaultMeta(space.coupleId), db = db, status = status,
        parse = { doc, pending -> doc.toVaultMetaEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll, deleteAll = dao::deleteAll, confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
