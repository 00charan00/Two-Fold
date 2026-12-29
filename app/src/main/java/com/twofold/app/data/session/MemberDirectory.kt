package com.twofold.app.data.session

import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Who is who: maps each partner's uid to their display name, for "Added by ...", "Paid by ..." and similar labels
 * in every module. Empty until the couple is fully paired.
 */
@Singleton
class MemberDirectory @Inject constructor(
    session: SessionRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    val names: StateFlow<Map<String, String>> = session.session
        .mapNotNull { state ->
            (state as? SessionState.Paired)?.let { mapOf(it.me.uid to it.me.displayName, it.partner.uid to it.partner.displayName) }
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}
