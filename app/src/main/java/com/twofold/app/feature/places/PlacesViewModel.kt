package com.twofold.app.feature.places

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceFilter
import com.twofold.app.domain.model.PlaceLogic
import com.twofold.app.domain.model.PlaceStats
import com.twofold.app.domain.model.PlaceStatus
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

/** Shown after "mark as visited" so it can be undone. */
data class PlaceVisitedEvent(val placeId: String, val name: String)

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
            places = PlaceLogic.apply(places, currentFilter),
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

    fun setFavouritesOnly(on: Boolean) = filter.update { it.copy(favouritesOnly = on) }

    fun setQuery(query: String) = filter.update { it.copy(query = query) }

    fun clearFilters() {
        filter.value = PlaceFilter()
    }

    fun toggleFavourite(place: Place) {
        viewModelScope.launch {
            repository.setFavourite(place.id, !place.favourite).onFailure { fail(it) }
        }
    }

    fun markVisited(place: Place) {
        viewModelScope.launch {
            repository.markVisited(place.id, LocalDate.now(clock))
                .onSuccess { eventChannel.send(PlaceVisitedEvent(place.id, place.name)) }
                .onFailure { fail(it) }
        }
    }

    fun undoVisited(event: PlaceVisitedEvent) {
        viewModelScope.launch { repository.markWanted(event.placeId).onFailure { fail(it) } }
    }

    private suspend fun fail(error: Throwable) = messageChannel.send(error.placeErrorRes())
}
