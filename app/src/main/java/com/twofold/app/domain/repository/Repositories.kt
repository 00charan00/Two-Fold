package com.twofold.app.domain.repository

import com.twofold.app.domain.model.AboutYou
import com.twofold.app.domain.model.AuthUser
import com.twofold.app.domain.model.CoupleSnapshot
import com.twofold.app.domain.model.Invite
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    /** Emits the current user (or null) and every later change. */
    val authUser: Flow<AuthUser?>

    /** Failures carry an [com.twofold.app.domain.model.AuthException]. */
    suspend fun signIn(email: String, password: String): Result<Unit>

    suspend fun signUp(email: String, password: String): Result<Unit>

    suspend fun sendPasswordReset(email: String): Result<Unit>

    fun signOut()
}

/**
 * Profile and couple-space operations. All writes here are Firestore *transactions*, so they need a
 * connection and fail fast when offline instead of being silently queued (a queued "join" that
 * applied hours later would be surprising). Failures carry a
 * [com.twofold.app.domain.model.CoupleException].
 */
interface CoupleRepository {
    /** Emits null if the profile document does not exist (confirmed by the server). */
    fun observeProfile(uid: String): Flow<UserProfile?>

    /** Emits null if the couple document is missing or unreadable. */
    fun observeCouple(coupleId: String): Flow<CoupleSnapshot?>

    /** Creates the profile (or renames an existing one). [about] is stored too when it has anything in it. */
    suspend fun createProfile(uid: String, displayName: String, about: AboutYou = AboutYou()): Result<Unit>

    /**
     * Saves "About you" answers on the private profile and, when [coupleId] is known, publishes the gender on the shared
     * member record. A gender that is already saved is never changed (the call fails with
     * [com.twofold.app.domain.model.CoupleException.Rejected] if it differs).
     */
    suspend fun saveAbout(uid: String, coupleId: String?, about: AboutYou): Result<Unit>

    /** Creates a new couple space with [uid] as its first member. Returns the couple ID. */
    suspend fun createCouple(uid: String, displayName: String): Result<String>

    suspend fun createInvite(uid: String, coupleId: String): Result<Invite>

    /** The newest unused, unexpired invite created by [uid], if any. */
    suspend fun findActiveInvite(uid: String): Result<Invite?>

    suspend fun joinCouple(uid: String, displayName: String, rawCode: String): Result<Unit>
}

interface SessionRepository {
    val session: Flow<SessionState>
}
