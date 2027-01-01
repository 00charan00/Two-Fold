package com.twofold.app.feature.places

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceDraft
import com.twofold.app.domain.model.PlaceEdit
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.PlaceValidation
import com.twofold.app.domain.repository.PlaceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class PlaceFormState(
    /** Chosen when the place is added; fixed afterwards. */
    val scope: ItemScope = ItemScope.SHARED,
    val name: String = "",
    /** Only meaningful (and only saved) while [status] is WANT. */
    val plannedOn: LocalDate? = null,
    val category: PlaceCategory = PlaceCategory.RESTAURANT,
    /** Null while a listed category is chosen; the typed text (maybe empty) while "Custom" is chosen. */
    val customCategory: String? = null,
    val area: String = "",
    val address: String = "",
    /** What the user pasted; the link is picked out of it when saving. */
    val mapLink: String = "",
    val notes: String = "",
    val status: PlaceStatus = PlaceStatus.WANT,
    /** Only meaningful (and only saved) while [status] is VISITED. */
    val visitedOn: LocalDate? = null,
    val rating: Int = 0,
    val favourite: Boolean = false,
    val isNew: Boolean = true,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved/deleted (or if the place no longer exists) so the screen can close. */
    val finished: Boolean = false,
)

@HiltViewModel
class PlaceEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PlaceRepository,
    private val clock: Clock,
) : ViewModel() {

    /** Null when creating a new place. */
    private val placeId: String? = savedStateHandle[ARG_PLACE_ID]

    private val _state = MutableStateFlow(PlaceFormState(isNew = placeId == null, isLoading = placeId != null))
    val state: StateFlow<PlaceFormState> = _state.asStateFlow()

    init {
        if (placeId != null) load(placeId)
    }

    private fun load(id: String) {
        viewModelScope.launch {
            val place = repository.get(id)
            if (place == null) {
                _state.update { it.copy(isLoading = false, finished = true) }
                return@launch
            }
            _state.update {
                it.copy(
                    scope = place.scope,
                    plannedOn = place.plannedOn,
                    name = place.name,
                    category = place.category,
                    customCategory = place.customCategory,
                    area = place.area,
                    address = place.address,
                    mapLink = place.mapLink,
                    notes = place.notes,
                    status = place.status,
                    visitedOn = place.visitedOn,
                    rating = place.rating,
                    favourite = place.favourite,
                    isNew = false,
                    isLoading = false,
                )
            }
        }
    }

    fun onNameChange(value: String) = edit { copy(name = value) }
    fun onCategoryChange(value: PlaceCategory, custom: String?) = edit { copy(category = value, customCategory = custom) }
    fun onAreaChange(value: String) = edit { copy(area = value) }
    fun onAddressChange(value: String) = edit { copy(address = value) }
    fun onMapLinkChange(value: String) = edit { copy(mapLink = value) }
    fun onNotesChange(value: String) = edit { copy(notes = value) }
    fun onFavouriteChange(value: Boolean) = edit { copy(favourite = value) }
    fun onScopeChange(value: ItemScope) = edit { copy(scope = value) }
    fun onPlannedOnChange(value: LocalDate?) = edit { copy(plannedOn = value) }

    /** Switching to "been there" starts the visit date at today, so the form is never left half-filled. */
    fun onStatusChange(value: PlaceStatus) = edit {
        copy(status = value, visitedOn = if (value == PlaceStatus.VISITED) visitedOn ?: LocalDate.now(clock) else visitedOn)
    }

    fun onVisitedOnChange(value: LocalDate) = edit { copy(visitedOn = value) }

    /** Tapping the star that is already the rating clears it. */
    fun onRatingTap(stars: Int) = edit { copy(rating = if (rating == stars) 0 else stars) }

    private fun edit(change: PlaceFormState.() -> PlaceFormState) = _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val edit = PlaceEdit(
            name = form.name,
            category = form.category,
            customCategory = form.customCategory,
            area = form.area,
            address = form.address,
            mapLink = form.mapLink,
            notes = form.notes,
            status = form.status,
            plannedOn = form.plannedOn,
            visitedOn = form.visitedOn,
            rating = form.rating,
            favourite = form.favourite,
        )
        PlaceValidation.validate(edit)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = if (placeId == null) repository.create(PlaceDraft(form.scope, edit)).map { } else repository.update(placeId, edit)
            finish(result)
        }
    }

    fun delete() {
        val id = placeId ?: return
        if (_state.value.isSaving) return
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch { finish(repository.delete(id)) }
    }

    private fun finish(result: Result<Unit>) = _state.update {
        if (result.isSuccess) {
            it.copy(isSaving = false, finished = true)
        } else {
            it.copy(isSaving = false, errorRes = result.exceptionOrNull().placeErrorRes())
        }
    }

    companion object {
        const val ARG_PLACE_ID = "placeId"
    }
}
