package com.twofold.app.data.lovenotes

import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.domain.repository.LoveNoteRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A love note lasts one day. Each phone deletes its own note once the day it was written on has ended: when the app starts,
 * and again just after every midnight while the app is running. (A phone that was never opened cannot do it, which is why
 * the screens also hide any note from an earlier day: see `LoveNoteLogic.current`.) There is no server job for this because
 * the app uses only the free Firebase plan, and the rules let only the writer delete a note.
 */
@Singleton
class LoveNoteExpiry @Inject constructor(
    private val repository: LoveNoteRepository,
    private val holder: ActiveSpaceHolder,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            holder.space.filterNotNull().collectLatest {
                while (true) {
                    repository.deleteMineIfFromEarlierDay()
                    delay(millisUntilJustAfterMidnight())
                }
            }
        }
    }

    private fun millisUntilJustAfterMidnight(): Long {
        val now = ZonedDateTime.now(clock)
        val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusSeconds(MARGIN_SECONDS)
        return Duration.between(now, next).toMillis().coerceAtLeast(MIN_WAIT_MS)
    }

    private companion object {
        const val MARGIN_SECONDS = 5L
        const val MIN_WAIT_MS = 1_000L
    }
}
