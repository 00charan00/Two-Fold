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
import com.twofold.app.feature.health.body.BodyScreen
import com.twofold.app.feature.health.calendar.CycleCalendarScreen
import com.twofold.app.feature.health.insights.InsightsScreen
import com.twofold.app.feature.health.meds.MedsScreen
import com.twofold.app.feature.health.period.PeriodScreen

/**
 * The Health tab. A Girl gets the period area and the cycle calendar. A Boy gets a plain "coming soon" note until his
 * view-only screens exist (nothing is recorded or shown from here). Someone who has not chosen Girl or Boy yet is pointed
 * to "Finish your profile".
 */
@Composable
fun HealthScreen(modifier: Modifier = Modifier, viewModel: HealthViewModel = hiltViewModel()) {
    val role by viewModel.role.collectAsStateWithLifecycle()
    when (role) {
        HealthRole.GIRL -> Sections(
            modifier,
            listOf(
                Section(R.string.cal_tab_period) { PeriodScreen() },
                Section(R.string.cal_tab_calendar) { CycleCalendarScreen() },
                Section(R.string.health_tab_body) { BodyScreen() },
                Section(R.string.health_tab_meds) { MedsScreen() },
                Section(R.string.health_tab_insights) { InsightsScreen() },
            ),
        )
        HealthRole.LOADING -> Unit
        HealthRole.BOY -> Sections(
            modifier,
            listOf(
                Section(R.string.health_tab_her_cycle) { CycleCalendarScreen(readOnly = true) },
                Section(R.string.health_tab_body) { BodyScreen() },
                Section(R.string.health_tab_meds) { MedsScreen() },
                Section(R.string.health_tab_insights) { InsightsScreen() },
            ),
        )
        // No gender yet: nothing here can be recorded, so there is no body section either.
        HealthRole.UNKNOWN -> Note(R.string.health_unknown_title, R.string.health_unknown_body, modifier)
    }
}

private class Section(val labelRes: Int, val content: @Composable () -> Unit)

/** A segmented switch at the top and the chosen section below it. */
@Composable
private fun Sections(modifier: Modifier, sections: List<Section>) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier = modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            sections.forEachIndexed { index, section ->
                // Five buttons share one row, so the tick is left out and the padding is small: the whole word fits
                // ("Calendar" used to be cut to "Calen..."). The selected button is still shown by its colour.
                SegmentedButton(
                    selected = tab == index,
                    onClick = { tab = index },
                    shape = SegmentedButtonDefaults.itemShape(index, sections.size),
                    icon = {},
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
                ) {
                    Text(
                        text = stringResource(section.labelRes),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        sections[tab.coerceIn(0, sections.lastIndex)].content()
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
