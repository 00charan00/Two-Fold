package com.twofold.app.feature.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.model.AboutYou
import com.twofold.app.domain.model.AboutYouValidation
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.model.ImportantDates
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.CoupleRepository
import com.twofold.app.domain.repository.ImportantDateRepository
import com.twofold.app.domain.repository.SessionRepository
import com.twofold.app.feature.couple.coupleErrorRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class FinishProfileState(
    /** True while the saved profile still lacks the gender or the birthday: the Home card shows. */
    val needed: Boolean = false,
    val dialogOpen: Boolean = false,
    val savedGender: Gender? = null,
    val draft: AboutYou = AboutYou(),
    /** The couple's "Together since", if one exists, shown so it is confirmed rather than overwritten by accident. */
    val existingTogether: LocalDate? = null,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

private data class Who(val uid: String, val name: String, val coupleId: String, val saved: AboutYou)

/** The "Finish your profile" card for people who signed up before the About-you step existed. Never blocks anything. */
@HiltViewModel
class FinishProfileViewModel @Inject constructor(
    session: SessionRepository,
    private val couples: CoupleRepository,
    private val dates: ImportantDateRepository,
    private val clock: Clock,
) : ViewModel() {

    private val who = MutableStateFlow<Who?>(null)
    private val together = MutableStateFlow<LocalDate?>(null)
    private val ui = MutableStateFlow(FinishProfileState())

    val state: StateFlow<FinishProfileState> = combine(ui, who, together) { local, me, existing ->
        local.copy(
            needed = me != null && !me.saved.isComplete,
            savedGender = me?.saved?.gender,
            existingTogether = existing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinishProfileState())

    init {
        viewModelScope.launch {
            session.session.collect { s ->
                who.value = when (s) {
                    is SessionState.Paired -> Who(s.profile.uid, s.me.displayName, s.couple.id, s.profile.about)
                    is SessionState.AwaitingPartner -> Who(s.profile.uid, s.me.displayName, s.couple.id, s.profile.about)
                    SessionState.Loading, is SessionState.Error -> who.value // a hiccup changes nothing
                    else -> null
                }
            }
        }
        viewModelScope.launch {
            dates.observeAll().collect { list -> together.value = list.firstOrNull { it.id == ImportantDates.TOGETHER_ID }?.date }
        }
    }

    fun open() {
        val me = who.value ?: return
        // Pre-fill what is already known: the saved answers, and the couple's existing "Together since" to confirm.
        ui.value = FinishProfileState(
            dialogOpen = true,
            draft = me.saved.copy(commitmentDate = me.saved.commitmentDate ?: together.value),
        )
    }

    fun close() = ui.update { it.copy(dialogOpen = false, errorRes = null) }

    fun onGender(value: Gender) = ui.update { it.copy(draft = it.draft.copy(gender = value), errorRes = null) }
    fun onBirthday(value: LocalDate) = ui.update { it.copy(draft = it.draft.copy(birthday = value), errorRes = null) }
    fun onCommitment(value: LocalDate?) = ui.update { it.copy(draft = it.draft.copy(commitmentDate = value), errorRes = null) }

    fun save() {
        val me = who.value ?: return
        if (ui.value.isSaving) return
        val draft = ui.value.draft
        AboutYouValidation.validate(draft, me.saved, LocalDate.now(clock), requireAll = true)?.let { problem ->
            ui.update { it.copy(errorRes = problem.messageRes()) }
            return
        }
        ui.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = couples.saveAbout(me.uid, me.coupleId, draft)
            if (result.isSuccess) {
                // The person has just confirmed these answers, so they are published now. If the couple is not paired
                // yet these calls fail harmlessly and the applier publishes them once it is.
                draft.birthday?.let { dates.setBirthday(me.name, it) }
                val commitment = draft.commitmentDate
                if (commitment != null && commitment != together.value) dates.setTogetherSince(commitment)
            }
            ui.update {
                it.copy(
                    isSaving = false,
                    dialogOpen = !result.isSuccess,
                    errorRes = result.exceptionOrNull()?.coupleErrorRes(),
                )
            }
        }
    }
}
