package com.twofold.app.feature.trips

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.model.BudgetStatus
import com.twofold.app.domain.model.ExpenseLogic
import com.twofold.app.domain.model.ItineraryItem
import com.twofold.app.domain.model.ItineraryLogic
import com.twofold.app.domain.model.Money
import com.twofold.app.domain.model.PackingLogic
import com.twofold.app.domain.model.PackingProgress
import com.twofold.app.domain.model.Schedule
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.repository.BudgetRepository
import com.twofold.app.domain.repository.ExpenseRepository
import com.twofold.app.domain.repository.ItineraryRepository
import com.twofold.app.domain.repository.PackingRepository
import com.twofold.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/** What the "Budget & expenses" card on the trip page shows. */
data class MoneySummary(val currency: String, val status: BudgetStatus, val expenseCount: Int)

data class TripDetailUiState(
    val trip: Trip? = null,
    /** The itinerary laid out day by day; null until the trip is known. */
    val schedule: Schedule? = null,
    /** How much of the packing list is packed, shown on the "Packing list" card. */
    val packing: PackingProgress = PackingProgress(packed = 0, total = 0),
    val money: MoneySummary = MoneySummary("USD", BudgetStatus(spentMinor = 0, budgetMinor = null), expenseCount = 0),
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val isLoading: Boolean = true,
    /** True once we know the trip does not exist (e.g. your partner deleted it), so the screen should close. */
    val missing: Boolean = false,
)

@HiltViewModel
class TripDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    tripRepository: TripRepository,
    private val itineraryRepository: ItineraryRepository,
    packingRepository: PackingRepository,
    expenseRepository: ExpenseRepository,
    budgetRepository: BudgetRepository,
    private val clock: Clock,
) : ViewModel() {

    private val tripId: String = checkNotNull(savedStateHandle[ARG_TRIP_ID]) { "tripId is required" }

    val state: StateFlow<TripDetailUiState> = combine(
        tripRepository.observe(tripId),
        itineraryRepository.observeForTrip(tripId),
        packingRepository.observeForTrip(tripId),
        expenseRepository.observeForTrip(tripId),
        budgetRepository.observe(tripId),
    ) { trip, items, packingItems, expenses, budget ->
        if (trip == null) {
            TripDetailUiState(isLoading = false, missing = true)
        } else {
            TripDetailUiState(
                trip = trip,
                schedule = ItineraryLogic.schedule(trip, items),
                packing = PackingLogic.progress(packingItems),
                money = MoneySummary(
                    currency = budget?.currency ?: Money.suggestedCurrency(Locale.getDefault()),
                    status = ExpenseLogic.status(expenses, budget?.budgetMinor),
                    expenseCount = expenses.size,
                ),
                today = LocalDate.now(clock),
                isLoading = false,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripDetailUiState())

    /** Moves an item one place up or down among the items of its day that share its time. */
    /** The delete icon on an itinerary item. It is shared, so the repository asks the partner first. */
    fun deleteItem(item: ItineraryItem) {
        viewModelScope.launch { itineraryRepository.delete(item.id) }
    }

    fun move(item: ItineraryItem, up: Boolean) {
        viewModelScope.launch { itineraryRepository.move(item.id, up) }
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
    }
}
