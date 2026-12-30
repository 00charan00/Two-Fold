package com.twofold.app.feature.watch

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.WatchDraft
import com.twofold.app.domain.model.WatchEdit
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.model.WatchType
import com.twofold.app.domain.model.WatchValidation
import com.twofold.app.domain.repository.WatchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class WatchFormState(
    /** Chosen when the title is added; fixed afterwards. */
    val scope: ItemScope = ItemScope.SHARED,
    val title: String = "",
    val type: WatchType = WatchType.MOVIE,
    val genre: String = "",
    val language: String = "",
    val platform: String = "",
    /** Digits only (at most four); turned into a number when saving. */
    val year: String = "",
    val description: String = "",
    val notes: String = "",
    val status: WatchStatus = WatchStatus.WANT,
    /** Only meaningful (and only saved) while [status] is WATCHED. */
    val watchedOn: LocalDate? = null,
    /** Not saved while [status] is WANT. */
    val rating: Int = 0,
    val isNew: Boolean = true,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved/deleted (or if the entry no longer exists) so the screen can close. */
    val finished: Boolean = false,
)

@HiltViewModel
class WatchEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: WatchRepository,
    private val clock: Clock,
) : ViewModel() {

    /** Null when creating a new entry. */
    private val itemId: String? = savedStateHandle[ARG_ITEM_ID]

    private val _state = MutableStateFlow(WatchFormState(isNew = itemId == null, isLoading = itemId != null))
    val state: StateFlow<WatchFormState> = _state.asStateFlow()

    init {
        if (itemId != null) load(itemId)
    }

    private fun load(id: String) {
        viewModelScope.launch {
            val item = repository.get(id)
            if (item == null) {
                _state.update { it.copy(isLoading = false, finished = true) }
                return@launch
            }
            _state.update {
                it.copy(
                    scope = item.scope,
                    title = item.title,
                    type = item.type,
                    genre = item.genre,
                    language = item.language,
                    platform = item.platform,
                    year = item.releaseYear?.toString().orEmpty(),
                    description = item.description,
                    notes = item.notes,
                    status = item.status,
                    watchedOn = item.watchedOn,
                    rating = item.rating,
                    isNew = false,
                    isLoading = false,
                )
            }
        }
    }

    fun onTitleChange(value: String) = edit { copy(title = value) }
    fun onTypeChange(value: WatchType) = edit { copy(type = value) }
    fun onGenreChange(value: String) = edit { copy(genre = value) }
    fun onLanguageChange(value: String) = edit { copy(language = value) }
    fun onPlatformChange(value: String) = edit { copy(platform = value) }
    fun onYearChange(value: String) = edit { copy(year = value.filter { it.isDigit() }.take(4)) }
    fun onDescriptionChange(value: String) = edit { copy(description = value) }
    fun onNotesChange(value: String) = edit { copy(notes = value) }
    fun onScopeChange(value: ItemScope) = edit { copy(scope = value) }
    fun onWatchedOnChange(value: LocalDate) = edit { copy(watchedOn = value) }

    /** Switching to "watched" starts the date at today, so the form is never left half-filled. */
    fun onStatusChange(value: WatchStatus) = edit {
        copy(status = value, watchedOn = if (value == WatchStatus.WATCHED) watchedOn ?: LocalDate.now(clock) else watchedOn)
    }

    /** Tapping the star that is already the rating clears it. */
    fun onRatingTap(stars: Int) = edit { copy(rating = if (rating == stars) 0 else stars) }

    private fun edit(change: WatchFormState.() -> WatchFormState) = _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val year = if (form.year.isBlank()) null else form.year.toIntOrNull()
        if (form.year.isNotBlank() && (year == null || year !in WatchValidation.MIN_YEAR..WatchValidation.MAX_YEAR)) {
            _state.update { it.copy(errorRes = R.string.watch_err_year) }
            return
        }
        val edit = WatchEdit(
            title = form.title,
            type = form.type,
            genre = form.genre,
            language = form.language,
            platform = form.platform,
            releaseYear = year,
            description = form.description,
            notes = form.notes,
            status = form.status,
            rating = form.rating,
            watchedOn = form.watchedOn,
        )
        WatchValidation.validate(edit)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = if (itemId == null) repository.create(WatchDraft(form.scope, edit)).map { } else repository.update(itemId, edit)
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
            it.copy(isSaving = false, errorRes = result.exceptionOrNull().watchErrorRes())
        }
    }

    companion object {
        const val ARG_ITEM_ID = "watchItemId"
    }
}
