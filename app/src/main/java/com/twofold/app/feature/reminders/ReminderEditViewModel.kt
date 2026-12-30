package com.twofold.app.feature.reminders

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.model.RecurrenceUnit
import com.twofold.app.domain.model.ReminderDraft
import com.twofold.app.domain.model.ReminderEdit
import com.twofold.app.domain.model.ReminderException
import com.twofold.app.domain.model.ReminderScope
import com.twofold.app.domain.model.ReminderValidation
import com.twofold.app.domain.model.ReminderValidationError
import com.twofold.app.domain.repository.ReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class ReminderFormState(
    val title: String,
    val description: String,
    val date: LocalDate,
    val time: LocalTime,
    val scope: ReminderScope = ReminderScope.SHARED,
    val repeat: RepeatForm = RepeatForm(),
    val remindBeforeMinutes: Int = 0,
    val isNew: Boolean = true,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved/deleted (or if the reminder no longer exists) so the screen can close. */
    val finished: Boolean = false,
)

@HiltViewModel
class ReminderEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ReminderRepository,
    private val clock: Clock,
) : ViewModel() {

    /** Null when creating a new reminder. */
    private val reminderId: String? = savedStateHandle[ARG_REMINDER_ID]

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<ReminderFormState> = _state.asStateFlow()

    init {
        if (reminderId != null) load(reminderId)
    }

    private fun initialState(): ReminderFormState {
        val nextHour = clock.instant().atZone(clock.zone).plusHours(1).truncatedTo(ChronoUnit.HOURS)
        return ReminderFormState(
            title = "",
            description = "",
            date = nextHour.toLocalDate(),
            time = nextHour.toLocalTime(),
            isNew = reminderId == null,
            isLoading = reminderId != null,
        )
    }

    private fun load(id: String) {
        viewModelScope.launch {
            val reminder = repository.get(id)
            if (reminder == null) {
                _state.update { it.copy(isLoading = false, finished = true) }
                return@launch
            }
            val due = reminder.dueAt.atZone(clock.zone)
            _state.update {
                it.copy(
                    title = reminder.title,
                    description = reminder.description,
                    date = due.toLocalDate(),
                    time = due.toLocalTime(),
                    scope = reminder.scope,
                    repeat = reminder.recurrence.toRepeatForm(),
                    remindBeforeMinutes = reminder.remindBeforeMinutes,
                    isNew = false,
                    isLoading = false,
                )
            }
        }
    }

    fun onTitleChange(value: String) = edit { copy(title = value) }
    fun onDescriptionChange(value: String) = edit { copy(description = value) }
    fun onDateChange(value: LocalDate) = edit { copy(date = value) }
    fun onTimeChange(value: LocalTime) = edit { copy(time = value) }
    fun onScopeChange(value: ReminderScope) = edit { copy(scope = value) }
    fun onRemindBeforeChange(minutes: Int) = edit { copy(remindBeforeMinutes = minutes) }
    fun onRepeatChoiceChange(choice: RepeatChoice) = edit { copy(repeat = repeat.copy(choice = choice)) }
    fun onCustomIntervalChange(text: String) = edit { copy(repeat = repeat.copy(customInterval = text.filter(Char::isDigit).take(3))) }
    fun onCustomUnitChange(unit: RecurrenceUnit) = edit { copy(repeat = repeat.copy(customUnit = unit)) }

    private fun edit(change: ReminderFormState.() -> ReminderFormState) =
        _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val recurrence = form.repeat.toRecurrence()
        if (recurrence == null) {
            _state.update { it.copy(errorRes = ReminderValidationError.IntervalOutOfRange.messageRes()) }
            return
        }
        val edit = ReminderEdit(
            title = form.title,
            description = form.description,
            dueAt = form.date.atTime(form.time).atZone(clock.zone).toInstant(),
            recurrence = recurrence,
            remindBeforeMinutes = form.remindBeforeMinutes,
        )
        ReminderValidation.validate(edit)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = if (reminderId == null) {
                repository.create(ReminderDraft(form.scope, edit)).map { }
            } else {
                repository.update(reminderId, edit)
            }
            _state.update {
                if (result.isSuccess) it.copy(isSaving = false, finished = true) else it.copy(isSaving = false, errorRes = result.exceptionOrNull().errorRes())
            }
        }
    }

    /** Completes a repeating reminder for good (it stops repeating and moves to Completed). */
    fun finishSeries() {
        val id = reminderId ?: return
        if (_state.value.isSaving) return
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = repository.finishSeries(id)
            _state.update {
                if (result.isSuccess) it.copy(isSaving = false, finished = true) else it.copy(isSaving = false, errorRes = result.exceptionOrNull().errorRes())
            }
        }
    }

    fun delete() {
        val id = reminderId ?: return
        if (_state.value.isSaving) return
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = repository.delete(id)
            _state.update {
                if (result.isSuccess) it.copy(isSaving = false, finished = true) else it.copy(isSaving = false, errorRes = result.exceptionOrNull().errorRes())
            }
        }
    }

    private fun Throwable?.errorRes(): Int = when (this) {
        is ReminderException.Invalid -> error.messageRes()
        is ReminderException.NotFound -> R.string.reminder_err_not_found
        is ReminderException.NotYours -> R.string.err_not_yours
        is ReminderException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_REMINDER_ID = "reminderId"
    }
}

@StringRes
internal fun ReminderValidationError.messageRes(): Int = when (this) {
    ReminderValidationError.TitleEmpty -> R.string.reminder_err_title_empty
    ReminderValidationError.TitleTooLong -> R.string.reminder_err_title_long
    ReminderValidationError.DescriptionTooLong -> R.string.reminder_err_description_long
    ReminderValidationError.RemindBeforeOutOfRange -> R.string.reminder_err_remind_range
    ReminderValidationError.IntervalOutOfRange -> R.string.reminder_err_interval
}
