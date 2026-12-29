package com.twofold.app.feature.couple

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.domain.repository.CoupleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val code: String = "",
    val isBusy: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

@HiltViewModel
class CoupleOnboardingViewModel @Inject constructor(
    private val couples: CoupleRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    fun onCodeChange(value: String) = _state.update { it.copy(code = value.take(MAX_CODE_INPUT), errorRes = null) }

    fun createSpace(profile: UserProfile) = run { couples.createCouple(profile.uid, profile.displayName).map { } }

    fun join(profile: UserProfile) = run { couples.joinCouple(profile.uid, profile.displayName, _state.value.code) }

    // On success the session state changes and this screen leaves composition; only failures need UI.
    private fun run(block: suspend () -> Result<Unit>) {
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true, errorRes = null) }
        viewModelScope.launch {
            val result = block()
            _state.update { it.copy(isBusy = false, errorRes = result.exceptionOrNull()?.coupleErrorRes()) }
        }
    }

    private companion object {
        // "ABCDE-FGHJK" plus a little slack for stray spaces.
        const val MAX_CODE_INPUT = 16
    }
}
