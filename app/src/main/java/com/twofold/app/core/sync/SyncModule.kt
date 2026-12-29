package com.twofold.app.core.sync

import kotlinx.coroutines.flow.Flow

/**
 * One synchronised collection (reminders, bucket items, ...). Every module registers itself with
 * `@Binds @IntoSet` in `RepositoryModule`, and [SyncCoordinator] runs all registered modules while a couple
 * space is active. Adding a module therefore cannot forget to start its sync.
 */
interface SyncModule {
    /** Runs until cancelled (the space changed or the user signed out). */
    suspend fun run(space: ActiveSpace)
}

/**
 * Reports how many local changes of one module are not yet confirmed by the server.
 * Registered with `@IntoSet` (see `AppModule`); [SyncStatusRepository] adds them up, so the sync indicator can
 * never say "Synced" while a module still has unconfirmed changes.
 */
fun interface PendingChangeSource {
    fun observePendingCount(): Flow<Int>
}
