package com.twofold.app.feature.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.InputValidators
import com.twofold.app.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val isSignUp: Boolean = false,
    val isLoading: Boolean = false,
    @StringRes val errorRes: Int? = null,
    @StringRes val infoRes: Int? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val auth: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        // This ViewModel outlives the sign-in screen (it is scoped to the activity). Wipe the form as soon as
        // someone is signed in, so a password never stays in memory and the next person to sign in on this
        // device does not see the previous user's email.
        viewModelScope.launch {
            auth.authUser.filterNotNull().collect { _state.value = AuthUiState() }
        }
    }

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, errorRes = null, infoRes = null) }

    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, errorRes = null, infoRes = null) }

    fun toggleMode() = _state.update { it.copy(isSignUp = !it.isSignUp, errorRes = null, infoRes = null) }

    fun submit() {
        val current = _state.value
        if (current.isLoading) return
        val validationError = when {
            !InputValidators.isValidEmail(current.email) -> R.string.err_invalid_email
            current.isSignUp && !InputValidators.isValidPassword(current.password) -> R.string.err_password_short
            !current.isSignUp && current.password.isEmpty() -> R.string.err_password_empty
            else -> null
        }
        if (validationError != null) {
            _state.update { it.copy(errorRes = validationError, infoRes = null) }
            return
        }
        _state.update { it.copy(isLoading = true, errorRes = null, infoRes = null) }
        viewModelScope.launch {
            val result = if (current.isSignUp) {
                auth.signUp(current.email, current.password)
            } else {
                auth.signIn(current.email, current.password)
            }
            // On success the session flips and this screen leaves composition; only failures need UI.
            _state.update { it.copy(isLoading = false, errorRes = result.exceptionOrNull()?.authErrorRes()) }
        }
    }

    fun resetPassword() {
        val current = _state.value
        if (current.isLoading) return
        if (!InputValidators.isValidEmail(current.email)) {
            _state.update { it.copy(errorRes = R.string.err_invalid_email, infoRes = null) }
            return
        }
        _state.update { it.copy(isLoading = true, errorRes = null, infoRes = null) }
        viewModelScope.launch {
            val result = auth.sendPasswordReset(current.email)
            _state.update {
                it.copy(
                    isLoading = false,
                    errorRes = result.exceptionOrNull()?.authErrorRes(),
                    // Same message whether or not the account exists, to avoid revealing registered emails.
                    infoRes = if (result.isSuccess) R.string.auth_reset_sent else null,
                )
            }
        }
    }
}
