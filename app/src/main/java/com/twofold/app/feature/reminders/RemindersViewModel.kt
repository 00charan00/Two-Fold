package com.twofold.app.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.ReminderQueries
import com.twofold.app.domain.ReminderScopeFilter
import com.twofold.app.domain.ReminderSections
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.repository.ReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

data class RemindersUiState(
    val scopeFilter: ReminderScopeFilter = ReminderScopeFilter.ALL,
    val showCompleted: Boolean = false,
    val sections: ReminderSections = ReminderSections(emptyList(), emptyList(), emptyList()),
    val completed: List<Reminder> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val repository: ReminderRepository,
    private val clock: Clock,
) : ViewModel() {

    private val scopeFilter = MutableStateFlow(ReminderScopeFilter.ALL)
    private val showCompleted = MutableStateFlow(false)

    /** Re-evaluates "overdue" / "today" once a minute without any data changing. */
    private val minuteTicker = flow {
        while (true) {
            emit(clock.instant())
            delay(60_000)
        }
    }

    val state: StateFlow<RemindersUiState> = combine(
        repository.observeAll(), scopeFilter, showCompleted, minuteTicker,
    ) { all, filter, completed, now ->
        val visible = ReminderQueries.filter(all, filter)
        RemindersUiState(
            scopeFilter = filter,
            showCompleted = completed,
            sections = ReminderQueries.sections(visible, now, clock.zone),
            completed = ReminderQueries.completed(visible),
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemindersUiState())

    fun setScopeFilter(filter: ReminderScopeFilter) = scopeFilter.update { filter }

    fun setShowCompleted(show: Boolean) = showCompleted.update { show }

    fun toggleCompleted(reminder: Reminder) {
        viewModelScope.launch { repository.setCompleted(reminder.id, !reminder.completed) }
    }
}
