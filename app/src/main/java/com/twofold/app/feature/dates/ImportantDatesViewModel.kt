package com.twofold.app.feature.dates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateEdit
import com.twofold.app.domain.model.ImportantDateException
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.ImportantDateValidationError
import com.twofold.app.domain.model.ImportantDates
import com.twofold.app.domain.model.TogetherFor
import com.twofold.app.domain.model.UpcomingDate
import com.twofold.app.domain.repository.ImportantDateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class ImportantDatesUiState(
    val today: LocalDate,
    /** The one "Together since" record, if it was set. */
    val together: ImportantDate? = null,
    val togetherFor: TogetherFor? = null,
    /** Dates that still come round, soonest first. */
    val upcoming: List<UpcomingDate> = emptyList(),
    /** One-off dates that are over. */
    val past: List<ImportantDate> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class ImportantDatesViewModel @Inject constructor(
    private val repository: ImportantDateRepository,
    clock: Clock,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<ImportantDatesUiState> = repository.observeAll()
        .map { all ->
            val together = all.firstOrNull { it.kind == ImportantDateKind.TOGETHER }
            val upcoming = ImportantDates.upcoming(all, today, withinDays = Int.MAX_VALUE)
            val upcomingIds = upcoming.mapTo(HashSet()) { it.item.id }
            ImportantDatesUiState(
                today = today,
                together = together,
                togetherFor = together?.let { ImportantDates.togetherFor(it.date, today) },
                upcoming = upcoming,
                past = all.filter { it.kind != ImportantDateKind.TOGETHER && it.id !in upcomingIds }
                    .sortedByDescending { it.date },
                isLoading = false,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ImportantDatesUiState(today = today))

    /** [onSaved] runs only when the date was accepted, so the dialog stays open on a validation error. */
    fun save(existingId: String?, edit: ImportantDateEdit, onSaved: () -> Unit) {
        viewModelScope.launch {
            val result = when {
                edit.kind == ImportantDateKind.TOGETHER -> repository.setTogetherSince(edit.date)
                existingId == null -> repository.create(edit).map { }
                else -> repository.update(existingId, edit)
            }
            result.onSuccess { onSaved() }.onFailure { messageChannel.send(it.messageRes()) }
        }
    }

    fun delete(id: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.delete(id).onSuccess { onDone() }.onFailure { messageChannel.send(it.messageRes()) }
        }
    }

    private fun Throwable.messageRes(): Int = when (this) {
        is ImportantDateException.Invalid -> when (error) {
            ImportantDateValidationError.TitleEmpty -> R.string.dates_err_title_empty
            ImportantDateValidationError.TitleTooLong -> R.string.dates_err_title_long
            ImportantDateValidationError.TogetherInFuture -> R.string.dates_err_together_future
        }
        is ImportantDateException.NotFound -> R.string.dates_err_gone
        else -> R.string.dates_err_generic
    }
}
