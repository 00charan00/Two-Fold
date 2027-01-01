package com.twofold.app.data.appvisits

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.domain.repository.AppVisitRepository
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
 * Records every time the app is opened (brought to the foreground, even briefly) for whoever is signed in, and
 * prunes this phone's own old entries once they are outside the retention window. This always runs; there is no
 * setting to turn it off, and both partners can see the "App visits" section in the More tab either way.
 */
@Singleton
class AppVisitCoordinator @Inject constructor(
    private val repository: AppVisitRepository,
    private val holder: ActiveSpaceHolder,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    scope.launch { repository.logVisit() }
                }
            },
        )
        scope.launch {
            holder.space.filterNotNull().collectLatest {
                while (true) {
                    repository.purgeMineIfExpired()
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
