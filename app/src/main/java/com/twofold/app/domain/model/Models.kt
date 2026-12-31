package com.twofold.app.domain.model

import java.time.Instant

/** The signed-in Firebase Authentication identity. */
data class AuthUser(val uid: String, val email: String?)

/**
 * `users/{uid}` — one per account, private to that person. [coupleId] is null until the user creates or joins a
 * couple space. [about] holds gender, birthday and commitment date (all empty for people who signed up earlier).
 */
data class UserProfile(
    val uid: String,
    val displayName: String,
    val coupleId: String?,
    val about: AboutYou = AboutYou(),
)

/** `couples/{coupleId}/members/{uid}` — what the partner may see. [gender] is null until the person has chosen one. */
data class Member(val uid: String, val displayName: String, val gender: Gender? = null)

/** `couples/{coupleId}` */
data class Couple(val id: String, val createdBy: String, val memberIds: List<String>)

data class CoupleSnapshot(val couple: Couple, val members: List<Member>)

/** `invites/{code}` — the document ID is the secret code. */
data class Invite(val code: String, val coupleId: String, val expiresAt: Instant)

/** Everything the app root needs to decide which screen to show. */
sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class NeedsProfile(val user: AuthUser) : SessionState
    data class NeedsCouple(val profile: UserProfile) : SessionState
    data class AwaitingPartner(val profile: UserProfile, val couple: Couple, val me: Member) : SessionState
    data class Paired(val profile: UserProfile, val couple: Couple, val me: Member, val partner: Member) : SessionState
    data class Error(val cause: Throwable? = null) : SessionState
}
