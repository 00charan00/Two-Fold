package com.twofold.app.domain.vault

import com.twofold.app.domain.model.DeleteOutcome
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Where the vault stands for the person holding this phone. */
enum class VaultStatus {
    /** The space is still loading. */
    LOADING,

    /** Nobody has created the vault yet (no vault passphrase exists). */
    NOT_SET_UP,

    /** The vault exists but this phone does not have its key yet: the passphrase is needed. */
    LOCKED,

    /** This phone holds the key and can read every entry. */
    UNLOCKED,
}

/**
 * One saved login as the screens see it. [secret] is null when it cannot be opened on this phone (it was locked with a
 * different key, or was changed): the list still shows that it exists.
 */
data class VaultItem(
    val id: String,
    val ownerUid: String,
    val secret: VaultSecret?,
    val updatedAt: Instant,
    val pendingSync: Boolean,
)

sealed class VaultException(message: String) : Exception(message) {
    class NoActiveSpace : VaultException("No active couple space")
    class NotSetUp : VaultException("The vault has not been set up")
    class AlreadySetUp : VaultException("The vault already exists: unlock it with its passphrase")
    class Locked : VaultException("The vault is locked on this phone")
    class WrongPassphrase : VaultException("That is not the vault passphrase")
    class WeakPassphrase : VaultException("The passphrase is too short")

    /** Setting up needs the server (so two phones cannot create two different vaults), and it could not be reached. */
    class NeedsConnection : VaultException("Connect to the internet to set the vault up")
    class NotFound : VaultException("Entry not found")

    /** Only the owner changes an entry. */
    class NotAllowed : VaultException("Only the owner can change this entry")
    class Invalid(val problem: VaultProblem) : VaultException("Invalid entry: $problem")
}

/**
 * The couple's password vault. Every saved login is encrypted on the phone before it is stored or sent anywhere (see
 * [VaultCrypto]); both partners can read all entries once they have unlocked the vault, and only the owner creates,
 * edits or (with the partner's approval) deletes their own.
 */
interface VaultRepository {
    val status: Flow<VaultStatus>

    /** Every entry, decrypted when the vault is unlocked here, empty otherwise. Newest change first. */
    fun observeEntries(): Flow<List<VaultItem>>

    /** Creates the vault with [passphrase]. Needs the server, and fails with [VaultException.AlreadySetUp] if one exists. */
    suspend fun setUp(passphrase: CharArray): Result<Unit>

    /** Opens the vault on this phone and keeps its key in the phone's secure storage. */
    suspend fun unlock(passphrase: CharArray): Result<Unit>

    /** Forgets the key on this phone (the vault itself is untouched). */
    fun lock()

    /** Re-locks the vault key with a new passphrase; no entry needs rewriting. */
    suspend fun changePassphrase(old: CharArray, new: CharArray): Result<Unit>

    /** Creates a new entry (null [id]) or changes one of my own. Returns its id. */
    suspend fun save(id: String?, secret: VaultSecret): Result<String>

    /** Asks the partner for approval to delete (or deletes, if the partner already asked or there is nobody to ask). */
    suspend fun delete(id: String): Result<DeleteOutcome>
}
