package com.twofold.app.feature.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.model.AppVisit
import com.twofold.app.domain.model.AppVisitLogic
import com.twofold.app.domain.repository.AppVisitRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class AppVisitUiState(
    val visits: List<AppVisit> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val zone: ZoneId = ZoneId.systemDefault(),
)

@HiltViewModel
class AppVisitViewModel @Inject constructor(
    repository: AppVisitRepository,
    clock: Clock,
) : ViewModel() {
    val state: StateFlow<AppVisitUiState> = repository.observeAll()
        .map { visits -> AppVisitUiState(visits, LocalDate.now(clock), clock.zone) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppVisitUiState())
}

/**
 * The "App activity" card in the More tab: when the partner opened the app today, and how many times. Both
 * partners always see each other's visits here; there is no setting to turn this off.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppVisitSection(partnerUid: String, partnerName: String, modifier: Modifier = Modifier, viewModel: AppVisitViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val today = remember(state.visits, partnerUid, state.today, state.zone) {
        AppVisitLogic.onDay(state.visits, partnerUid, state.today, state.zone)
    }
    val formatter = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.appvisit_title, partnerName), style = MaterialTheme.typography.titleLarge)
            Text(
                pluralStringResource(R.plurals.appvisit_times_today, today.size, today.size),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (today.isEmpty()) {
                Text(
                    stringResource(R.string.appvisit_empty, partnerName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    today.forEach { visit ->
                        SuggestionChip(
                            onClick = {},
                            label = { Text(formatter.format(visit.visitedAt.atZone(state.zone))) },
                            colors = SuggestionChipDefaults.suggestionChipColors(),
                        )
                    }
                }
            }
        }
    }
}
