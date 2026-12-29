package com.twofold.app.feature.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.InputValidators
import com.twofold.app.domain.repository.CoupleRepository
import com.twofold.app.feature.couple.coupleErrorRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val name: String = "",
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val couples: CoupleRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    fun onNameChange(value: String) = _state.update { it.copy(name = value, errorRes = null) }

    fun save(uid: String) {
        if (_state.value.isSaving) return
        val name = InputValidators.cleanDisplayName(_state.value.name)
        if (name == null) {
            _state.update { it.copy(errorRes = R.string.err_invalid_name) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = couples.createProfile(uid, name)
            _state.update {
                it.copy(
                    isSaving = false,
                    errorRes = result.exceptionOrNull()?.coupleErrorRes(),
                )
            }
        }
    }
}
