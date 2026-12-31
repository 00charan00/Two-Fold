package com.twofold.app.data.couple

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.domain.InviteCode
import com.twofold.app.domain.model.AboutYou
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.model.Couple
import com.twofold.app.domain.model.CoupleException
import com.twofold.app.domain.model.CoupleSnapshot
import com.twofold.app.domain.model.Invite
import com.twofold.app.domain.model.Member
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.domain.repository.CoupleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firestore implementation of profile and pairing operations.
 *
 * Pairing writes use transactions on purpose: a transaction needs the server and fails when offline,
 * whereas an ordinary write would be queued and could apply much later.
 * Authorization is enforced by `firestore.rules`; the checks here only produce friendly errors.
 */
@Singleton
class FirestoreCoupleRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val paths: FirestorePaths,
) : CoupleRepository {

    // ---------------------------------------------------------------- observing

    override fun observeProfile(uid: String): Flow<UserProfile?> = callbackFlow<UserProfile?> {
        val registration = paths.user(uid).addSnapshotListener { snap, error ->
            when {
                error != null -> close(error)
                snap == null -> Unit
                // A missing doc reported from an empty cache is "unknown yet", not "does not exist".
                !snap.exists() -> if (!snap.metadata.isFromCache) trySend(null)
                else -> trySend(
                    UserProfile(
                        uid = uid,
                        displayName = snap.getString(F_DISPLAY_NAME).orEmpty(),
                        coupleId = snap.getString(F_COUPLE_ID),
                        about = AboutYou(
                            gender = Gender.fromKey(snap.getString(F_GENDER)),
                            birthday = snap.getString(F_BIRTHDAY)?.toLocalDateOrNull(),
                            commitmentDate = snap.getString(F_COMMITMENT_DATE)?.toLocalDateOrNull(),
                        ),
                    ),
                )
            }
        }
        awaitClose { registration.remove() }
    }.distinctUntilChanged()

    override fun observeCouple(coupleId: String): Flow<CoupleSnapshot?> {
        val couple = callbackFlow<Couple?> {
            val registration = paths.couple(coupleId).addSnapshotListener { snap, error ->
                when {
                    error != null -> close(error)
                    snap == null -> Unit
                    else -> trySend(snap.toCouple())
                }
            }
            awaitClose { registration.remove() }
        }
        val members = callbackFlow<List<Member>> {
            val registration = paths.members(coupleId).addSnapshotListener { snap, error ->
                when {
                    error != null -> close(error)
                    snap == null -> Unit
                    else -> trySend(snap.documents.map { it.toMember() })
                }
            }
            awaitClose { registration.remove() }
        }
        return combine(couple, members) { c, m -> c?.let { CoupleSnapshot(it, m) } }.distinctUntilChanged()
    }

    // ---------------------------------------------------------------- writes

    override suspend fun createProfile(uid: String, displayName: String, about: AboutYou): Result<Unit> = coupleCall {
        val ref = paths.user(uid)
        db.runTransaction { tx ->
            val existing = tx.get(ref)
            if (existing.exists()) {
                // Never overwrite an existing profile (it may already be linked to a couple).
                tx.update(ref, F_DISPLAY_NAME, displayName)
            } else {
                tx.set(
                    ref,
                    mapOf(
                        F_DISPLAY_NAME to displayName,
                        F_COUPLE_ID to null,
                        F_CREATED_AT to FieldValue.serverTimestamp(),
                    ) + about.toFields(),
                )
            }
            null
        }.await()
    }.map { }

    override suspend fun saveAbout(uid: String, coupleId: String?, about: AboutYou): Result<Unit> = coupleCall {
        val userRef = paths.user(uid)
        db.runTransaction { tx ->
            val user = tx.get(userRef)
            if (!user.exists()) throw CoupleException.Unknown(IllegalStateException("No profile for $uid"))
            val savedGender = Gender.fromKey(user.getString(F_GENDER))
            if (savedGender != null && about.gender != null && about.gender != savedGender) {
                throw CoupleException.Rejected(IllegalStateException("Gender is locked"))
            }
            // The gender that ends up on the profile: the saved one is never replaced.
            val gender = savedGender ?: about.gender
            // All reads first: a transaction may not read after it has written.
            val memberRef = coupleId?.let { paths.member(it, uid) }
            val member = if (memberRef != null && gender != null) tx.get(memberRef) else null
            val changes = about.copy(gender = if (savedGender == null) about.gender else null).toFields()
            if (changes.isNotEmpty()) tx.update(userRef, changes)
            if (member != null && memberRef != null && member.exists() && member.getString(F_GENDER) == null) {
                tx.update(memberRef, F_GENDER, gender!!.key)
            }
            null
        }.await()
    }.map { }

    override suspend fun createCouple(uid: String, displayName: String): Result<String> = coupleCall {
        val userRef = paths.user(uid)
        val coupleRef = paths.couples().document()
        val memberRef = paths.member(coupleRef.id, uid)
        db.runTransaction { tx ->
            val user = tx.get(userRef)
            if (user.getString(F_COUPLE_ID) != null) throw CoupleException.AlreadyInCouple()
            tx.set(
                coupleRef,
                mapOf(
                    F_CREATED_BY to uid,
                    F_MEMBER_IDS to listOf(uid),
                    F_MEMBER_COUNT to 1L,
                    F_CREATED_AT to FieldValue.serverTimestamp(),
                ),
            )
            tx.set(
                memberRef,
                mapOf(F_DISPLAY_NAME to displayName, F_JOINED_AT to FieldValue.serverTimestamp()) +
                    genderField(user.getString(F_GENDER)),
            )
            tx.update(userRef, F_COUPLE_ID, coupleRef.id)
            null
        }.await()
        coupleRef.id
    }

    override suspend fun createInvite(uid: String, coupleId: String): Result<Invite> = coupleCall {
        val expiresAt = Instant.now().plus(INVITE_VALIDITY)
        val code = InviteCode.generate()
        val inviteRef = paths.invite(code)
        db.runTransaction { tx ->
            val couple = tx.get(paths.couple(coupleId))
            if ((couple.getLong(F_MEMBER_COUNT) ?: 0L) >= 2L) throw CoupleException.SpaceFull()
            // 49-bit random codes: a collision is practically impossible, but never overwrite one.
            check(!tx.get(inviteRef).exists()) { "Invite code collision" }
            tx.set(
                inviteRef,
                mapOf(
                    F_COUPLE_ID to coupleId,
                    F_CREATED_BY to uid,
                    F_CREATED_AT to FieldValue.serverTimestamp(),
                    F_EXPIRES_AT to Timestamp(expiresAt.epochSecond, 0),
                    F_USED to false,
                    F_USED_BY to null,
                ),
            )
            null
        }.await()
        Invite(code = code, coupleId = coupleId, expiresAt = Instant.ofEpochSecond(expiresAt.epochSecond))
    }

    override suspend fun findActiveInvite(uid: String): Result<Invite?> = coupleCall {
        val now = Instant.now()
        // The rules allow listing only one's own invites; filtering is done locally (few documents).
        paths.invites().whereEqualTo(F_CREATED_BY, uid).get().await().documents
            .mapNotNull { doc ->
                val expiresAt = doc.getTimestamp(F_EXPIRES_AT)?.toDate()?.toInstant() ?: return@mapNotNull null
                val coupleId = doc.getString(F_COUPLE_ID) ?: return@mapNotNull null
                if (doc.getBoolean(F_USED) != false || !expiresAt.isAfter(now)) return@mapNotNull null
                Invite(doc.id, coupleId, expiresAt)
            }
            .maxByOrNull { it.expiresAt }
    }

    override suspend fun joinCouple(uid: String, displayName: String, rawCode: String): Result<Unit> = coupleCall {
        val code = InviteCode.normalize(rawCode) ?: throw CoupleException.InvalidCode()
        val inviteRef = paths.invite(code)
        val userRef = paths.user(uid)
        db.runTransaction { tx ->
            val invite = tx.get(inviteRef)
            if (!invite.exists()) throw CoupleException.InvalidCode()
            val coupleId = invite.getString(F_COUPLE_ID) ?: throw CoupleException.InvalidCode()
            if (invite.getBoolean(F_USED) != false) throw CoupleException.CodeAlreadyUsed()
            val expiresAt = invite.getTimestamp(F_EXPIRES_AT)?.toDate()?.toInstant()
            if (expiresAt == null || !expiresAt.isAfter(Instant.now())) throw CoupleException.CodeExpired()
            if (invite.getString(F_CREATED_BY) == uid) throw CoupleException.OwnInvite()
            val joiner = tx.get(userRef)
            if (joiner.getString(F_COUPLE_ID) != null) throw CoupleException.AlreadyInCouple()

            // The joiner cannot read the couple document yet; the rules verify it still has one member.
            tx.update(inviteRef, mapOf(F_USED to true, F_USED_BY to uid))
            tx.update(
                paths.couple(coupleId),
                mapOf(
                    F_MEMBER_IDS to FieldValue.arrayUnion(uid),
                    F_MEMBER_COUNT to FieldValue.increment(1),
                ),
            )
            tx.set(
                paths.member(coupleId, uid),
                mapOf(
                    F_DISPLAY_NAME to displayName,
                    F_JOINED_AT to FieldValue.serverTimestamp(),
                    F_INVITE_CODE to code,
                ) + genderField(joiner.getString(F_GENDER)),
            )
            tx.update(userRef, F_COUPLE_ID, coupleId)
            null
        }.await()
    }.map { }

    // ---------------------------------------------------------------- helpers

    private inline fun <T> coupleCall(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e.toCoupleException())
        }

    private fun DocumentSnapshot.toCouple(): Couple? {
        if (!exists()) return null
        @Suppress("UNCHECKED_CAST")
        val ids = get(F_MEMBER_IDS) as? List<String> ?: return null
        return Couple(id = id, createdBy = getString(F_CREATED_BY).orEmpty(), memberIds = ids)
    }

    private fun DocumentSnapshot.toMember() =
        Member(uid = id, displayName = getString(F_DISPLAY_NAME).orEmpty(), gender = Gender.fromKey(getString(F_GENDER)))

    private fun String.toLocalDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

    /** Only the answers that are set, as Firestore fields (dates as YYYY-MM-DD text). */
    private fun AboutYou.toFields(): Map<String, Any> = buildMap {
        gender?.let { put(F_GENDER, it.key) }
        birthday?.let { put(F_BIRTHDAY, it.toString()) }
        commitmentDate?.let { put(F_COMMITMENT_DATE, it.toString()) }
    }

    /** The member record only carries a gender that is a valid key (the rules check it matches the profile). */
    private fun genderField(key: String?): Map<String, Any> =
        Gender.fromKey(key)?.let { mapOf(F_GENDER to it.key) } ?: emptyMap()

    companion object {
        /** Invites are valid for 24 hours; the rules accept up to 25 h to tolerate clock skew. */
        val INVITE_VALIDITY: Duration = Duration.ofHours(24)

        const val F_DISPLAY_NAME = "displayName"
        const val F_GENDER = "gender"
        const val F_BIRTHDAY = "birthday"
        const val F_COMMITMENT_DATE = "commitmentDate"
        const val F_COUPLE_ID = "coupleId"
        const val F_CREATED_AT = "createdAt"
        const val F_CREATED_BY = "createdBy"
        const val F_MEMBER_IDS = "memberIds"
        const val F_MEMBER_COUNT = "memberCount"
        const val F_JOINED_AT = "joinedAt"
        const val F_INVITE_CODE = "inviteCode"
        const val F_EXPIRES_AT = "expiresAt"
        const val F_USED = "used"
        const val F_USED_BY = "usedBy"
    }
}

/** Finds a [CoupleException] thrown inside a transaction (the SDK may wrap it) or maps Firestore errors. */
internal fun Throwable.toCoupleException(): CoupleException {
    var current: Throwable? = this
    while (current != null) {
        if (current is CoupleException) return current
        current = current.cause
    }
    val firestore = generateSequence(this) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    return when (firestore?.code) {
        Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED -> CoupleException.Offline(this)
        Code.PERMISSION_DENIED -> CoupleException.Rejected(this)
        else -> CoupleException.Unknown(this)
    }
}
