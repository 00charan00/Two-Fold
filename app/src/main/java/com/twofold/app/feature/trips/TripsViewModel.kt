package com.twofold.app.feature.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripLogic
import com.twofold.app.domain.model.TripStatus
import com.twofold.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Trips of one [status], already in display order. */
data class TripSection(val status: TripStatus, val trips: List<Trip>)

data class TripsUiState(
    /** Only sections that have trips, in the order ongoing, upcoming, past. */
    val sections: List<TripSection> = emptyList(),
    /** The calendar day the labels ("Day 2 of 5", "Starts in 3 days") are relative to. */
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    /** uid -> display name, for "Added by ...". */
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val isLoading: Boolean = true,
) {
    val isEmpty: Boolean get() = sections.isEmpty()
}

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val repository: TripRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    val state: StateFlow<TripsUiState> = combine(
        repository.observeAll(), directory.names, holder.space,
    ) { trips, names, space ->
        val today = LocalDate.now(clock)
        val ordered = TripLogic.ordered(trips, today)
        TripsUiState(
            sections = TripStatus.entries
                .map { status -> TripSection(status, ordered.filter { TripLogic.status(it, today) == status }) }
                .filter { it.trips.isNotEmpty() },
            today = today,
            names = names,
            myUid = space?.uid,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripsUiState())

    /** The delete icon on a card. Trips are shared, so the repository asks the partner first. */
    fun delete(trip: Trip) {
        viewModelScope.launch { repository.delete(trip.id) }
    }
}
