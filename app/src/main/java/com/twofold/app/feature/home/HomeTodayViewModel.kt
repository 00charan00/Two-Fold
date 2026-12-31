package com.twofold.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.cycle.CycleCalendar
import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.model.Medication
import com.twofold.app.domain.model.MedicationLog
import com.twofold.app.domain.model.Owned
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.Phase
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.WeightEntry
import com.twofold.app.domain.repository.HealthRepository
import com.twofold.app.domain.repository.PeriodRepository
import com.twofold.app.domain.repository.SessionRepository
import com.twofold.app.feature.health.body.buildPersonBody
import com.twofold.app.feature.health.meds.buildPersonMeds
import com.twofold.app.feature.health.period.buildPeriodState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Her cycle today, as far as the logged periods tell. Everything ahead is an estimate. */
data class CycleToday(
    /** Day 1 is the first day of bleeding; null when no period covers today. */
    val periodDay: Int?,
    val phase: Phase?,
    val cycleDay: Int?,
    /** Days to the expected next period (negative once late), or null without history. */
    val daysUntilNext: Int?,
)

data class HomeTodayState(
    val isLoading: Boolean = true,
    /** True when I am the Girl: she gets "Log period" as a quick action. */
    val iAmGirl: Boolean = false,
    val cycle: CycleToday? = null,
    /** Names of my own medications due today that have no answer yet. */
    val medsDue: List<String> = emptyList(),
    /** My monthly weigh-in is due. */
    val weighInDue: Boolean = false,
) {
    val hasForYou: Boolean get() = medsDue.isNotEmpty() || weighInDue
}

/** The pure part, so it needs no Android: cycle today, my doses still to answer, my weigh-in. */
internal fun buildHomeToday(
    iAmGirl: Boolean,
    meUid: String,
    meName: String,
    periods: List<PeriodRecord>,
    settings: CycleSettings?,
    medications: List<Owned<Medication>>,
    logs: List<Owned<MedicationLog>>,
    weights: List<Owned<WeightEntry>>,
    today: LocalDate,
): HomeTodayState {
    val cycle = if (periods.isEmpty()) {
        null
    } else {
        val period = buildPeriodState(periods, settings, today)
        val summary = CycleCalendar.summary(periods, settings, today, false)
        CycleToday(
            periodDay = period.dayNumber.takeIf { period.coveringToday != null },
            phase = summary.todayPhase?.phase,
            cycleDay = summary.todayPhase?.cycleDay,
            daysUntilNext = summary.daysUntil,
        )
    }
    val meds = buildPersonMeds(meUid, meName, true, medications, logs, today)
    val due = meds.items.filter { it.dueToday && it.active && it.today == null }.map { it.medication.name }
    val body = buildPersonBody(meUid, meName, true, weights, emptyList(), null, today)
    return HomeTodayState(
        isLoading = false,
        iAmGirl = iAmGirl,
        cycle = cycle,
        medsDue = due,
        weighInDue = body.summary.latest != null && body.summary.dueForUpdate,
    )
}

@HiltViewModel
class HomeTodayViewModel @Inject constructor(
    session: SessionRepository,
    periods: PeriodRepository,
    health: HealthRepository,
    clock: Clock,
) : ViewModel() {
    /** Today's date, checked once a minute so the screen moves on at midnight without being reopened. */
    private val todayFlow = flow {
        while (true) {
            emit(LocalDate.now(clock))
            delay(60_000)
        }
    }.distinctUntilChanged()

    val state: StateFlow<HomeTodayState> = combine(
        session.session, periods.observePeriods(), periods.observeSettings(),
        combine(health.observeMedications(), health.observeMedicationLogs(), health.observeWeights()) { m, l, w -> Triple(m, l, w) },
        todayFlow,
    ) { sessionState, periodList, settings, (meds, logs, weights), today ->
        val me = when (sessionState) {
            is SessionState.Paired -> sessionState.me
            is SessionState.AwaitingPartner -> sessionState.me
            else -> return@combine HomeTodayState()
        }
        buildHomeToday(me.gender == Gender.GIRL, me.uid, me.displayName, periodList, settings, meds, logs, weights, today)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeTodayState())
}
