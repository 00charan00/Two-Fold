package com.twofold.app.feature.auth

import androidx.annotation.StringRes
import com.twofold.app.R
import com.twofold.app.domain.model.AuthException
import com.twofold.app.domain.model.AuthFailure

@StringRes
fun Throwable.authErrorRes(): Int = when ((this as? AuthException)?.failure) {
    AuthFailure.InvalidCredentials -> R.string.err_invalid_credentials
    AuthFailure.InvalidEmail -> R.string.err_invalid_email
    AuthFailure.EmailInUse -> R.string.err_email_in_use
    AuthFailure.WeakPassword -> R.string.err_weak_password
    AuthFailure.Network -> R.string.err_network
    AuthFailure.TooManyRequests -> R.string.err_too_many_requests
    AuthFailure.Unknown, null -> R.string.err_unknown
}
