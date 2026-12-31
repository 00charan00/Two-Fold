package com.twofold.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

/** Whether the person holding this phone is the Girl (true), the Boy (false) or has not chosen yet (null). Drives blue and pink. */
@HiltViewModel
class PersonColorViewModel @Inject constructor(session: SessionRepository) : ViewModel() {
    val meIsGirl: StateFlow<Boolean?> = session.session
        .map { state ->
            val gender = when (state) {
                is SessionState.Paired -> state.me.gender
                is SessionState.AwaitingPartner -> state.me.gender
                else -> null
            }
            gender?.let { it == Gender.GIRL }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun rememberMeIsGirl(viewModel: PersonColorViewModel = hiltViewModel()): Boolean? {
    val value by viewModel.meIsGirl.collectAsStateWithLifecycle()
    return value
}
