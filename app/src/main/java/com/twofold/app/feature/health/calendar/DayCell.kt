package com.twofold.app.feature.health.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twofold.app.R
import com.twofold.app.domain.cycle.DayMarks
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.Phase

/** How strongly a logged day is filled: heavier flow, deeper colour. A day with no recorded flow is a medium fill. */
internal fun flowAlpha(flow: DailyFlow?): Float = when (flow) {
    DailyFlow.NONE -> 0.25f
    DailyFlow.SPOTTING -> 0.4f
    DailyFlow.LIGHT -> 0.55f
    null, DailyFlow.MEDIUM -> 0.75f
    DailyFlow.HEAVY -> 0.95f
}

@Composable
internal fun phaseColor(phase: Phase): Color = when (phase) {
    Phase.MENSTRUAL -> MaterialTheme.colorScheme.primary
    Phase.FOLLICULAR -> MaterialTheme.colorScheme.tertiary
    Phase.OVULATION -> MaterialTheme.colorScheme.secondary
    Phase.LUTEAL -> MaterialTheme.colorScheme.outline
}

/**
 * One day of the month grid. Cell fills are only: logged period (deeper with heavier flow), expected period (a light fill
 * with an outline), estimated ovulation. The phase is a thin bar pinned to the bottom and is never a fill. The cell has a
 * minimum height and grows with large text, so numbers never lose a digit.
 */
@Composable
internal fun DayCell(marks: DayMarks, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val fill: Color
    val border: BorderStroke?
    when {
        marks.logged -> { fill = scheme.primary.copy(alpha = flowAlpha(marks.flow)); border = null }
        marks.predicted -> { fill = scheme.primary.copy(alpha = 0.12f); border = BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.7f)) }
        marks.ovulation -> { fill = scheme.secondaryContainer; border = BorderStroke(1.5.dp, scheme.secondary) }
        else -> { fill = Color.Transparent; border = null }
    }
    val darkFill = marks.logged && flowAlpha(marks.flow) >= 0.6f
    val textColor = when {
        darkFill -> scheme.onPrimary
        marks.inMonth -> scheme.onSurface
        else -> scheme.onSurface.copy(alpha = 0.38f)
    }
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .padding(2.dp)
            .clip(shape)
            .background(fill)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(if (marks.isToday) Modifier.border(BorderStroke(2.dp, scheme.onSurface), shape) else Modifier)
            .semantics { contentDescription = description; role = Role.Button }
            .clickable(onClick = onClick)
            .padding(top = 4.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "${marks.date.dayOfMonth}",
            color = textColor,
            fontWeight = if (marks.isToday) FontWeight.Bold else FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 18.sp,
        )
        // Dots take the space between the number and the phase bar, so the bar is always visible.
        Box(modifier = Modifier.weight(1f, fill = false).heightIn(min = 8.dp), contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                // Higher chance = a filled dot, safe day = a ring: told apart by shape, not by colour alone.
                if (marks.fertile) Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.tertiary))
                if (marks.safe) Box(Modifier.size(6.dp).border(1.5.dp, scheme.tertiary, CircleShape))
            }
        }
        val bar = marks.phase?.let { phaseColor(it) } ?: Color.Transparent
        Box(
            Modifier
                .fillMaxWidth(0.7f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (marks.inMonth || marks.phase == null) bar else bar.copy(alpha = 0.4f)),
        )
    }
}

/** The spoken description of a day: the date plus whatever is marked on it. */
@Composable
internal fun dayDescription(marks: DayMarks, dateText: String): String {
    val parts = buildList {
        if (marks.isToday) add(stringResource(R.string.cal_cd_today))
        if (marks.logged) add(stringResource(R.string.cal_cd_period))
        if (marks.predicted) add(stringResource(R.string.cal_cd_predicted))
        if (marks.ovulation) add(stringResource(R.string.cal_cd_ovulation))
        if (marks.fertile) add(stringResource(R.string.cal_cd_fertile))
        if (marks.safe) add(stringResource(R.string.cal_cd_safe))
    }
    return if (parts.isEmpty()) dateText else "$dateText, ${parts.joinToString(", ")}"
}
