package com.twofold.app.data.office

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.domain.repository.OfficeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Removes this person's old office records (see `OfficeRetention`) so months and quarters that are over are not stored in
 * Firestore for ever. It waits a little after the space opens, so the first sync has filled the local copy, then looks again
 * every few hours for as long as the space stays open (a phone left running over a quarter end still tidies up).
 */
@Singleton
class OfficeRetentionCleanup @Inject constructor(
    private val repository: OfficeRepository,
    private val clock: Clock,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) {
        delay(FIRST_SYNC_GRACE_MS)
        while (true) {
            try {
                repository.purgeExpired(LocalDate.now(clock))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Best effort: it is tried again at the next round.
            }
            delay(ROUND_MS)
        }
    }

    private companion object {
        const val FIRST_SYNC_GRACE_MS = 30_000L
        const val ROUND_MS = 6 * 60 * 60 * 1000L
    }
}
