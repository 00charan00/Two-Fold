package com.twofold.app.feature.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.InputValidators
import com.twofold.app.domain.model.AboutYou
import com.twofold.app.domain.model.AboutYouValidation
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.repository.CoupleRepository
import com.twofold.app.feature.couple.coupleErrorRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class ProfileUiState(
    val name: String = "",
    val about: AboutYou = AboutYou(),
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

/** Sign-up profile: the name, plus gender and birthday (required) and the day you got together (optional). */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val couples: CoupleRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    fun onNameChange(value: String) = _state.update { it.copy(name = value, errorRes = null) }

    fun onGender(value: Gender) = _state.update { it.copy(about = it.about.copy(gender = value), errorRes = null) }

    fun onBirthday(value: LocalDate) = _state.update { it.copy(about = it.about.copy(birthday = value), errorRes = null) }

    fun onCommitment(value: LocalDate?) = _state.update { it.copy(about = it.about.copy(commitmentDate = value), errorRes = null) }

    fun save(uid: String) {
        if (_state.value.isSaving) return
        val name = InputValidators.cleanDisplayName(_state.value.name)
        if (name == null) {
            _state.update { it.copy(errorRes = R.string.err_invalid_name) }
            return
        }
        val about = _state.value.about
        AboutYouValidation.validate(about, saved = AboutYou(), today = LocalDate.now(clock), requireAll = true)?.let { problem ->
            _state.update { it.copy(errorRes = problem.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = couples.createProfile(uid, name, about)
            _state.update {
                it.copy(
                    isSaving = false,
                    errorRes = result.exceptionOrNull()?.coupleErrorRes(),
                )
            }
        }
    }
}
