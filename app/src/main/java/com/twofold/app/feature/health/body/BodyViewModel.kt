package com.twofold.app.feature.health.body

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.data.notifications.HealthReminderStore
import com.twofold.app.domain.health.Bmi
import com.twofold.app.domain.health.WeightSummary
import com.twofold.app.domain.model.BmiProfile
import com.twofold.app.domain.model.HeightEntry
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.Owned
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.WeightEntry
import com.twofold.app.domain.model.birthdayDateId
import com.twofold.app.domain.repository.HealthRepository
import com.twofold.app.domain.repository.ImportantDateRepository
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
import javax.inject.Inject

/** One person's weight and height records and what is worked out from them (BMI, changes, when the next weigh-in is due). */
data class PersonBody(
    val uid: String,
    val name: String,
    val isMe: Boolean,
    /** Newest first. */
    val weights: List<WeightEntry>,
    /** Newest first. */
    val heights: List<HeightEntry>,
    val summary: WeightSummary,
    /** True when no birthday is known, so the adult BMI words are shown on an assumption the screen must state. */
    val birthdayKnown: Boolean,
)

data class BodyUiState(
    val today: LocalDate,
    val me: PersonBody? = null,
    val partner: PersonBody? = null,
    val isLoading: Boolean = true,
)

/** The pure part of the state: no Android, no coroutines. */
internal fun buildPersonBody(
    uid: String,
    name: String,
    isMe: Boolean,
    weights: List<Owned<WeightEntry>>,
    heights: List<Owned<HeightEntry>>,
    birthday: LocalDate?,
    today: LocalDate,
): PersonBody {
    val myWeights = weights.filter { it.ownerUid == uid }.map { it.value }
    val myHeights = heights.filter { it.ownerUid == uid }.map { it.value }.sortedBy { it.date }
    val profile = BmiProfile(
        dateOfBirth = birthday?.toString(),
        heightCm = myHeights.lastOrNull()?.cm,
        heightHistory = myHeights,
    )
    return PersonBody(
        uid = uid,
        name = name,
        isMe = isMe,
        weights = myWeights.sortedByDescending { it.date },
        heights = myHeights.sortedByDescending { it.date },
        summary = Bmi.summary(myWeights, profile, today),
        birthdayKnown = birthday != null,
    )
}

private fun List<ImportantDate>.birthdayOf(uid: String): LocalDate? = firstOrNull { it.id == birthdayDateId(uid) }?.date

@HiltViewModel
class BodyViewModel @Inject constructor(
    private val repository: HealthRepository,
    session: SessionRepository,
    dates: ImportantDateRepository,
    private val reminders: HealthReminderStore,
    clock: Clock,
) : ViewModel() {

    /** This phone's switch for the weigh-in reminder. */
    val reminderOn: StateFlow<Boolean> = reminders.settings
        .map { it.weightEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), reminders.settings.value.weightEnabled)

    fun setReminder(on: Boolean) = reminders.updateSettings { it.copy(weightEnabled = on) }

    private val today: LocalDate = LocalDate.now(clock)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    private val _dialogError = MutableStateFlow<Int?>(null)

    /** The reason the open dialog could not save, shown inside the dialog. */
    val dialogError: StateFlow<Int?> = _dialogError

    val state: StateFlow<BodyUiState> = combine(
        session.session,
        repository.observeWeights(),
        repository.observeHeights(),
        dates.observeAll(),
    ) { sessionState, weights, heights, importantDates ->
        val (me, partner) = when (sessionState) {
            is SessionState.Paired -> sessionState.me to sessionState.partner
            is SessionState.AwaitingPartner -> sessionState.me to null
            else -> return@combine BodyUiState(today = today)
        }
        BodyUiState(
            today = today,
            me = buildPersonBody(me.uid, me.displayName, true, weights, heights, importantDates.birthdayOf(me.uid), today),
            partner = partner?.let {
                buildPersonBody(it.uid, it.displayName, false, weights, heights, importantDates.birthdayOf(it.uid), today)
            },
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BodyUiState(today = today))

    fun clearDialogError() {
        _dialogError.value = null
    }

    /** Saves a new weight, or changes the one with [id]. Closes the dialog (via [onDone]) only when it was accepted. */
    fun saveWeight(id: String?, date: LocalDate, kg: Float, onDone: () -> Unit) {
        viewModelScope.launch {
            val result = if (id == null) repository.addWeight(date, kg).map { } else repository.updateWeight(id, date, kg)
            result
                .onSuccess {
                    _dialogError.value = null
                    messageChannel.send(R.string.body_snack_weight_saved)
                    onDone()
                }
                .onFailure { _dialogError.value = it.healthMessageRes() }
        }
    }

    fun deleteWeight(id: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteWeight(id)
                .onSuccess {
                    messageChannel.send(R.string.body_snack_weight_deleted)
                    onDone()
                }
                .onFailure { messageChannel.send(it.healthMessageRes()) }
        }
    }

    /** A new height applies from [date] on; earlier weights keep the height they were measured with. */
    fun saveHeight(date: LocalDate, cm: Float, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.addHeight(date, cm)
                .onSuccess {
                    _dialogError.value = null
                    messageChannel.send(R.string.body_snack_height_saved)
                    onDone()
                }
                .onFailure { _dialogError.value = it.healthMessageRes() }
        }
    }
}
