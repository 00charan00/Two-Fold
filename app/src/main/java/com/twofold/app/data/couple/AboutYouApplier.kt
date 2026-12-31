package com.twofold.app.data.couple

import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.domain.model.AboutYouSharing
import com.twofold.app.domain.model.ImportantDates
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.SharedRecord
import com.twofold.app.domain.model.birthdayDateId
import com.twofold.app.domain.repository.ImportantDateRepository
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Once the couple is paired, publishes the private "About you" answers to the shared special days (the person's
 * birthday, and "Together since" when there is none yet). The decision itself is [AboutYouSharing.plan]; this class
 * only gathers what is known and carries it out. It checks the server for a record that has not reached this phone
 * yet, so a partner's record is never overwritten by a guess. It can run any number of times safely.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class AboutYouApplier @Inject constructor(
    private val session: SessionRepository,
    private val holder: ActiveSpaceHolder,
    private val paths: FirestorePaths,
    private val dates: ImportantDateRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            session.session
                .filterIsInstance<SessionState.Paired>()
                .map { Triple(it.couple.id, it.me.displayName, it.profile.about) }
                .distinctUntilChanged()
                .collectLatest { (coupleId, name, about) ->
                    // The sync coordinator sets the active space a moment after the session says "paired".
                    holder.space.first { it?.coupleId == coupleId }
                    repeat(ATTEMPTS) {
                        if (applyOnce(coupleId, name, about)) return@collectLatest
                        delay(RETRY_MS)
                    }
                }
        }
    }

    /** Returns false when something could not be checked (offline), so the caller tries again later. */
    private suspend fun applyOnce(coupleId: String, name: String, about: com.twofold.app.domain.model.AboutYou): Boolean {
        val uid = holder.space.value?.uid ?: return false
        val birthday = recordOf(coupleId, birthdayDateId(uid)) ?: return false
        val together = recordOf(coupleId, ImportantDates.TOGETHER_ID) ?: return false
        val actions = AboutYouSharing.plan(about, birthday, together)
        actions.birthday?.let { dates.setBirthday(name, it) }
        actions.together?.let { dates.setTogetherSince(it) }
        return true
    }

    /** Local copy first; otherwise ask the server. Null means the server could not be reached. */
    private suspend fun recordOf(coupleId: String, id: String): SharedRecord? {
        dates.get(id)?.let { return SharedRecord.Present(it.date) }
        return try {
            val snapshot = paths.importantDate(coupleId, id).get().await()
            // It exists but has not reached the local database yet: leave it alone.
            if (snapshot.exists()) SharedRecord.Unknown else SharedRecord.Missing
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val ATTEMPTS = 6
        const val RETRY_MS = 30_000L
    }
}
