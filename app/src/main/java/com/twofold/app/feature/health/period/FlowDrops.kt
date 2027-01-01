package com.twofold.app.feature.health.period

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WaterDrop as OutlinedDrop
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.model.DailyFlow
import java.time.LocalDate
import java.time.format.TextStyle

private val DropRed = Color(0xFFC62828)
private val DropRedOnDark = Color(0xFFFF8A80)

/** How many full drops a flow is drawn with: light 1, medium 2, heavy 3. Spotting and none have no full drop. */
fun DailyFlow.dropCount(): Int = when (this) {
    DailyFlow.LIGHT -> 1
    DailyFlow.MEDIUM -> 2
    DailyFlow.HEAVY -> 3
    DailyFlow.SPOTTING, DailyFlow.NONE -> 0
}

/**
 * One day of a past period, drawn like a calendar cell: the weekday, the date number and the flow underneath as drops
 * (light one drop, medium two, heavy three, spotting a small outlined drop). A day with nothing recorded shows a dash and
 * "none" is written out. Screen readers hear the whole day at once ("Sat 3 Oct, Medium").
 */
@Composable
fun DayFlowCell(date: LocalDate, flow: DailyFlow?, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    // A lighter red on the dark theme: the dark red of the light theme was hard to see on the dark cards.
    val dropRed = if (androidx.compose.foundation.isSystemInDarkTheme()) DropRedOnDark else DropRed
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
    val words = stringResource(flow?.labelRes() ?: R.string.period_flow_not_recorded)
    val description = stringResource(R.string.period_day_desc, "$weekday ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.SHORT, locale)}", words)
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = CELL_WIDTH)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(10.dp))
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            weekday,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics { })
        // A fixed-height slot, so cells with different flows line up.
        Box(modifier = Modifier.size(width = CELL_WIDTH, height = DROP_SIZE).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            when (flow) {
                null -> Text("–", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DailyFlow.NONE -> Text(
                    stringResource(R.string.period_flow_none_short),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                DailyFlow.SPOTTING -> Icon(Icons.Outlined.OutlinedDrop, contentDescription = null, tint = dropRed, modifier = Modifier.size(SPOT_SIZE))
                else -> Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(flow.dropCount()) {
                        Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = dropRed, modifier = Modifier.size(DROP_ICON))
                    }
                }
            }
        }
    }
}

private val CELL_WIDTH = 44.dp
private val DROP_SIZE = 16.dp
private val DROP_ICON = 14.dp
private val SPOT_SIZE = 12.dp
