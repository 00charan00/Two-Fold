package com.twofold.app.feature.health.meds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.data.notifications.HealthReminderStore
import com.twofold.app.domain.health.MedicationSchedule
import com.twofold.app.domain.model.Medication
import com.twofold.app.domain.model.MedicationLog
import com.twofold.app.domain.model.MedicationStatus
import com.twofold.app.domain.model.Owned
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.HealthRepository
import com.twofold.app.domain.repository.MedicationDraft
import com.twofold.app.domain.repository.SessionRepository
import com.twofold.app.feature.health.healthMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

/** One medication with what happened today. */
data class MedItem(
    val medication: Medication,
    /** True when it is to be taken today (not ended, right weekday, started). */
    val dueToday: Boolean,
    /** What was recorded for today, or null for "not recorded". */
    val today: MedicationLog?,
    /** Neither ended nor a one-off in the past. */
    val active: Boolean,
)

data class PersonMeds(val uid: String, val name: String, val isMe: Boolean, val items: List<MedItem>)

data class MedsUiState(
    val today: LocalDate,
    val me: PersonMeds? = null,
    val partner: PersonMeds? = null,
    val isLoading: Boolean = true,
)

/** The pure part: groups the records by person, works out what is due today and orders the list. */
internal fun buildPersonMeds(
    uid: String,
    name: String,
    isMe: Boolean,
    medications: List<Owned<Medication>>,
    logs: List<Owned<MedicationLog>>,
    today: LocalDate,
): PersonMeds {
    val todaysLogs = logs.filter { it.ownerUid == uid && it.value.date == today.toString() }.associateBy { it.value.medicationId }
    val items = medications.filter { it.ownerUid == uid }.map { it.value }.map { med ->
        val ended = med.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.isBefore(today) == true
        val oneOffPast = med.repeat == com.twofold.app.domain.model.MedicationRepeat.ONCE &&
            runCatching { LocalDate.parse(med.startDate) }.getOrNull()?.isBefore(today) == true
        MedItem(
            medication = med,
            dueToday = MedicationSchedule.isDueOn(med.startDate, med.endDate, med.repeat, today),
            today = todaysLogs[med.id]?.value,
            active = !ended && !oneOffPast,
        )
    }
    // Due today first, then the other active ones, then the finished; each by time of day and name.
    val sorted = items.sortedWith(
        compareBy<MedItem>({ !it.dueToday }, { !it.active }, { MedicationSchedule.parseTime(it.medication.time) }, { it.medication.name.lowercase() }),
    )
    return PersonMeds(uid, name, isMe, sorted)
}

@HiltViewModel
class MedsViewModel @Inject constructor(
    private val repository: HealthRepository,
    session: SessionRepository,
    private val reminders: HealthReminderStore,
    private val clock: Clock,
) : ViewModel() {

    /** This phone's switch for dose reminders. */
    val reminderOn: StateFlow<Boolean> = reminders.settings
        .map { it.medicationEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), reminders.settings.value.medicationEnabled)

    fun setReminder(on: Boolean) = reminders.updateSettings { it.copy(medicationEnabled = on) }

    private val today: LocalDate = LocalDate.now(clock)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    private val _dialogError = MutableStateFlow<Int?>(null)
    val dialogError: StateFlow<Int?> = _dialogError

    val state: StateFlow<MedsUiState> = combine(
        session.session,
        repository.observeMedications(),
        repository.observeMedicationLogs(),
    ) { sessionState, meds, logs ->
        val (me, partner) = when (sessionState) {
            is SessionState.Paired -> sessionState.me to sessionState.partner
            is SessionState.AwaitingPartner -> sessionState.me to null
            else -> return@combine MedsUiState(today = today)
        }
        MedsUiState(
            today = today,
            me = buildPersonMeds(me.uid, me.displayName, true, meds, logs, today),
            partner = partner?.let { buildPersonMeds(it.uid, it.displayName, false, meds, logs, today) },
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MedsUiState(today = today))

    fun clearDialogError() {
        _dialogError.value = null
    }

    fun save(id: String?, draft: MedicationDraft, onDone: () -> Unit) {
        viewModelScope.launch {
            val result = if (id == null) repository.addMedication(draft).map { } else repository.updateMedication(id, draft)
            result
                .onSuccess {
                    _dialogError.value = null
                    messageChannel.send(R.string.meds_snack_saved)
                    onDone()
                }
                .onFailure { _dialogError.value = it.healthMessageRes() }
        }
    }

    fun delete(id: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteMedication(id)
                .onSuccess {
                    messageChannel.send(R.string.meds_snack_deleted)
                    onDone()
                }
                .onFailure { messageChannel.send(it.healthMessageRes()) }
        }
    }

    /** Taking or skipping today's dose. Choosing the answer that is already recorded clears it again. */
    fun answer(item: MedItem, status: MedicationStatus) {
        viewModelScope.launch {
            val id = item.medication.id
            val result = if (item.today?.status == status) {
                repository.clearTaken(id, today)
            } else {
                val now = LocalTime.now(clock)
                repository.setTaken(id, today, status, "%02d:%02d".format(now.hour, now.minute))
            }
            result.onFailure { messageChannel.send(it.healthMessageRes()) }
        }
    }
}
