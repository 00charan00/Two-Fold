package com.twofold.app.feature.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.PickerCriteria
import com.twofold.app.domain.model.ScopeFilter
import com.twofold.app.domain.model.WatchAddedBy
import com.twofold.app.domain.model.WatchFilter
import com.twofold.app.domain.model.WatchItem
import com.twofold.app.domain.model.WatchLogic
import com.twofold.app.domain.model.WatchSort
import com.twofold.app.domain.model.WatchStats
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.model.WatchType
import com.twofold.app.domain.repository.WatchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.random.Random

/** The random picker: what it may choose from, and what it chose. Open while [open]. */
data class PickerState(
    val open: Boolean = false,
    val criteria: PickerCriteria = PickerCriteria(),
    /** How many titles match [criteria] right now. */
    val candidateCount: Int = 0,
    /** The chosen title; null until "Pick for us" is tapped, or when nothing matches. */
    val result: WatchItem? = null,
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
)

data class WatchlistUiState(
    /** Entries that match [filter], in display order. */
    val items: List<WatchItem> = emptyList(),
    /** Counts over ALL entries, not just the filtered ones. */
    val stats: WatchStats = WatchStats(0, 0, 0, 0),
    val filter: WatchFilter = WatchFilter(),
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val platforms: List<String> = emptyList(),
    /** uid -> display name, for "Added by ...". */
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val picker: PickerState = PickerState(),
    val isLoading: Boolean = true,
)

/** Shown after a status change so it can be undone. */
data class WatchStatusEvent(
    val itemId: String,
    val title: String,
    val newStatus: WatchStatus,
    val oldStatus: WatchStatus,
    val oldWatchedOn: LocalDate?,
    val oldRating: Int,
)

private data class PickerInput(val open: Boolean, val criteria: PickerCriteria, val result: WatchItem?)

@HiltViewModel
class WatchlistViewModel @Inject constructor(
    private val repository: WatchRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    private val filter = MutableStateFlow(WatchFilter())
    private val picker = MutableStateFlow(PickerInput(open = false, criteria = PickerCriteria(), result = null))
    private val random = Random.Default
    private val eventChannel = Channel<WatchStatusEvent>(Channel.BUFFERED)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    val events: Flow<WatchStatusEvent> = eventChannel.receiveAsFlow()

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    private val namesAndUid = combine(directory.names, holder.space) { names, space -> names to space?.uid }

    val state: StateFlow<WatchlistUiState> = combine(
        repository.observeAll(), filter, namesAndUid, picker,
    ) { all, currentFilter, (names, myUid), pickerInput ->
        val candidates = WatchLogic.pickerCandidates(all, pickerInput.criteria)
        val wanted = all.filter { it.status == WatchStatus.WANT }
        WatchlistUiState(
            items = WatchLogic.apply(all, currentFilter, myUid),
            stats = WatchLogic.stats(all),
            filter = currentFilter,
            genres = WatchLogic.genresInUse(all),
            languages = WatchLogic.languagesInUse(all),
            platforms = WatchLogic.platformsInUse(all),
            names = names,
            myUid = myUid,
            picker = PickerState(
                open = pickerInput.open,
                criteria = pickerInput.criteria,
                candidateCount = candidates.size,
                result = pickerInput.result,
                genres = WatchLogic.genresInUse(wanted),
                languages = WatchLogic.languagesInUse(wanted),
            ),
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WatchlistUiState())

    fun setStatus(status: WatchStatus?) = filter.update { it.copy(status = status) }
    fun setType(type: WatchType?) = filter.update { it.copy(type = type) }
    fun setGenre(genre: String?) = filter.update { it.copy(genre = genre) }
    fun setLanguage(language: String?) = filter.update { it.copy(language = language) }
    fun setPlatform(platform: String?) = filter.update { it.copy(platform = platform) }
    fun setScope(scope: ScopeFilter) = filter.update { it.copy(scope = scope) }
    fun setAddedBy(addedBy: WatchAddedBy) = filter.update { it.copy(addedBy = addedBy) }
    fun setSort(sort: WatchSort) = filter.update { it.copy(sort = sort) }
    fun setQuery(query: String) = filter.update { it.copy(query = query) }

    /** Clears the search and every filter; the chosen order is kept. */
    fun clearFilters() = filter.update { WatchFilter(sort = it.sort) }

    /** The delete icon on a card. A shared title goes through the partner-approval gate inside the repository. */
    fun delete(item: WatchItem) {
        viewModelScope.launch { repository.delete(item.id) }
    }

    /** Moves [item] to [status]; a title put to "watched" gets today as its watched date. Offers Undo afterwards. */
    fun changeStatus(item: WatchItem, status: WatchStatus) {
        if (item.status == status) return
        viewModelScope.launch {
            val watchedOn = if (status == WatchStatus.WATCHED) LocalDate.now(clock) else null
            repository.changeStatus(item.id, status, watchedOn, item.rating)
                .onSuccess { eventChannel.send(WatchStatusEvent(item.id, item.title, status, item.status, item.watchedOn, item.rating)) }
                .onFailure { fail(it) }
        }
    }

    fun undo(event: WatchStatusEvent) {
        viewModelScope.launch {
            repository.changeStatus(event.itemId, event.oldStatus, event.oldWatchedOn, event.oldRating).onFailure { fail(it) }
        }
    }

    // ---- random picker

    fun openPicker() = picker.update { PickerInput(open = true, criteria = PickerCriteria(), result = null) }

    fun closePicker() = picker.update { it.copy(open = false) }

    fun setPickerType(type: WatchType?) = picker.update { it.copy(criteria = it.criteria.copy(type = type), result = null) }

    fun setPickerGenre(genre: String?) = picker.update { it.copy(criteria = it.criteria.copy(genre = genre), result = null) }

    fun setPickerLanguage(language: String?) =
        picker.update { it.copy(criteria = it.criteria.copy(language = language), result = null) }

    fun pick() {
        viewModelScope.launch {
            val candidates = WatchLogic.pickerCandidates(repository.observeAll().first(), picker.value.criteria)
            val chosen = WatchLogic.pick(candidates, random, avoid = picker.value.result?.id)
            picker.update { it.copy(result = chosen) }
        }
    }

    /** Starts watching the picked title and closes the picker. */
    fun startWatchingPicked() {
        val chosen = picker.value.result ?: return
        picker.update { it.copy(open = false) }
        changeStatus(chosen, WatchStatus.WATCHING)
    }

    private suspend fun fail(error: Throwable) = messageChannel.send(error.watchErrorRes())
}
