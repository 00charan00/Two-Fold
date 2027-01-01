package com.twofold.app.feature.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionCategory
import com.twofold.app.domain.model.SubscriptionLogic
import com.twofold.app.domain.model.SubscriptionOverview
import com.twofold.app.domain.repository.SubscriptionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

enum class SubscriptionTab { CURRENT, HISTORY }

/** Shown as a snackbar with Undo after "Mark renewed". */
data class RenewalNotice(val previous: Subscription, val newNextBilling: LocalDate)

data class SubscriptionsUiState(
    val tab: SubscriptionTab = SubscriptionTab.CURRENT,
    /** Only subscriptions paid by this uid, or null for anyone. */
    val payerFilter: String? = null,
    val categoryFilter: SubscriptionCategory? = null,
    /** The list for the selected tab and filters, in display order. */
    val items: List<Subscription> = emptyList(),
    /** Overview and upcoming renewals always cover all active subscriptions, whatever the filters say. */
    val overview: SubscriptionOverview = SubscriptionOverview(0, emptyList(), emptyList()),
    val upcoming: List<Subscription> = emptyList(),
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val renewal: RenewalNotice? = null,
    val isLoading: Boolean = true,
)

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val repository: SubscriptionRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    private data class Controls(
        val tab: SubscriptionTab = SubscriptionTab.CURRENT,
        val payer: String? = null,
        val category: SubscriptionCategory? = null,
        val renewal: RenewalNotice? = null,
    )

    private val controls = MutableStateFlow(Controls())

    val state: StateFlow<SubscriptionsUiState> = combine(
        repository.observeAll(), directory.names, holder.space, controls,
    ) { all, names, space, c ->
        val today = LocalDate.now(clock)
        val inTab = all.filter { (it.status.isCurrent) == (c.tab == SubscriptionTab.CURRENT) }
            .filter { c.payer == null || it.paidBy == c.payer }
            .filter { c.category == null || it.category == c.category }
        SubscriptionsUiState(
            tab = c.tab,
            payerFilter = c.payer,
            categoryFilter = c.category,
            items = SubscriptionLogic.ordered(inTab),
            overview = SubscriptionLogic.overview(all),
            upcoming = SubscriptionLogic.upcoming(all, today, UPCOMING_DAYS),
            today = today,
            names = names,
            myUid = space?.uid,
            renewal = c.renewal,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubscriptionsUiState())

    fun onTabChange(tab: SubscriptionTab) = controls.update { it.copy(tab = tab) }
    fun onPayerFilter(uid: String?) = controls.update { it.copy(payer = uid) }
    fun onCategoryFilter(category: SubscriptionCategory?) = controls.update { it.copy(category = category) }

    /** The delete icon on a card. Subscriptions are shared, so the repository asks the partner first. */
    fun delete(sub: Subscription) {
        viewModelScope.launch { repository.delete(sub.id) }
    }

    fun markRenewed(sub: Subscription) {
        viewModelScope.launch {
            repository.markRenewed(sub.id).onSuccess {
                val updated = repository.get(sub.id)
                if (updated != null) controls.update { it.copy(renewal = RenewalNotice(sub, updated.nextBilling)) }
            }
        }
    }

    fun undoRenewal(notice: RenewalNotice) {
        controls.update { it.copy(renewal = null) }
        viewModelScope.launch { repository.restoreRenewal(notice.previous.id, notice.previous) }
    }

    fun dismissRenewal() = controls.update { it.copy(renewal = null) }

    companion object {
        const val UPCOMING_DAYS = 30
    }
}
