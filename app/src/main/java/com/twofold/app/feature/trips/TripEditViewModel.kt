package com.twofold.app.feature.trips

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.model.TripEdit
import com.twofold.app.domain.model.TripException
import com.twofold.app.domain.model.TripLogic
import com.twofold.app.domain.model.TripStatus
import com.twofold.app.domain.model.TripValidation
import com.twofold.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class TripFormState(
    val name: String = "",
    val destination: String = "",
    val startDate: LocalDate = LocalDate.of(1970, 1, 1),
    val endDate: LocalDate = LocalDate.of(1970, 1, 1),
    val notes: String = "",
    val status: TripStatus = TripStatus.PLANNING,
    val isNew: Boolean = true,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved/deleted (or if the trip no longer exists) so the screen can close. */
    val finished: Boolean = false,
)

@HiltViewModel
class TripEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: TripRepository,
    clock: Clock,
) : ViewModel() {

    /** Null when creating a new trip. */
    private val tripId: String? = savedStateHandle[ARG_TRIP_ID]

    private val _state = MutableStateFlow(
        LocalDate.now(clock).let { today ->
            TripFormState(startDate = today, endDate = today, isNew = tripId == null, isLoading = tripId != null)
        },
    )
    val state: StateFlow<TripFormState> = _state.asStateFlow()

    init {
        if (tripId != null) load(tripId)
    }

    private fun load(id: String) {
        viewModelScope.launch {
            val trip = repository.get(id)
            if (trip == null) {
                _state.update { it.copy(isLoading = false, finished = true) }
                return@launch
            }
            _state.update {
                it.copy(
                    name = trip.name,
                    destination = trip.destination,
                    startDate = trip.startDate,
                    endDate = trip.endDate,
                    notes = trip.notes,
                    status = trip.status,
                    isNew = false,
                    isLoading = false,
                )
            }
        }
    }

    fun onNameChange(value: String) = edit { copy(name = value) }
    fun onDestinationChange(value: String) = edit { copy(destination = value) }
    fun onNotesChange(value: String) = edit { copy(notes = value) }
    fun onStatusChange(value: TripStatus) = edit { copy(status = value) }

    /** Moving the start past the end also moves the end, so the dates can't be left in an invalid order. */
    fun onStartDateChange(value: LocalDate) =
        edit { copy(startDate = value, endDate = TripLogic.endAfterStartChange(value, endDate)) }

    fun onEndDateChange(value: LocalDate) = edit { copy(endDate = value) }

    private fun edit(change: TripFormState.() -> TripFormState) = _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val edit = TripEdit(
            name = form.name,
            destination = form.destination,
            startDate = form.startDate,
            endDate = form.endDate,
            notes = form.notes,
            status = form.status,
        )
        TripValidation.validate(edit)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = if (tripId == null) repository.create(edit).map { } else repository.update(tripId, edit)
            finish(result)
        }
    }

    fun delete() {
        val id = tripId ?: return
        if (_state.value.isSaving) return
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch { finish(repository.delete(id)) }
    }

    private fun finish(result: Result<Unit>) = _state.update {
        if (result.isSuccess) {
            it.copy(isSaving = false, finished = true)
        } else {
            it.copy(isSaving = false, errorRes = result.exceptionOrNull().errorRes())
        }
    }

    private fun Throwable?.errorRes(): Int = when (this) {
        is TripException.Invalid -> error.messageRes()
        is TripException.NotFound -> R.string.trip_err_not_found
        is TripException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
    }
}
