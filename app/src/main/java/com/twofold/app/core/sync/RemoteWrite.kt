package com.twofold.app.core.sync

import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

/** A write that has been handed to the Firestore SDK (and applied locally). [await] completes when the server confirms it. */
fun interface RemoteWrite {
    suspend fun await()
}

/** Live results of this query, including metadata-only changes (needed to see "server confirmed" for pending writes). */
fun Query.snapshotFlow(): Flow<QuerySnapshot> = callbackFlow {
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) close(error) else if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}

/** Re-subscribes after a listener error with exponential back-off (1 s … 60 s), reporting each failure. */
fun <T> Flow<T>.retryWithBackoff(reporter: SyncReporter): Flow<T> = retryWhen { cause, attempt ->
    reporter.reportListenerFailure(cause)
    delay(minOf(60_000L, 1_000L shl minOf(attempt, 6L).toInt()))
    true
}

/**
 * Watches writes handed to Firestore: a permanent rejection is reported, offline never fails (it just waits).
 * The SDK queues the write durably, so nothing is lost if the app is killed while waiting.
 */
class WriteTracker(private val reporter: SyncReporter, private val scope: CoroutineScope) {
    fun track(write: RemoteWrite) {
        scope.launch {
            try {
                write.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reporter.reportWriteFailure(e)
            }
        }
    }
}
