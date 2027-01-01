package com.twofold.app.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.ReminderQueries
import com.twofold.app.domain.ReminderScopeFilter
import com.twofold.app.domain.ReminderSections
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.repository.ReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

data class RemindersUiState(
    val scopeFilter: ReminderScopeFilter = ReminderScopeFilter.ALL,
    val showCompleted: Boolean = false,
    val sections: ReminderSections = ReminderSections(emptyList(), emptyList(), emptyList()),
    val completed: List<Reminder> = emptyList(),
    val isLoading: Boolean = true,
)

/** One-off messages shown after ticking a reminder, so the result is never a silent surprise. */
sealed interface RemindersEvent {
    /** A one-time reminder was moved to Completed. */
    data class Done(val id: String, val title: String) : RemindersEvent

    /** A repeating reminder stayed open and rolled forward to [nextDue]; [previousDue] is kept for Undo. */
    data class RolledForward(val id: String, val title: String, val previousDue: Instant, val nextDue: Instant) : RemindersEvent
}

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val repository: ReminderRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    /** Who is signed in and what the two partners are called, so the list can mark the partner's "just me" reminders read-only. */
    val myUid: StateFlow<String?> = holder.space.map { it?.uid }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val names: StateFlow<Map<String, String>> = directory.names

    private val scopeFilter = MutableStateFlow(ReminderScopeFilter.ALL)
    private val showCompleted = MutableStateFlow(false)
    private val eventChannel = Channel<RemindersEvent>(Channel.BUFFERED)
    val events: Flow<RemindersEvent> = eventChannel.receiveAsFlow()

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

    /** The delete icon on a row. A shared reminder goes through the partner-approval gate inside the repository. */
    fun delete(reminder: Reminder) {
        viewModelScope.launch { repository.delete(reminder.id) }
    }

    fun toggleCompleted(reminder: Reminder) {
        viewModelScope.launch {
            val completing = !reminder.completed
            repository.setCompleted(reminder.id, completing)
            if (!completing) return@launch
            val after = repository.get(reminder.id) ?: return@launch
            eventChannel.send(
                if (after.completed) {
                    RemindersEvent.Done(after.id, after.title)
                } else {
                    RemindersEvent.RolledForward(after.id, after.title, previousDue = reminder.dueAt, nextDue = after.dueAt)
                },
            )
        }
    }

    fun undo(event: RemindersEvent) {
        viewModelScope.launch {
            when (event) {
                is RemindersEvent.Done -> repository.setCompleted(event.id, false)
                is RemindersEvent.RolledForward -> repository.restoreDueDate(event.id, event.previousDue)
            }
        }
    }
}
