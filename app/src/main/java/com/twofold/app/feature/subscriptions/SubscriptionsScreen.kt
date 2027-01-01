package com.twofold.app.feature.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.BillingInterval
import com.twofold.app.domain.model.IntervalUnit
import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionCategory
import com.twofold.app.domain.model.SubscriptionLogic
import com.twofold.app.domain.model.SubscriptionStatus
import com.twofold.app.ui.components.DropdownField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    viewModel: SubscriptionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    var showReminders by rememberSaveable { mutableStateOf(false) }
    if (showReminders) RenewalRemindersDialog(onDismiss = { showReminders = false })

    val notice = state.renewal
    val renewedText = notice?.let {
        stringResource(R.string.subs_renewed_snackbar, it.previous.name, it.newNextBilling.formatSubscriptionDate())
    }
    val undoLabel = stringResource(R.string.common_undo)
    LaunchedEffect(notice) {
        if (notice != null && renewedText != null) {
            val result = snackbarHost.showSnackbar(renewedText, actionLabel = undoLabel)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoRenewal(notice) else viewModel.dismissRenewal()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.subs_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showReminders = true }) {
                        Icon(Icons.Rounded.Notifications, contentDescription = stringResource(R.string.subs_reminders_button))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.subs_add))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "overview") { OverviewCard(state) }
            item(key = "upcoming") { UpcomingCard(state) }
            item(key = "tabs") {
                val tabs = listOf(SubscriptionTab.CURRENT to R.string.subs_tab_current, SubscriptionTab.HISTORY to R.string.subs_tab_history)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, (tab, label) ->
                        SegmentedButton(
                            selected = state.tab == tab,
                            onClick = { viewModel.onTabChange(tab) },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                        ) { com.twofold.app.ui.components.SegmentLabel(label) }
                    }
                }
            }
            item(key = "filters") { Filters(state, viewModel) }
            if (!state.isLoading && state.items.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(if (state.tab == SubscriptionTab.CURRENT) R.string.subs_empty else R.string.subs_empty_history),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
            items(state.items, key = { it.id }) { sub ->
                SubscriptionCard(
                    sub = sub,
                    state = state,
                    onClick = { onOpen(sub.id) },
                    onMarkRenewed = { viewModel.markRenewed(sub) },
                    onDelete = { viewModel.delete(sub) },
                )
            }
        }
    }
}

@Composable
private fun OverviewCard(state: SubscriptionsUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.subs_overview_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            val overview = state.overview
            Text(
                text = pluralStringResource(R.plurals.subs_active_count, overview.activeCount, overview.activeCount),
                style = MaterialTheme.typography.bodyLarge,
            )
            overview.totals.forEach { total ->
                Text(
                    text = stringResource(
                        R.string.subs_overview_line,
                        total.currency,
                        moneyText(total.monthlyMinor, total.currency),
                        moneyText(total.yearlyMinor, total.currency),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (overview.byPayer.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.subs_by_payer_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                overview.byPayer.forEach { payer ->
                    Text(
                        text = stringResource(
                            R.string.subs_payer_line,
                            payerName(payer.payerUid, state),
                            moneyText(payer.monthlyMinor, payer.currency),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (overview.activeCount > 0) {
                Text(
                    text = stringResource(R.string.subs_overview_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun UpcomingCard(state: SubscriptionsUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.subs_upcoming_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            if (state.upcoming.isEmpty()) {
                Text(
                    text = stringResource(R.string.subs_upcoming_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.upcoming.forEach { sub ->
                Text(
                    text = stringResource(
                        R.string.subs_upcoming_line,
                        sub.name,
                        stringResource(R.string.subs_amount_frequency, moneyText(sub.amountMinor, sub.currency), renewalLabel(sub, state.today)),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun Filters(state: SubscriptionsUiState, viewModel: SubscriptionsViewModel) {
    val members = buildList {
        state.myUid?.let { add(it) }
        state.names.keys.filter { it != state.myUid }.forEach { add(it) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        DropdownField(
            label = stringResource(R.string.subs_filter_paid_by),
            value = state.payerFilter?.let { payerName(it, state) } ?: stringResource(R.string.subs_filter_anyone),
            options = listOf<String?>(null) + members,
            optionLabel = { uid -> if (uid == null) stringResource(R.string.subs_filter_anyone) else payerName(uid, state) },
            onSelect = viewModel::onPayerFilter,
            modifier = Modifier.weight(1f),
        )
        DropdownField(
            label = stringResource(R.string.subs_filter_category),
            value = state.categoryFilter?.let { stringResource(it.labelRes()) } ?: stringResource(R.string.subs_filter_all_categories),
            options = listOf<SubscriptionCategory?>(null) + SubscriptionCategory.entries,
            optionLabel = { c -> if (c == null) stringResource(R.string.subs_filter_all_categories) else stringResource(c.labelRes()) },
            onSelect = viewModel::onCategoryFilter,
            modifier = Modifier.weight(1f),
        )
    }
}

/** "You" for this phone's owner, otherwise the partner's display name. */
@Composable
private fun payerName(uid: String, state: SubscriptionsUiState): String =
    if (uid == state.myUid) stringResource(R.string.subs_filter_you) else state.names[uid] ?: stringResource(R.string.budget_partner_fallback)

@Composable
private fun SubscriptionCard(
    sub: Subscription,
    state: SubscriptionsUiState,
    onClick: () -> Unit,
    onMarkRenewed: () -> Unit,
    onDelete: () -> Unit,
) {
    val isCurrent = sub.status.isCurrent
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = sub.name, style = MaterialTheme.typography.titleMedium)
                // What is actually paid, clearly apart from the calculated equivalent below.
                Text(
                    text = stringResource(R.string.subs_amount_frequency, moneyText(sub.amountMinor, sub.currency), frequencyLabel(sub)),
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (sub.status == SubscriptionStatus.ACTIVE && sub.interval != BillingInterval(1, IntervalUnit.MONTH)) {
                    Text(
                        text = stringResource(R.string.subs_equivalent, moneyText(SubscriptionLogic.monthlyMinor(sub), sub.currency)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(sub.status.labelRes()) + " · " + (sub.customCategory ?: stringResource(sub.category.labelRes())),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
                if (isCurrent) {
                    Text(
                        text = stringResource(R.string.subs_next_billing, sub.nextBilling.formatSubscriptionDate()) + " · " +
                            renewalLabel(sub, state.today),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                sub.cancelledOn?.let {
                    Text(
                        text = stringResource(R.string.subs_cancelled_on, it.formatSubscriptionDate()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                sub.lastRenewedOn?.let {
                    Text(
                        text = stringResource(R.string.subs_last_renewed, it.formatSubscriptionDate()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (sub.paidBy == state.myUid) {
                        stringResource(R.string.subs_paid_by_you)
                    } else {
                        stringResource(R.string.subs_paid_by, payerName(sub.paidBy, state))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (sub.status == SubscriptionStatus.ACTIVE) {
                    TextButton(onClick = onMarkRenewed) { Text(stringResource(R.string.subs_mark_renewed)) }
                }
            }
            if (sub.pendingSync) {
                Icon(
                    Icons.Rounded.CloudUpload,
                    contentDescription = stringResource(R.string.reminders_waiting_to_sync),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            // Subscriptions are always shared, so deleting one asks the partner too.
            com.twofold.app.ui.components.DeleteIconButton(itemName = sub.name, needsPartner = true, onConfirm = onDelete)
        }
    }
}
