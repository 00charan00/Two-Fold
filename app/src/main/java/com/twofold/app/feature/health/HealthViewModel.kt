package com.twofold.app.feature.health

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Which Health tab to show this person. It follows the gender saved on their shared member record. */
enum class HealthRole { LOADING, GIRL, BOY, UNKNOWN }

@HiltViewModel
class HealthViewModel @Inject constructor(session: SessionRepository) : ViewModel() {
    val role: StateFlow<HealthRole> = session.session
        .map { state ->
            when (state) {
                is SessionState.Paired -> state.me.gender.toRole()
                is SessionState.AwaitingPartner -> state.me.gender.toRole()
                else -> HealthRole.LOADING
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HealthRole.LOADING)

    private fun Gender?.toRole() = when (this) {
        Gender.GIRL -> HealthRole.GIRL
        Gender.BOY -> HealthRole.BOY
        null -> HealthRole.UNKNOWN
    }
}
