package com.twofold.app.feature.places

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.AddedByFilter
import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceFilter
import com.twofold.app.domain.model.PlaceLogic
import com.twofold.app.domain.model.PlaceSort
import com.twofold.app.domain.model.PlaceStats
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.ScopeFilter
import com.twofold.app.domain.repository.PlaceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class PlacesUiState(
    /** Places that match [filter], in display order. */
    val places: List<Place> = emptyList(),
    /** Counts over ALL places, not just the filtered ones. */
    val stats: PlaceStats = PlaceStats(0, 0, 0, 0),
    val filter: PlaceFilter = PlaceFilter(),
    /** Categories that are in use, for the category filter. */
    val categories: List<PlaceCategory> = emptyList(),
    /** uid -> display name, for "Added by ...". */
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val isLoading: Boolean = true,
)

/** Shown after "mark as visited" so it can be undone (restoring the planned date it had). */
data class PlaceVisitedEvent(val placeId: String, val name: String, val plannedOn: LocalDate?)

@HiltViewModel
class PlacesViewModel @Inject constructor(
    private val repository: PlaceRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    private val filter = MutableStateFlow(PlaceFilter())
    private val eventChannel = Channel<PlaceVisitedEvent>(Channel.BUFFERED)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    val events: Flow<PlaceVisitedEvent> = eventChannel.receiveAsFlow()

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<PlacesUiState> = combine(
        repository.observeAll(), filter, directory.names, holder.space,
    ) { places, currentFilter, names, space ->
        PlacesUiState(
            places = PlaceLogic.apply(places, currentFilter, space?.uid),
            stats = PlaceLogic.stats(places),
            filter = currentFilter,
            categories = PlaceLogic.categoriesInUse(places),
            names = names,
            myUid = space?.uid,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlacesUiState())

    fun setStatus(status: PlaceStatus?) = filter.update { it.copy(status = status) }

    fun setCategory(category: PlaceCategory?) = filter.update { it.copy(category = category) }

    fun setScope(scope: ScopeFilter) = filter.update { it.copy(scope = scope) }

    fun setAddedBy(addedBy: AddedByFilter) = filter.update { it.copy(addedBy = addedBy) }

    fun setFavouritesOnly(on: Boolean) = filter.update { it.copy(favouritesOnly = on) }

    fun setPlannedOnly(on: Boolean) = filter.update { it.copy(plannedOnly = on) }

    fun setSort(sort: PlaceSort) = filter.update { it.copy(sort = sort) }

    fun setQuery(query: String) = filter.update { it.copy(query = query) }

    /** Clears the search and every filter; the chosen order is kept. */
    fun clearFilters() = filter.update { PlaceFilter(sort = it.sort) }

    fun toggleFavourite(place: Place) {
        viewModelScope.launch {
            repository.setFavourite(place.id, !place.favourite).onFailure { fail(it) }
        }
    }

    /** The delete icon on a card. A shared place goes through the partner-approval gate inside the repository. */
    fun delete(place: Place) {
        viewModelScope.launch { repository.delete(place.id).onFailure { fail(it) } }
    }

    fun markVisited(place: Place) {
        viewModelScope.launch {
            repository.markVisited(place.id, LocalDate.now(clock))
                .onSuccess { eventChannel.send(PlaceVisitedEvent(place.id, place.name, place.plannedOn)) }
                .onFailure { fail(it) }
        }
    }

    fun undoVisited(event: PlaceVisitedEvent) {
        viewModelScope.launch { repository.markWanted(event.placeId, event.plannedOn).onFailure { fail(it) } }
    }

    private suspend fun fail(error: Throwable) = messageChannel.send(error.placeErrorRes())
}
