package com.twofold.app.domain.model

enum class AuthFailure {
    InvalidCredentials,
    InvalidEmail,
    EmailInUse,
    WeakPassword,
    Network,
    TooManyRequests,
    Unknown,
}

class AuthException(val failure: AuthFailure, cause: Throwable? = null) : Exception(failure.name, cause)

/** Failures of the pairing flow (create space, invite, join). */
sealed class CoupleException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The code is malformed or does not exist. */
    class InvalidCode : CoupleException("Invalid invite code")

    class CodeExpired : CoupleException("Invite code expired")

    class CodeAlreadyUsed : CoupleException("Invite code already used")

    /** A user tried to join the space they created. */
    class OwnInvite : CoupleException("Cannot use your own invite")

    class AlreadyInCouple : CoupleException("Already in a couple space")

    /** Space already has two members, so no invite can be issued. */
    class SpaceFull : CoupleException("Couple space is full")

    /** Pairing writes need the server; they are never queued offline. */
    class Offline(cause: Throwable? = null) : CoupleException("Offline", cause)

    /**
     * The security rules refused the operation. For a join this means the code was
     * invalid/used/expired or the space was filled in the meantime; rules deliberately give no detail.
     */
    class Rejected(cause: Throwable? = null) : CoupleException("Rejected by security rules", cause)

    class Unknown(cause: Throwable? = null) : CoupleException("Unknown error", cause)
}
