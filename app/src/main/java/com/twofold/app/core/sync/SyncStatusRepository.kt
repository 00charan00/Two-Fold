package com.twofold.app.core.sync

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.twofold.app.domain.model.SyncFailure
import com.twofold.app.domain.model.SyncStatus
import com.twofold.app.domain.model.SyncSummaries
import com.twofold.app.domain.model.SyncSummary
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** What the data layer reports about synchronisation problems (an interface so it can be faked in tests). */
interface SyncReporter {
    /** A write the server refused, or an edit to a record the other partner already deleted. */
    fun reportWriteFailure(error: Throwable)

    fun reportListenerFailure(error: Throwable)

    fun reportUnreadable(count: Int)

    /** The live connection is working again. Only clears the failure it caused. */
    fun listenerRecovered()
}

/**
 * The single source for the sync indicator: connectivity + number of unconfirmed local changes + the most
 * recent failure. "Synced" is only reported when online and nothing awaits server confirmation.
 */
@Singleton
class SyncStatusRepository @Inject constructor(
    connectivity: ConnectivityMonitor,
    pendingSources: Set<@JvmSuppressWildcards PendingChangeSource>,
) : SyncReporter {
    private val failure = MutableStateFlow<SyncFailure?>(null)

    private val pendingTotal: Flow<Int> =
        if (pendingSources.isEmpty()) {
            flowOf(0)
        } else {
            combine(pendingSources.map { it.observePendingCount() }) { counts -> counts.sum() }
        }

    private val lastSynced = MutableStateFlow<Long?>(null)

    /** When this phone last saw "everything synced" since the app started; null until then. Shown by "Sync now". */
    val lastSyncedAtMs: Flow<Long?> = lastSynced

    val status: Flow<SyncStatus> = combine(
        connectivity.isOnline,
        pendingTotal,
        failure,
    ) { online, pending, failure ->
        SyncStatus(SyncSummaries.of(online, pending, failure), pending, failure)
    }.onEach { if (it.summary == SyncSummary.SYNCED) lastSynced.value = System.currentTimeMillis() }

    override fun reportWriteFailure(error: Throwable) {
        Log.w(TAG, "Write failed", error)
        failure.value = when ((error as? FirebaseFirestoreException)?.code) {
            Code.NOT_FOUND -> SyncFailure.RecordGone
            Code.PERMISSION_DENIED, Code.INVALID_ARGUMENT, Code.FAILED_PRECONDITION -> SyncFailure.WriteRejected
            else -> SyncFailure.Other
        }
    }

    override fun reportListenerFailure(error: Throwable) {
        Log.w(TAG, "Listener failed; will retry", error)
        failure.value = SyncFailure.ListenerFailed
    }

    override fun reportUnreadable(count: Int) {
        Log.w(TAG, "$count record(s) could not be read")
        failure.value = SyncFailure.UnreadableRecords
    }

    override fun listenerRecovered() = failure.update { if (it == SyncFailure.ListenerFailed) null else it }

    fun dismissFailure() {
        failure.value = null
    }

    private companion object {
        const val TAG = "SyncStatus"
    }
}
