package com.twofold.app.feature.couple

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.model.Invite
import com.twofold.app.domain.repository.CoupleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InviteUiState(
    val invite: Invite? = null,
    val isLoading: Boolean = true,
    @StringRes val errorRes: Int? = null,
)

@HiltViewModel
class InviteViewModel @Inject constructor(
    private val couples: CoupleRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(InviteUiState())
    val state: StateFlow<InviteUiState> = _state.asStateFlow()

    private var started = false

    /** Shows the existing active invite if there is one, otherwise issues a new one. Safe to call repeatedly. */
    fun start(uid: String, coupleId: String) {
        if (started) return
        started = true
        viewModelScope.launch {
            val existing = couples.findActiveInvite(uid).getOrNull()
            if (existing != null && existing.coupleId == coupleId) {
                _state.update { it.copy(invite = existing, isLoading = false) }
            } else {
                issue(uid, coupleId)
            }
        }
    }

    fun regenerate(uid: String, coupleId: String) {
        if (_state.value.isLoading) return
        viewModelScope.launch { issue(uid, coupleId) }
    }

    private suspend fun issue(uid: String, coupleId: String) {
        _state.update { it.copy(isLoading = true, errorRes = null) }
        val result = couples.createInvite(uid, coupleId)
        _state.update {
            it.copy(
                invite = result.getOrNull() ?: it.invite,
                isLoading = false,
                errorRes = result.exceptionOrNull()?.coupleErrorRes(),
            )
        }
    }
}
