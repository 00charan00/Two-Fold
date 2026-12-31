package com.twofold.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.SyncStatusRepository
import com.twofold.app.data.approvals.DeleteNotice
import com.twofold.app.data.approvals.DeleteNotices
import kotlinx.coroutines.flow.Flow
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
    deleteNotices: DeleteNotices,
) : ViewModel() {

    /** "Asked your partner to approve deleting ...", said once after someone taps delete on a shared item. */
    val deleteNotices: Flow<DeleteNotice> = deleteNotices.notices

    /** Starts as SYNCING (not SYNCED) so the bar never claims "synced" before it actually knows. */
    val status: StateFlow<SyncStatus> = syncStatus.status.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SyncStatus(SyncSummary.SYNCING, pendingCount = 0, failure = null),
    )

    fun dismissSyncFailure() = syncStatus.dismissFailure()
}
