package com.twofold.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twofold.app.R
import com.twofold.app.domain.model.CalendarSource
import com.twofold.app.domain.model.ComingUpItem
import com.twofold.app.domain.model.ComingUpKind
import com.twofold.app.feature.health.calendar.labelRes
import com.twofold.app.feature.office.describe
import com.twofold.app.feature.office.leaveTitle
import com.twofold.app.feature.office.mark
import com.twofold.app.ui.components.rememberPulse
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Both people's office status today and, when a period is logged, where her cycle is. Tapping leads to Health. */
@Composable
internal fun TodayStrip(home: HomeUiState, today: HomeTodayState, onOpenOffice: () -> Unit, onOpenHealth: () -> Unit) {
    val office = home.office
    val cycle = today.cycle
    val showOffice = office != null && office.hasAnySchedule
    if (!showOffice && cycle == null) return
    SectionCard(stringResource(R.string.home_today_title), null) {
        if (showOffice && office != null) {
            Column(Modifier.clickable(onClick = onOpenOffice), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.home_office_you_today, office.me.describe()), style = MaterialTheme.typography.bodyLarge)
                office.partnerName?.let {
                    Text(stringResource(R.string.home_office_partner_today, it, office.partner.describe()), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (cycle != null) {
            val pulse by rememberPulse(active = cycle.periodDay != null)
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onOpenHealth).padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (cycle.periodDay != null) {
                    Icon(
                        Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = Color(0xFFC62828),
                        modifier = Modifier.size(24.dp).graphicsLayer { scaleX = pulse; scaleY = pulse },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(if (today.iAmGirl) R.string.home_today_cycle_yours else R.string.home_today_cycle_hers),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    when {
                        cycle.periodDay != null -> Text(stringResource(R.string.home_today_period_day, cycle.periodDay), style = MaterialTheme.typography.bodyLarge)
                        cycle.phase != null && cycle.cycleDay != null -> Text(
                            stringResource(R.string.home_today_phase, stringResource(cycle.phase.labelRes()), cycle.cycleDay),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    cycle.daysUntilNext?.let { days ->
                        Text(
                            when {
                                days > 0 -> pluralStringResource(R.plurals.home_today_next_in, days, days)
                                days == 0 -> stringResource(R.string.home_today_next_today)
                                else -> pluralStringResource(R.plurals.home_today_next_late, -days, -days)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** The next two weeks from every module in one list. */
@Composable
internal fun ComingUpCard(home: HomeUiState, onOpenCalendar: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    SectionCard(stringResource(R.string.home_up_title), onOpenCalendar) {
        if (home.comingUp.isEmpty()) Muted(stringResource(R.string.home_up_empty))
        home.comingUp.forEach { item -> ComingUpLine(item, home, locale) }
    }
}

@Composable
private fun ComingUpLine(item: ComingUpItem, home: HomeUiState, locale: Locale) {
    val title = when (item.kind) {
        ComingUpKind.LEAVE -> {
            val name = leaveTitle(item.leaveKind ?: com.twofold.app.domain.model.LeaveKind.OTHER, item.title)
            if (item.partners) stringResource(R.string.home_cal_office_line, home.partnerName ?: stringResource(R.string.budget_partner_fallback), name) else name
        }
        else -> item.title
    }
    val kind = stringResource(
        when (item.kind) {
            ComingUpKind.REMINDER -> R.string.home_up_kind_reminder
            ComingUpKind.SPECIAL_DAY -> R.string.home_up_kind_special
            ComingUpKind.TRIP -> R.string.home_up_kind_trip
            ComingUpKind.RENEWAL -> R.string.home_up_kind_renewal
            ComingUpKind.LEAVE -> R.string.home_up_kind_leave
        },
    )
    val whenText = when {
        item.overdue -> stringResource(R.string.home_up_overdue)
        item.ongoing -> stringResource(R.string.home_up_now)
        item.date == home.today -> stringResource(R.string.home_up_today)
        item.date == home.today.plusDays(1) -> stringResource(R.string.home_up_tomorrow)
        else -> item.date.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            whenText,
            style = MaterialTheme.typography.titleSmall,
            color = if (item.overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
}

/** This week at a glance: a drop on period days, letter chips for office status, a dot for anything else. */
@Composable
internal fun WeekStrip(calendar: HomeCalendarUiState, onOpenCalendar: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    if (calendar.isLoading) return
    SectionCard(stringResource(R.string.home_week_title), onOpenCalendar) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            (0..6).forEach { offset ->
                val day = calendar.today.plusDays(offset.toLong())
                val events = calendar.byDay[day].orEmpty()
                WeekDay(day, day == calendar.today, events, locale)
            }
        }
    }
}

@Composable
private fun WeekDay(day: LocalDate, isToday: Boolean, events: List<com.twofold.app.domain.model.CalendarEvent>, locale: Locale) {
    val primary = MaterialTheme.colorScheme.primary
    val office = events.filter { it.source == CalendarSource.OFFICE }.sortedBy { it.owner.ordinal }
    val hasPeriod = events.any { it.source == CalendarSource.PERIOD }
    val others = events.count { it.source != CalendarSource.OFFICE && it.source != CalendarSource.PERIOD }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier.size(32.dp).then(if (isToday) Modifier.background(primary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
        Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
            if (hasPeriod) Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = Color(0xFFC62828), modifier = Modifier.size(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            office.forEach { e ->
                Box(Modifier.background(e.owner.color(), RoundedCornerShape(3.dp)).padding(horizontal = 2.dp)) {
                    Text(e.officeKind?.mark().orEmpty(), fontSize = 8.sp, lineHeight = 10.sp, maxLines = 1, softWrap = false, color = Color(0xFF2B1B20))
                }
            }
        }
        Box(Modifier.size(6.dp).then(if (others > 0) Modifier.background(MaterialTheme.colorScheme.tertiary, CircleShape) else Modifier))
    }
}

/** Things that are waiting for me: doses not yet answered today and the monthly weigh-in. */
@Composable
internal fun ForYouCard(today: HomeTodayState, onOpenHealth: () -> Unit) {
    if (!today.hasForYou) return
    SectionCard(stringResource(R.string.home_foryou_title), onOpenHealth) {
        if (today.medsDue.isNotEmpty()) {
            Text(stringResource(R.string.home_foryou_meds, today.medsDue.joinToString(", ")), style = MaterialTheme.typography.bodyLarge)
        }
        if (today.weighInDue) Text(stringResource(R.string.home_foryou_weigh), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Three quick ways to add something without hunting for the right tab. */
@Composable
internal fun QuickActions(
    showLogPeriod: Boolean,
    onAddReminder: () -> Unit,
    onAddPlace: () -> Unit,
    onLogPeriod: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.home_quick_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = onAddReminder, label = { Text(stringResource(R.string.home_quick_reminder)) }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
            AssistChip(onClick = onAddPlace, label = { Text(stringResource(R.string.home_quick_place)) }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
            if (showLogPeriod) {
                AssistChip(onClick = onLogPeriod, label = { Text(stringResource(R.string.home_quick_period)) }, leadingIcon = { Icon(Icons.Rounded.WaterDrop, null) })
            }
        }
    }
}

/** A heading that folds its content away; the state survives rotation. */
@Composable
internal fun Collapsible(title: String, startOpen: Boolean = false, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                Icon(
                    if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(if (open) R.string.home_collapse else R.string.home_expand),
                )
            }
            if (open) Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}
