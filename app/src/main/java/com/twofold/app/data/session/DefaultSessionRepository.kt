package com.twofold.app.data.session

import com.twofold.app.domain.model.AuthUser
import com.twofold.app.domain.model.CoupleSnapshot
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.domain.repository.AuthRepository
import com.twofold.app.domain.repository.CoupleRepository
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Combines authentication, the user profile and the couple space into one [SessionState].
 *
 * Listener use is deliberately small: one profile document, one couple document and the
 * (at most two) member documents.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSessionRepository @Inject constructor(
    private val auth: AuthRepository,
    private val couples: CoupleRepository,
) : SessionRepository {

    override val session: Flow<SessionState> = auth.authUser
        .flatMapLatest { user ->
            if (user == null) flowOf(SessionState.SignedOut) else sessionFor(user)
        }
        .onStart { emit(SessionState.Loading) }
        .catch { emit(SessionState.Error(it)) }

    private fun sessionFor(user: AuthUser): Flow<SessionState> =
        couples.observeProfile(user.uid).flatMapLatest { profile ->
            when {
                profile == null -> flowOf(SessionState.NeedsProfile(user))
                profile.coupleId == null -> flowOf(SessionState.NeedsCouple(profile))
                else -> couples.observeCouple(profile.coupleId).map { stateFor(profile, it) }
            }
        }

    companion object {
        internal fun stateFor(profile: UserProfile, snapshot: CoupleSnapshot?): SessionState {
            if (snapshot == null) {
                return SessionState.Error(IllegalStateException("Couple space ${profile.coupleId} is not readable"))
            }
            // The member document can lag the profile update by a moment: stay in Loading until it is visible.
            val me = snapshot.members.firstOrNull { it.uid == profile.uid } ?: return SessionState.Loading
            val partner = snapshot.members.firstOrNull { it.uid != profile.uid }
            return if (partner == null) {
                SessionState.AwaitingPartner(profile, snapshot.couple, me)
            } else {
                SessionState.Paired(profile, snapshot.couple, me, partner)
            }
        }
    }
}
