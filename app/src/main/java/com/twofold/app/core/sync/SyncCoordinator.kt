package com.twofold.app.core.sync

import androidx.room.withTransaction
import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts synchronisation when the user is fully paired and stops it otherwise.
 *
 * The local database is wiped **only when it stops belonging to the current user/space**: on sign-out, or when
 * a different account or couple space becomes active. A normal app restart keeps it, so the app opens with
 * its data instantly (even offline) and does not re-download everything. This also means the next person to
 * use the device never sees the previous user's cached data. Transient session states (Loading, Error) change
 * nothing, so a brief hiccup never discards data or restarts listeners.
 *
 * Every registered [SyncModule] (one per synchronised collection) is run side by side for the active space.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class SyncCoordinator @Inject constructor(
    private val session: SessionRepository,
    private val holder: ActiveSpaceHolder,
    private val store: ActiveSpaceStore,
    private val database: TwoFoldDatabase,
    private val syncModules: Set<@JvmSuppressWildcards SyncModule>,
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
                    if (store.current() != space) {
                        // The data on disk belongs to someone else (or to nobody who is signed in): remove it.
                        withContext(Dispatchers.IO) { database.withTransaction { database.clearAllTables() } }
                        store.save(space)
                    }
                    if (space != null) {
                        holder.set(space)
                        coroutineScope {
                            syncModules.forEach { module -> launch { module.run(space) } }
                        }
                    }
                }
        }
    }
}
