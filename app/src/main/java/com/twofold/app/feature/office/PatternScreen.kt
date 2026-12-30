package com.twofold.app.feature.office

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.WeeklyPattern
import com.twofold.app.domain.model.WorkMode
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields

private fun messageText(context: Context, messageRes: Int): String = context.getString(messageRes)

/** Edit my usual week: for each weekday, office, home or off. Holidays, leave and one-off changes are added on top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatternScreen(
    onClose: () -> Unit,
    viewModel: PatternViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]

    LaunchedEffect(state.finished) { if (state.finished) onClose() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(messageText(context, it)) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.office_my_week), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        val modes = state.modes
        if (modes == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(if (state.hasSaved) R.string.office_week_hint else R.string.office_week_hint_new),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val firstDay = WeekFields.of(locale).firstDayOfWeek
            val options = WorkMode.entries
            for (i in 0 until 7) {
                val day = DayOfWeek.of(((firstDay.value - 1 + i) % 7) + 1)
                Text(day.getDisplayName(TextStyle.FULL, locale), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = modes[day] == option,
                            onClick = { viewModel.setMode(day, option) },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        ) { Text(stringResource(option.labelRes()), maxLines = 1) }
                    }
                }
            }
            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.common_save))
            }
            PartnerWeekCard(state.partnerName, state.partnerPattern)
        }
    }
}

/** A read-only summary of my partner's usual week. */
@Composable
private fun PartnerWeekCard(name: String?, pattern: WeeklyPattern?) {
    val locale = LocalConfiguration.current.locales[0]
    val label = name ?: stringResource(R.string.budget_partner_fallback)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.office_partner_week_title, label), style = MaterialTheme.typography.titleSmall)
            if (pattern == null) {
                Text(
                    stringResource(R.string.office_partner_week_unset, label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val firstDay = WeekFields.of(locale).firstDayOfWeek
                for (i in 0 until 7) {
                    val day = DayOfWeek.of(((firstDay.value - 1 + i) % 7) + 1)
                    Text(
                        text = stringResource(
                            R.string.office_week_line,
                            day.getDisplayName(TextStyle.FULL, locale),
                            stringResource(pattern.modeOn(day).labelRes()),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
