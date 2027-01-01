package com.twofold.app.feature.subscriptions

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.BillingFrequency
import com.twofold.app.domain.model.IntervalUnit
import com.twofold.app.domain.model.Money
import com.twofold.app.domain.model.SubscriptionCategory
import com.twofold.app.domain.model.SubscriptionEdit
import com.twofold.app.domain.model.SubscriptionException
import com.twofold.app.domain.model.SubscriptionStatus
import com.twofold.app.domain.model.SubscriptionValidation
import com.twofold.app.domain.repository.SubscriptionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

data class SubscriptionFormState(
    val name: String = "",
    /** What the user typed, e.g. "9.99"; turned into minor units only when saving. */
    val amountText: String = "",
    val currency: String = "USD",
    val frequency: BillingFrequency = BillingFrequency.MONTHLY,
    val customEveryText: String = "1",
    val customUnit: IntervalUnit = IntervalUnit.MONTH,
    val nextBilling: LocalDate = LocalDate.of(1970, 1, 1),
    val category: SubscriptionCategory = SubscriptionCategory.OTHER,
    /** Null while a listed category is chosen; the typed text (maybe empty) while "Custom" is chosen. */
    val customCategory: String? = null,
    val paymentMethod: String = "",
    val paidBy: String = "",
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val notes: String = "",
    val myUid: String = "",
    val partnerUid: String? = null,
    val partnerName: String? = null,
    val isNew: Boolean = true,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved or deleted (or if the subscription no longer exists) so the screen can close. */
    val finished: Boolean = false,
) {
    /** The amount typed, in minor units of [currency], or null when it is not a valid amount yet. */
    val amountMinor: Long?
        get() = if (Money.isKnownCurrency(currency.trim().uppercase())) {
            Money.parse(amountText, Money.fractionDigits(currency.trim().uppercase()))
        } else {
            null
        }
}

@HiltViewModel
class SubscriptionEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: SubscriptionRepository,
    private val directory: MemberDirectory,
    private val holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    /** Null when adding a new subscription. */
    private val subscriptionId: String? = savedStateHandle[ARG_SUBSCRIPTION_ID]

    private val _state = MutableStateFlow(SubscriptionFormState(isNew = subscriptionId == null))
    val state: StateFlow<SubscriptionFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val existing = subscriptionId?.let { repository.get(it) }
        if (subscriptionId != null && existing == null) {
            _state.update { it.copy(isLoading = false, finished = true) }
            return
        }
        val space = holder.space.value ?: run {
            _state.update { it.copy(isLoading = false, finished = true) }
            return
        }
        val names = directory.names.first { it.isNotEmpty() }
        val partner = names.entries.firstOrNull { it.key != space.uid }
        val currency = existing?.currency ?: Money.suggestedCurrency(Locale.getDefault())
        _state.update {
            it.copy(
                name = existing?.name.orEmpty(),
                amountText = existing?.let { e -> Money.toEditText(e.amountMinor, e.currency) }.orEmpty(),
                currency = currency,
                frequency = existing?.frequency ?: BillingFrequency.MONTHLY,
                customEveryText = (existing?.customEvery ?: 1).toString(),
                customUnit = existing?.customUnit ?: IntervalUnit.MONTH,
                nextBilling = existing?.nextBilling ?: LocalDate.now(clock).plusMonths(1),
                category = existing?.category ?: SubscriptionCategory.OTHER,
                customCategory = existing?.customCategory,
                paymentMethod = existing?.paymentMethod.orEmpty(),
                paidBy = existing?.paidBy ?: space.uid,
                status = existing?.status ?: SubscriptionStatus.ACTIVE,
                notes = existing?.notes.orEmpty(),
                myUid = space.uid,
                partnerUid = partner?.key,
                partnerName = partner?.value,
                isNew = existing == null,
                isLoading = false,
            )
        }
    }

    fun onNameChange(value: String) = edit { copy(name = value) }
    fun onAmountChange(value: String) = edit { copy(amountText = value) }
    fun onFrequencyChange(value: BillingFrequency) = edit { copy(frequency = value) }
    fun onCustomEveryChange(value: String) = edit { copy(customEveryText = value.filter { it.isDigit() }.take(3)) }
    fun onCustomUnitChange(value: IntervalUnit) = edit { copy(customUnit = value) }
    fun onNextBillingChange(value: LocalDate) = edit { copy(nextBilling = value) }
    fun onCategoryChange(value: SubscriptionCategory, custom: String?) = edit { copy(category = value, customCategory = custom) }
    fun onPaymentChange(value: String) = edit { copy(paymentMethod = value) }
    fun onPaidByChange(uid: String) = edit { copy(paidBy = uid) }
    fun onStatusChange(value: SubscriptionStatus) = edit { copy(status = value) }
    fun onNotesChange(value: String) = edit { copy(notes = value) }

    private fun edit(change: SubscriptionFormState.() -> SubscriptionFormState) =
        _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val minor = form.amountMinor
        if (minor == null) {
            val currencyOk = Money.isKnownCurrency(form.currency.trim().uppercase())
            _state.update { it.copy(errorRes = if (currencyOk) R.string.subs_err_amount else R.string.subs_err_currency) }
            return
        }
        val edit = SubscriptionEdit(
            name = form.name,
            amountMinor = minor,
            currency = form.currency,
            frequency = form.frequency,
            // Not a number yet counts as 0, which validation rejects for a custom interval.
            customEvery = form.customEveryText.toIntOrNull() ?: 0,
            customUnit = form.customUnit,
            nextBilling = form.nextBilling,
            category = form.category,
            customCategory = form.customCategory,
            paymentMethod = form.paymentMethod,
            paidBy = form.paidBy,
            notes = form.notes,
            status = form.status,
        )
        SubscriptionValidation.validate(edit)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = if (subscriptionId == null) repository.create(edit).map { } else repository.update(subscriptionId, edit)
            finish(result)
        }
    }

    fun delete() {
        val id = subscriptionId ?: return
        if (_state.value.isSaving) return
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch { finish(repository.delete(id)) }
    }

    private fun finish(result: Result<Unit>) = _state.update {
        if (result.isSuccess) {
            it.copy(isSaving = false, finished = true)
        } else {
            it.copy(isSaving = false, errorRes = result.exceptionOrNull().errorRes())
        }
    }

    private fun Throwable?.errorRes(): Int = when (this) {
        is SubscriptionException.Invalid -> error.messageRes()
        is SubscriptionException.NotFound -> R.string.subs_err_not_found
        is SubscriptionException.NotActive -> R.string.subs_err_not_active
        is SubscriptionException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_SUBSCRIPTION_ID = "subscriptionId"
    }
}
