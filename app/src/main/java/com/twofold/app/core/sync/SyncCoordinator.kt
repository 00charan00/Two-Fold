package com.twofold.app.core.sync

import androidx.room.withTransaction
import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.data.reminders.FirestoreReminderSync
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts synchronisation when the user is fully paired and stops it (and wipes the local copy) otherwise.
 *
 * Wiping on sign-out or when the space changes means the next person to use the device never sees the
 * previous user's cached data. Transient session states (Loading, Error) change nothing, so a brief hiccup
 * never throws away the local database or restarts the listeners.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class SyncCoordinator @Inject constructor(
    private val session: SessionRepository,
    private val holder: ActiveSpaceHolder,
    private val database: TwoFoldDatabase,
    private val reminderSync: FirestoreReminderSync,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            session.session
                .transform { state ->
                    when (state) {
                        is SessionState.Paired -> emit(ActiveSpace(state.couple.id, state.me.uid))
                        SessionState.SignedOut,
                        is SessionState.NeedsProfile,
                        is SessionState.NeedsCouple,
                        is SessionState.AwaitingPartner,
                        -> emit(null)
                        SessionState.Loading, is SessionState.Error -> Unit
                    }
                }
                .distinctUntilChanged()
                .collectLatest { space ->
                    holder.set(null)
                    withContext(Dispatchers.IO) { database.withTransaction { database.clearAllTables() } }
                    if (space != null) {
                        holder.set(space)
                        reminderSync.run(space)
                    }
                }
        }
    }
}
