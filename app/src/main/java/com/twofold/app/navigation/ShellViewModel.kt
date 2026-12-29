package com.twofold.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.SyncStatusRepository
import com.twofold.app.domain.model.SyncStatus
import com.twofold.app.domain.model.SyncSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ShellViewModel @Inject constructor(
    private val syncStatus: SyncStatusRepository,
) : ViewModel() {

    /** Starts as SYNCING (not SYNCED) so the bar never claims "synced" before it actually knows. */
    val status: StateFlow<SyncStatus> = syncStatus.status.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SyncStatus(SyncSummary.SYNCING, pendingCount = 0, failure = null),
    )

    fun dismissSyncFailure() = syncStatus.dismissFailure()
}
