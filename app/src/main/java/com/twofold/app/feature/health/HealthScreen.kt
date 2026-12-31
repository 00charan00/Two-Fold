package com.twofold.app.feature.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.feature.health.calendar.CycleCalendarScreen
import com.twofold.app.feature.health.period.PeriodScreen
import com.twofold.app.ui.components.SegmentLabel

/**
 * The Health tab. A Girl gets the period area and the cycle calendar. A Boy gets a plain "coming soon" note until his
 * view-only screens exist (nothing is recorded or shown from here). Someone who has not chosen Girl or Boy yet is pointed
 * to "Finish your profile".
 */
@Composable
fun HealthScreen(modifier: Modifier = Modifier, viewModel: HealthViewModel = hiltViewModel()) {
    val role by viewModel.role.collectAsStateWithLifecycle()
    when (role) {
        HealthRole.GIRL -> GirlHealth(modifier)
        HealthRole.LOADING -> Unit
        HealthRole.BOY -> Note(R.string.health_boy_title, R.string.health_boy_body, modifier)
        HealthRole.UNKNOWN -> Note(R.string.health_unknown_title, R.string.health_unknown_body, modifier)
    }
}

@Composable
private fun GirlHealth(modifier: Modifier) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val labels = listOf(R.string.cal_tab_period, R.string.cal_tab_calendar)
    Column(modifier = modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            labels.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = tab == index,
                    onClick = { tab = index },
                    shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                ) { SegmentLabel(stringResource(label)) }
            }
        }
        when (tab) {
            0 -> PeriodScreen()
            else -> CycleCalendarScreen()
        }
    }
}

@Composable
private fun Note(titleRes: Int, bodyRes: Int, modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.nav_health),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(bodyRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
