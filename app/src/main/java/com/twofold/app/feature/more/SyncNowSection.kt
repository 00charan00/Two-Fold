package com.twofold.app.feature.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.core.sync.SyncNow
import com.twofold.app.core.sync.SyncNowResult
import com.twofold.app.core.sync.SyncStatusRepository
import com.twofold.app.domain.model.SyncStatus
import com.twofold.app.domain.model.SyncSummary
import com.twofold.app.ui.components.SyncIndicator
import com.twofold.app.ui.components.syncIndicatorKind
import com.twofold.app.ui.components.syncStatusText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class SyncNowUiState(
    val status: SyncStatus = SyncStatus(SyncSummary.SYNCING, 0, null),
    val lastSyncedAtMs: Long? = null,
    val running: Boolean = false,
    val result: SyncNowResult? = null,
)

@HiltViewModel
class SyncNowViewModel @Inject constructor(
    syncStatus: SyncStatusRepository,
    private val syncNow: SyncNow,
) : ViewModel() {
    private val running = MutableStateFlow(false)
    private val result = MutableStateFlow<SyncNowResult?>(null)

    val state: StateFlow<SyncNowUiState> = combine(syncStatus.status, syncStatus.lastSyncedAtMs, running, result) { status, last, busy, res ->
        SyncNowUiState(status, last, busy, res)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncNowUiState())

    fun syncNow() {
        if (running.value) return
        viewModelScope.launch {
            running.value = true
            result.value = null
            result.value = syncNow.run()
            running.update { false }
        }
    }
}

/** The "Sync" card in the More tab: what the state is, when it last was fully synced, and a button that really retries. */
@Composable
fun SyncNowSection(modifier: Modifier = Modifier, viewModel: SyncNowViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.syncnow_title), style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SyncIndicator(syncIndicatorKind(state.status))
                Text(syncStatusText(state.status), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
            val last = state.lastSyncedAtMs
            Text(
                text = if (last == null) {
                    stringResource(R.string.syncnow_last_never)
                } else {
                    stringResource(
                        R.string.syncnow_last,
                        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
                            .format(Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault())),
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = viewModel::syncNow, enabled = !state.running, modifier = Modifier.fillMaxWidth()) {
                if (state.running) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.syncnow_running), modifier = Modifier.padding(start = 8.dp))
                } else {
                    Text(stringResource(R.string.syncnow_button))
                }
            }
            state.result?.let { result ->
                Text(
                    stringResource(
                        when (result) {
                            SyncNowResult.DONE -> R.string.syncnow_done
                            SyncNowResult.OFFLINE -> R.string.syncnow_offline
                            SyncNowResult.TIMED_OUT -> R.string.syncnow_timed_out
                            SyncNowResult.FAILED -> R.string.syncnow_failed
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (result == SyncNowResult.DONE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
