package com.twofold.app.feature.trips

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.model.ItineraryEdit
import com.twofold.app.domain.model.ItineraryException
import com.twofold.app.domain.model.ItineraryLogic
import com.twofold.app.domain.model.ItineraryValidation
import com.twofold.app.domain.repository.ItineraryRepository
import com.twofold.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import javax.inject.Inject

data class ItineraryFormState(
    val title: String = "",
    val place: String = "",
    val notes: String = "",
    val date: LocalDate = LocalDate.of(1970, 1, 1),
    /** Null means "All day". */
    val time: LocalTime? = null,
    /** Null means no end time. Only available (and only saved) together with a start time. */
    val endTime: LocalTime? = null,
    /** The trip's first and last day: the only days that can be picked. Unknown until loaded. */
    val tripStart: LocalDate = LocalDate.of(1970, 1, 1),
    val tripEnd: LocalDate = LocalDate.of(1970, 1, 1),
    val isNew: Boolean = true,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved/deleted (or if the trip or item no longer exists) so the screen can close. */
    val finished: Boolean = false,
)

@HiltViewModel
class ItineraryEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ItineraryRepository,
    private val tripRepository: TripRepository,
    private val clock: Clock,
) : ViewModel() {

    /** The trip being planned; for an existing item it is replaced by the item's own trip once loaded. */
    private var tripId: String = checkNotNull(savedStateHandle[ARG_TRIP_ID]) { "tripId is required" }

    /** Null when creating a new item. */
    private val itemId: String? = savedStateHandle[ARG_ITEM_ID]

    /** The day the user tapped "Add to this day" on, if any (ISO text). */
    private val requestedDate: String? = savedStateHandle[ARG_DATE]

    private val _state = MutableStateFlow(ItineraryFormState(isNew = itemId == null))
    val state: StateFlow<ItineraryFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val existing = itemId?.let { repository.get(it) }
        if (itemId != null && existing == null) return closeBecauseMissing()
        if (existing != null) tripId = existing.tripId
        val trip = tripRepository.get(tripId) ?: return closeBecauseMissing()
        val picked = requestedDate?.let { parseDateOrNull(it) }
        _state.update {
            it.copy(
                title = existing?.title.orEmpty(),
                place = existing?.place.orEmpty(),
                notes = existing?.notes.orEmpty(),
                date = existing?.date
                    ?: picked?.takeIf { day -> !day.isBefore(trip.startDate) && !day.isAfter(trip.endDate) }
                    ?: ItineraryLogic.suggestedDate(trip, LocalDate.now(clock)),
                time = existing?.time,
                endTime = existing?.endTime,
                tripStart = trip.startDate,
                tripEnd = trip.endDate,
                isNew = existing == null,
                isLoading = false,
            )
        }
    }

    private fun closeBecauseMissing() = _state.update { it.copy(isLoading = false, finished = true) }

    private fun parseDateOrNull(text: String): LocalDate? = try {
        LocalDate.parse(text)
    } catch (e: DateTimeParseException) {
        null
    }

    fun onTitleChange(value: String) = edit { copy(title = value) }
    fun onPlaceChange(value: String) = edit { copy(place = value) }
    fun onNotesChange(value: String) = edit { copy(notes = value) }
    fun onDateChange(value: LocalDate) = edit { copy(date = value) }
    /** Clearing the start time clears the end time too: an end needs a start. */
    fun onTimeChange(value: LocalTime?) = edit { copy(time = value, endTime = if (value == null) null else endTime) }
    fun onEndTimeChange(value: LocalTime?) = edit { copy(endTime = value) }

    private fun edit(change: ItineraryFormState.() -> ItineraryFormState) = _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val edit = ItineraryEdit(
            date = form.date,
            time = form.time,
            title = form.title,
            place = form.place,
            notes = form.notes,
            endTime = form.endTime,
        )
        ItineraryValidation.validate(edit, form.tripStart, form.tripEnd)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = if (itemId == null) repository.create(tripId, edit).map { } else repository.update(itemId, edit)
            finish(result)
        }
    }

    fun delete() {
        val id = itemId ?: return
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
        is ItineraryException.Invalid -> error.messageRes()
        is ItineraryException.NotFound -> R.string.itinerary_err_not_found
        is ItineraryException.TripNotFound -> R.string.trip_err_not_found
        is ItineraryException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
        const val ARG_ITEM_ID = "itemId"
        const val ARG_DATE = "date"
    }
}
