package com.twofold.app.data.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.twofold.app.domain.model.AuthException
import com.twofold.app.domain.model.AuthFailure
import com.twofold.app.domain.model.AuthUser
import com.twofold.app.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
) : AuthRepository {

    override val authUser: Flow<AuthUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toAuthUser()) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    override suspend fun signIn(email: String, password: String): Result<Unit> =
        authCall { auth.signInWithEmailAndPassword(email.trim(), password).await() }.map { }

    override suspend fun signUp(email: String, password: String): Result<Unit> =
        authCall { auth.createUserWithEmailAndPassword(email.trim(), password).await() }.map { }

    override suspend fun sendPasswordReset(email: String): Result<Unit> =
        authCall { auth.sendPasswordResetEmail(email.trim()).await() }.map { }

    override fun signOut() = auth.signOut()

    private fun FirebaseUser.toAuthUser() = AuthUser(uid = uid, email = email)

    private inline fun <T> authCall(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e.toAuthException())
        }
}

internal fun Throwable.toAuthException(): AuthException {
    val failure = when (this) {
        is FirebaseAuthWeakPasswordException -> AuthFailure.WeakPassword
        is FirebaseAuthUserCollisionException -> AuthFailure.EmailInUse
        is FirebaseAuthInvalidUserException -> AuthFailure.InvalidCredentials
        is FirebaseAuthInvalidCredentialsException ->
            if (errorCode == "ERROR_INVALID_EMAIL") AuthFailure.InvalidEmail else AuthFailure.InvalidCredentials
        is FirebaseNetworkException -> AuthFailure.Network
        is FirebaseTooManyRequestsException -> AuthFailure.TooManyRequests
        is FirebaseAuthException -> when (errorCode) {
            "ERROR_INVALID_EMAIL" -> AuthFailure.InvalidEmail
            "ERROR_EMAIL_ALREADY_IN_USE" -> AuthFailure.EmailInUse
            "ERROR_TOO_MANY_REQUESTS" -> AuthFailure.TooManyRequests
            else -> AuthFailure.Unknown
        }
        else -> AuthFailure.Unknown
    }
    return AuthException(failure, this)
}
