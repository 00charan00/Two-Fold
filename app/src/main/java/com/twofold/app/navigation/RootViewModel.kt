package com.twofold.app.navigation

import androidx.lifecycle.ViewModel
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.AuthRepository
import com.twofold.app.domain.repository.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import androidx.lifecycle.viewModelScope
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    private val auth: AuthRepository,
) : ViewModel() {

    private val retryTrigger = MutableStateFlow(0)

    val state: StateFlow<SessionState> = retryTrigger
        .flatMapLatest { sessionRepository.session }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Loading)

    /** Restarts the session listeners (used by the error screen). */
    fun retry() = retryTrigger.update { it + 1 }

    fun signOut() = auth.signOut()
}
