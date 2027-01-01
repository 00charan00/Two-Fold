package com.twofold.app.core.sync

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** How a "Sync now" ended. */
enum class SyncNowResult {
    /** Every waiting change reached the server. */
    DONE,

    /** The phone has no connection, so nothing could be sent. The changes stay saved on the phone. */
    OFFLINE,

    /** The connection was restarted but the server did not confirm in time; the changes are still saved and keep retrying. */
    TIMED_OUT,

    /** Something went wrong while asking the server. */
    FAILED,
}

/**
 * The "Sync now" button in the More tab. It really does something: it clears an old failure message, restarts the
 * connection to the server (which makes it send everything that is waiting again) and then waits until the server has
 * confirmed all waiting changes. It never claims success unless the server confirmed.
 */
@Singleton
class SyncNow @Inject constructor(
    private val db: FirebaseFirestore,
    private val connectivity: ConnectivityMonitor,
    private val status: SyncStatusRepository,
) {
    suspend fun run(): SyncNowResult {
        if (!connectivity.isOnline.first()) return SyncNowResult.OFFLINE
        return try {
            status.dismissFailure()
            db.disableNetwork().await()
            db.enableNetwork().await()
            // `await()` of a Task<Void> returns null, so the block ends with `true` to tell "confirmed" from "timed out".
            val confirmed = withTimeoutOrNull(CONFIRM_TIMEOUT_MS) {
                db.waitForPendingWrites().await()
                true
            }
            if (confirmed == true) SyncNowResult.DONE else SyncNowResult.TIMED_OUT
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            SyncNowResult.FAILED
        }
    }

    private companion object {
        const val CONFIRM_TIMEOUT_MS = 20_000L
    }
}
