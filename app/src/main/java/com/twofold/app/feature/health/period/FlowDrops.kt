package com.twofold.app.feature.health.period

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.model.DailyFlow

private val DropRed = Color(0xFFC62828)

/** How many full drops a flow is drawn with: light 1, medium 2, heavy 3. Spotting and none have no full drop. */
fun DailyFlow.dropCount(): Int = when (this) {
    DailyFlow.LIGHT -> 1
    DailyFlow.MEDIUM -> 2
    DailyFlow.HEAVY -> 3
    DailyFlow.SPOTTING, DailyFlow.NONE -> 0
}

/**
 * One day of a past period: "Day 3" and its flow drawn as drops (light one drop, medium two, heavy three, spotting a small
 * outlined drop). A day with nothing recorded shows a dash and "none" is written out. The words are still there for screen
 * readers ("Day 3, Medium").
 */
@Composable
fun DayFlowRow(dayNumber: Int, flow: DailyFlow?, modifier: Modifier = Modifier) {
    val words = stringResource(flow?.labelRes() ?: R.string.period_flow_not_recorded)
    val description = stringResource(R.string.period_day_desc, dayNumber, words)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.period_day_label, dayNumber),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(DAY_LABEL_WIDTH).clearAndSetSemantics { },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clearAndSetSemantics { }) {
            when (flow) {
                null -> Text("–", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DailyFlow.NONE -> Text(
                    stringResource(R.string.period_flow_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DailyFlow.SPOTTING -> Icon(Icons.Outlined.OutlinedDrop, contentDescription = null, tint = DropRed, modifier = Modifier.size(SPOT_SIZE))
                else -> repeat(flow.dropCount()) {
                    Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = DropRed, modifier = Modifier.size(DROP_SIZE))
                }
            }
        }
    }
}

private val DAY_LABEL_WIDTH = 56.dp
private val DROP_SIZE = 18.dp
private val SPOT_SIZE = 13.dp
