package com.twofold.app.domain.model

enum class SyncSummary { OFFLINE, SYNCING, SYNCED, FAILED }

/** Why synchronisation is reported as failed. Rejections are permanent; offline is never a failure. */
enum class SyncFailure {
    /** The server refused a write (security rules or validation). The local change was rolled back. */
    WriteRejected,

    /** A record was edited after the other partner deleted it. The deletion won. */
    RecordGone,

    /** The live connection to the server could not be (re)established; it keeps retrying. */
    ListenerFailed,

    /** Some records from the server could not be read (missing or malformed fields). */
    UnreadableRecords,

    Other,
}

data class SyncStatus(
    val summary: SyncSummary,
    /** Local changes not yet confirmed by the server. */
    val pendingCount: Int,
    val failure: SyncFailure?,
)

object SyncSummaries {
    /**
     * - A failure always wins so it is never hidden.
     * - Offline is shown even with pending changes (they are kept and will sync).
     * - SYNCED only when online and nothing is waiting for server confirmation.
     */
    fun of(online: Boolean, pendingCount: Int, failure: SyncFailure?): SyncSummary = when {
        failure != null -> SyncSummary.FAILED
        !online -> SyncSummary.OFFLINE
        pendingCount > 0 -> SyncSummary.SYNCING
        else -> SyncSummary.SYNCED
    }
}
