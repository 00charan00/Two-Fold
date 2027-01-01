package com.twofold.app.feature.bucket

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.BucketFilter
import com.twofold.app.domain.BucketQueries
import com.twofold.app.domain.BucketStats
import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketItem
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.ScopeFilter
import com.twofold.app.domain.repository.BucketRepository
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
import javax.inject.Inject

data class BucketUiState(
    val filter: BucketFilter = BucketFilter(),
    val showCompleted: Boolean = false,
    val pending: List<BucketItem> = emptyList(),
    val completed: List<BucketItem> = emptyList(),
    val stats: BucketStats = BucketStats(total = 0, completed = 0),
    /** Built-in categories plus every custom one in use, for the category filter. */
    val categories: List<BucketCategory> = emptyList(),
    /** uid -> display name, for "Added by ...". */
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val isLoading: Boolean = true,
)

/** One-off message after ticking an item, with Undo. */
data class BucketCompletedEvent(val id: String, val title: String)

@HiltViewModel
class BucketViewModel @Inject constructor(
    private val repository: BucketRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
) : ViewModel() {

    private val filter = MutableStateFlow(BucketFilter())
    private val showCompleted = MutableStateFlow(false)
    private val eventChannel = Channel<BucketCompletedEvent>(Channel.BUFFERED)
    val events: Flow<BucketCompletedEvent> = eventChannel.receiveAsFlow()

    val state: StateFlow<BucketUiState> = combine(
        repository.observeAll(), filter, showCompleted, directory.names, holder.space,
    ) { items, filter, completed, names, space ->
        BucketUiState(
            filter = filter,
            showCompleted = completed,
            pending = BucketQueries.pending(items, filter),
            completed = BucketQueries.completed(items, filter),
            stats = BucketQueries.stats(items, filter),
            categories = BucketQueries.categories(items),
            names = names,
            myUid = space?.uid,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BucketUiState())

    fun setKind(kind: BucketKind?) = filter.update { it.copy(kind = kind) }
    fun setScope(scope: ScopeFilter) = filter.update { it.copy(scope = scope) }
    fun setCategory(category: BucketCategory?) = filter.update { it.copy(category = category) }
    fun setPriority(priority: BucketPriority?) = filter.update { it.copy(priority = priority) }
    fun setShowCompleted(show: Boolean) = showCompleted.update { show }

    /** The delete icon on a row. A shared item goes through the partner-approval gate inside the repository. */
    fun delete(item: BucketItem) {
        viewModelScope.launch { repository.delete(item.id) }
    }

    fun toggleCompleted(item: BucketItem) {
        viewModelScope.launch {
            val completing = !item.completed
            repository.setCompleted(item.id, completing)
            if (completing) eventChannel.send(BucketCompletedEvent(item.id, item.title))
        }
    }

    fun undoCompleted(event: BucketCompletedEvent) {
        viewModelScope.launch { repository.setCompleted(event.id, false) }
    }
}
