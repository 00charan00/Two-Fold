package com.twofold.app.feature.trips

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.ItineraryLogic
import com.twofold.app.domain.model.PackingLogic
import com.twofold.app.domain.model.PackingProgress
import com.twofold.app.domain.model.Schedule
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.repository.ItineraryRepository
import com.twofold.app.domain.repository.PackingRepository
import com.twofold.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class TripDetailUiState(
    val trip: Trip? = null,
    /** The itinerary laid out day by day; null until the trip is known. */
    val schedule: Schedule? = null,
    /** How much of the packing list is packed, shown on the "Packing list" card. */
    val packing: PackingProgress = PackingProgress(packed = 0, total = 0),
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val isLoading: Boolean = true,
    /** True once we know the trip does not exist (e.g. your partner deleted it), so the screen should close. */
    val missing: Boolean = false,
)

@HiltViewModel
class TripDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    tripRepository: TripRepository,
    itineraryRepository: ItineraryRepository,
    packingRepository: PackingRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    private val tripId: String = checkNotNull(savedStateHandle[ARG_TRIP_ID]) { "tripId is required" }

    val state: StateFlow<TripDetailUiState> = combine(
        tripRepository.observe(tripId),
        itineraryRepository.observeForTrip(tripId),
        packingRepository.observeForTrip(tripId),
        directory.names,
        holder.space,
    ) { trip, items, packingItems, names, space ->
        if (trip == null) {
            TripDetailUiState(isLoading = false, missing = true)
        } else {
            TripDetailUiState(
                trip = trip,
                schedule = ItineraryLogic.schedule(trip, items),
                packing = PackingLogic.progress(packingItems),
                today = LocalDate.now(clock),
                names = names,
                myUid = space?.uid,
                isLoading = false,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripDetailUiState())

    companion object {
        const val ARG_TRIP_ID = "tripId"
    }
}
