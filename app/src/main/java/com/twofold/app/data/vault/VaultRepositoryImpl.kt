package com.twofold.app.data.vault

import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.data.local.DeleteRequestDao
import com.twofold.app.data.local.VaultEntryDao
import com.twofold.app.data.local.VaultEntryEntity
import com.twofold.app.data.local.VaultMetaDao
import com.twofold.app.data.local.VaultMetaEntity
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.DeleteOutcome
import com.twofold.app.domain.model.DeleteRequest
import com.twofold.app.domain.vault.VaultCrypto
import com.twofold.app.domain.vault.VaultException
import com.twofold.app.domain.vault.VaultItem
import com.twofold.app.domain.vault.VaultRepository
import com.twofold.app.domain.vault.VaultSecret
import com.twofold.app.domain.vault.VaultStatus
import com.twofold.app.domain.vault.VaultValidation
import com.twofold.app.domain.vault.WrappedVaultKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first password vault. Every entry is encrypted on the phone ([VaultCrypto]) before anything is written, so the
 * local database and Firestore only ever hold scrambled text. The vault key is kept on this phone in the Keystore-protected
 * [VaultKeyStore] after the passphrase has been typed once.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class VaultRepositoryImpl @Inject constructor(
    private val entries: VaultEntryDao,
    private val metas: VaultMetaDao,
    private val remote: VaultRemote,
    private val keys: VaultKeyStore,
    private val holder: ActiveSpaceHolder,
    private val tracker: WriteTracker,
    private val gate: DeleteGate,
    private val deleteRequests: DeleteRequestDao,
    private val clock: Clock,
) : VaultRepository {

    private fun now(): Long = clock.millis()

    override val status: Flow<VaultStatus> = combine(holder.space, metas.observe(), keys.changes) { space, meta, _ ->
        when {
            space == null -> VaultStatus.LOADING
            meta == null -> VaultStatus.NOT_SET_UP
            keys.load(space.uid, meta.keyId) != null -> VaultStatus.UNLOCKED
            else -> VaultStatus.LOCKED
        }
    }

    override fun observeEntries(): Flow<List<VaultItem>> = holder.space.flatMapLatest { space ->
        if (space == null) {
            flowOf(emptyList())
        } else {
            combine(entries.observeAll(), metas.observe(), keys.changes) { rows, meta, _ ->
                val key = meta?.let { keys.load(space.uid, it.keyId) }
                if (key == null) {
                    emptyList()
                } else {
                    rows.map { row ->
                        VaultItem(
                            id = row.id,
                            ownerUid = row.ownerUid,
                            // An entry locked with another key (or changed) cannot be opened: it shows up without details.
                            secret = if (row.keyId == meta.keyId) VaultCrypto.decrypt(row.cipher, key, row.id) else null,
                            updatedAt = Instant.ofEpochMilli(row.updatedAtMs),
                            pendingSync = row.pendingSync,
                        )
                    }
                }
            }.flowOn(Dispatchers.Default)
        }
    }

    override suspend fun setUp(passphrase: CharArray): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(VaultException.NoActiveSpace())
        if (passphrase.size < VaultCrypto.MIN_PASSPHRASE) return Result.failure(VaultException.WeakPassphrase())
        if (metas.get() != null) return Result.failure(VaultException.AlreadySetUp())
        return withContext(Dispatchers.Default) {
            val vaultKey = VaultCrypto.newVaultKey()
            val keyId = VaultCrypto.newKeyId()
            val wrapped = VaultCrypto.wrap(vaultKey, keyId, passphrase)
            val entity = wrapped.toMetaEntity(space.coupleId, now(), pending = false)
            val created = try {
                withTimeout(SETUP_TIMEOUT_MS) { remote.createMetaIfAbsent(space, entity) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withContext Result.failure(VaultException.NeedsConnection())
            }
            if (!created) return@withContext Result.failure(VaultException.AlreadySetUp())
            metas.upsert(entity)
            keys.save(space.uid, keyId, vaultKey)
            Result.success(Unit)
        }
    }

    override suspend fun unlock(passphrase: CharArray): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(VaultException.NoActiveSpace())
        val meta = metas.get() ?: return Result.failure(VaultException.NotSetUp())
        return withContext(Dispatchers.Default) {
            val key = VaultCrypto.unwrap(meta.toWrapped(), passphrase) ?: return@withContext Result.failure(VaultException.WrongPassphrase())
            keys.save(space.uid, meta.keyId, key)
            Result.success(Unit)
        }
    }

    override fun lock() {
        val space = holder.space.value ?: return
        keys.clear(space.uid)
    }

    override suspend fun changePassphrase(old: CharArray, new: CharArray): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(VaultException.NoActiveSpace())
        val meta = metas.get() ?: return Result.failure(VaultException.NotSetUp())
        if (new.size < VaultCrypto.MIN_PASSPHRASE) return Result.failure(VaultException.WeakPassphrase())
        return withContext(Dispatchers.Default) {
            val key = VaultCrypto.unwrap(meta.toWrapped(), old) ?: return@withContext Result.failure(VaultException.WrongPassphrase())
            val rewrapped = VaultCrypto.wrap(key, meta.keyId, new).toMetaEntity(space.coupleId, now(), pending = true)
            metas.upsert(rewrapped)
            tracker.track(remote.updateMeta(space, rewrapped))
            keys.save(space.uid, meta.keyId, key)
            Result.success(Unit)
        }
    }

    override suspend fun save(id: String?, secret: VaultSecret): Result<String> {
        val space = holder.space.value ?: return Result.failure(VaultException.NoActiveSpace())
        val meta = metas.get() ?: return Result.failure(VaultException.NotSetUp())
        val key = keys.load(space.uid, meta.keyId) ?: return Result.failure(VaultException.Locked())
        val clean = secret.copy(
            name = secret.name.trim(), username = secret.username.trim(), website = secret.website.trim(),
            category = secret.category.trim(), note = secret.note.trim(),
        )
        VaultValidation.problem(clean)?.let { return Result.failure(VaultException.Invalid(it)) }
        val t = now()
        if (id == null) {
            val newId = UUID.randomUUID().toString()
            val entity = VaultEntryEntity(
                id = newId, coupleId = space.coupleId, ownerUid = space.uid, keyId = meta.keyId,
                cipher = withContext(Dispatchers.Default) { VaultCrypto.encrypt(clean, key, newId) },
                createdAtMs = t, updatedAtMs = t, pendingSync = true,
            )
            entries.upsert(entity)
            tracker.track(remote.createEntry(space, entity))
            return Result.success(newId)
        }
        val existing = entries.get(id) ?: return Result.failure(VaultException.NotFound())
        if (existing.ownerUid != space.uid) return Result.failure(VaultException.NotAllowed())
        val cipher = withContext(Dispatchers.Default) { VaultCrypto.encrypt(clean, key, id) }
        entries.upsert(existing.copy(keyId = meta.keyId, cipher = cipher, updatedAtMs = t, pendingSync = true))
        tracker.track(remote.updateEntry(space, id, meta.keyId, cipher))
        return Result.success(id)
    }

    override suspend fun delete(id: String): Result<DeleteOutcome> {
        val space = holder.space.value ?: return Result.failure(VaultException.NoActiveSpace())
        val existing = entries.get(id) ?: return Result.failure(VaultException.NotFound())
        if (existing.ownerUid != space.uid) {
            // Only the owner may ask to delete. The partner may only approve a request the owner has already made.
            val request = deleteRequests.get(DeleteRequest.idFor(DeletableKind.VAULT_ENTRY, id))
            if (request == null || request.requestedBy == space.uid) return Result.failure(VaultException.NotAllowed())
        }
        // The request's title is stored in plain text, so it must not name the account: it says only "Saved login".
        val outcome = gate.guard(DeletableKind.VAULT_ENTRY, id, GENERIC_TITLE, shared = true) {
            entries.delete(id)
            tracker.track(remote.deleteEntry(space, id))
        }
        return Result.success(outcome)
    }

    private fun WrappedVaultKey.toMetaEntity(coupleId: String, updatedAtMs: Long, pending: Boolean) = VaultMetaEntity(
        id = com.twofold.app.core.firestore.FirestorePaths.VAULT_META_ID, coupleId = coupleId, keyId = keyId,
        wrappedKey = wrapped, salt = salt, iv = iv, iterations = iterations, updatedAtMs = updatedAtMs, pendingSync = pending,
    )

    private fun VaultMetaEntity.toWrapped() = WrappedVaultKey(keyId = keyId, wrapped = wrappedKey, salt = salt, iv = iv, iterations = iterations)

    companion object {
        const val GENERIC_TITLE = "Saved login"
        private const val SETUP_TIMEOUT_MS = 15_000L
    }
}
