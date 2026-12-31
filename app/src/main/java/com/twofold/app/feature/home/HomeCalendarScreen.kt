package com.twofold.app.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.CalendarEvent
import com.twofold.app.domain.model.CalendarOwner
import com.twofold.app.domain.model.CalendarSource
import com.twofold.app.feature.office.labelRes
import com.twofold.app.feature.office.leaveTitle
import com.twofold.app.feature.office.mark
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/** Rose for shared dates, blush for mine, lavender for my partner's; each tuned for light and dark backgrounds. */
@Composable
internal fun CalendarOwner.color(): Color {
    val dark = isSystemInDarkTheme()
    return when (this) {
        CalendarOwner.SHARED -> if (dark) Color(0xFFFF7FA6) else Color(0xFFD6446F)
        CalendarOwner.MINE -> if (dark) Color(0xFFFFC4D0) else Color(0xFFF2A0B4)
        CalendarOwner.PARTNER -> if (dark) Color(0xFFB9A6FF) else Color(0xFF8E78E0)
    }
}

private fun CalendarSource.labelRes(): Int = when (this) {
    CalendarSource.HOLIDAY -> R.string.home_cal_src_holiday
    CalendarSource.LEAVE -> R.string.home_cal_src_leave
    CalendarSource.TRIP -> R.string.home_cal_src_trip
    CalendarSource.PLAN -> R.string.home_cal_src_plan
    CalendarSource.REMINDER -> R.string.home_cal_src_reminder
    CalendarSource.BUCKET -> R.string.home_cal_src_bucket
    CalendarSource.PLACE -> R.string.home_cal_src_place
    CalendarSource.WATCH -> R.string.home_cal_src_watch
    CalendarSource.SUBSCRIPTION -> R.string.home_cal_src_subscription
    CalendarSource.DATE -> R.string.home_cal_src_dates
    CalendarSource.PERIOD -> R.string.home_cal_src_period
    CalendarSource.OFFICE -> R.string.home_cal_src_office
}

@Composable
private fun CalendarOwner.label(partnerName: String?): String = when (this) {
    CalendarOwner.SHARED -> stringResource(R.string.home_cal_owner_shared)
    CalendarOwner.MINE -> stringResource(R.string.home_cal_owner_mine)
    CalendarOwner.PARTNER ->
        if (partnerName != null) stringResource(R.string.home_cal_owner_partner, partnerName) else stringResource(R.string.home_cal_owner_partner_fallback)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeCalendarScreen(
    onBack: () -> Unit,
    viewModel: HomeCalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]

    Scaffold(
        contentWindowInsets = WindowInsets(0), // the app shell already applies the system-bar insets
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.home_cal_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MonthHeader(state, locale, viewModel::previousMonth, viewModel::nextMonth, viewModel::goToToday)
            MonthGrid(state, locale, viewModel::select)
            Filters(state, viewModel::toggleOwner, viewModel::toggleSource, viewModel::clearFilters)
            DayDetails(state, locale)
        }
    }
}

@Composable
private fun MonthHeader(
    state: HomeCalendarUiState,
    locale: Locale,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(R.string.home_cal_prev_month))
        }
        Text(
            text = state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(R.string.home_cal_next_month))
        }
        TextButton(onClick = onToday) { Text(stringResource(R.string.home_cal_today)) }
    }
}

@Composable
private fun MonthGrid(state: HomeCalendarUiState, locale: Locale, onSelect: (LocalDate) -> Unit) {
    val firstDow: DayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val first = state.month.atDay(1)
    val gridStart = first.with(TemporalAdjusters.previousOrSame(firstDow))
    val offset = (first.dayOfWeek.value - firstDow.value + 7) % 7
    val rows = (offset + state.month.lengthOfMonth() + 6) / 7

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            for (i in 0 until 7) {
                Text(
                    text = firstDow.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        for (week in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val date = gridStart.plusDays((week * 7 + i).toLong())
                    DayCell(
                        date = date,
                        inMonth = date.month == state.month.month,
                        isToday = date == state.today,
                        isSelected = date == state.selected,
                        events = state.byDay[date].orEmpty(),
                        onClick = { onSelect(date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    events: List<CalendarEvent>,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    // Period days get a drop and office status gets a letter chip, so the dots stay for everything else.
    val owners = CalendarOwner.entries.filter { owner ->
        events.any { it.owner == owner && it.source != CalendarSource.PERIOD && it.source != CalendarSource.OFFICE }
    }
    val hasPeriod = events.any { it.source == CalendarSource.PERIOD }
    val office = events.filter { it.source == CalendarSource.OFFICE }.sortedBy { it.owner.ordinal }
    val description = pluralStringResource(R.plurals.home_cal_day_desc, events.size, date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), events.size)
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier
            .aspectRatio(0.85f)
            .padding(1.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(if (isSelected) Modifier.border(BorderStroke(2.dp, primary), RoundedCornerShape(10.dp)) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Box(
            modifier = Modifier
                // At the largest text size a two-digit day needs more than 28 dp; grow instead of wrapping the digits.
                .defaultMinSize(minWidth = 28.dp, minHeight = 28.dp)
                .then(if (isToday) Modifier.background(primary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isToday -> MaterialTheme.colorScheme.onPrimary
                    inMonth -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(8.dp)) {
            owners.forEach { owner -> Box(Modifier.size(7.dp).background(owner.color(), CircleShape)) }
        }
        if (hasPeriod || office.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasPeriod) {
                    Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = Color(0xFFC62828), modifier = Modifier.size(11.dp))
                }
                office.forEach { e ->
                    Box(Modifier.background(e.owner.color(), RoundedCornerShape(3.dp)).padding(horizontal = 2.dp)) {
                        Text(e.officeKind?.mark().orEmpty(), fontSize = 8.sp, lineHeight = 10.sp, maxLines = 1, softWrap = false, color = Color(0xFF2B1B20))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Filters(
    state: HomeCalendarUiState,
    onOwner: (CalendarOwner) -> Unit,
    onSource: (CalendarSource) -> Unit,
    onClear: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.home_cal_filter_whose),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CalendarOwner.entries.forEach { owner ->
                    FilterChip(
                        selected = owner in state.filter.owners,
                        onClick = { onOwner(owner) },
                        label = { Text(owner.label(state.partnerName), maxLines = 1) },
                        leadingIcon = { Box(Modifier.size(10.dp).background(owner.color(), CircleShape)) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.home_cal_filter_what),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CalendarSource.entries.forEach { source ->
                    FilterChip(
                        selected = source in state.filter.sources,
                        onClick = { onSource(source) },
                        label = { Text(stringResource(source.labelRes()), maxLines = 1) },
                    )
                }
            }
            if (state.filter.isActive) {
                TextButton(onClick = onClear) { Text(stringResource(R.string.home_cal_filter_clear)) }
            }
        }
    }
}

@Composable
private fun DayDetails(state: HomeCalendarUiState, locale: Locale) {
    val events = state.byDay[state.selected].orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(state.selected),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (events.isEmpty()) {
            Text(
                text = stringResource(if (state.filter.isActive) R.string.home_cal_nothing_filtered else R.string.home_cal_nothing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        events.forEach { EventRow(it, state.partnerName, locale) }
    }
}

@Composable
private fun EventRow(event: CalendarEvent, partnerName: String?, locale: Locale) {
    val title = when (event.source) {
        CalendarSource.LEAVE -> leaveTitle(event.leaveKind ?: com.twofold.app.domain.model.LeaveKind.OTHER, event.title)
        CalendarSource.PERIOD -> stringResource(R.string.home_cal_period_day)
        CalendarSource.OFFICE -> stringResource(
            R.string.home_cal_office_line,
            event.title.ifBlank { event.owner.label(partnerName) },
            stringResource(event.officeKind?.labelRes() ?: R.string.office_kind_unset),
        )
        else -> event.title
    }
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(8.dp)
                    .height(56.dp)
                    .background(event.owner.color()),
            )
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                val time = event.time?.let { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(it) }
                val kind = stringResource(event.source.labelRes())
                Text(
                    text = listOfNotNull(kind, time, event.owner.label(partnerName)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The small card on Home: three colour dots and a hint; tapping it opens the full calendar. */
@Composable
internal fun CalendarCard(onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.home_cal_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.home_cal_card_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(
                    CalendarOwner.SHARED to R.string.home_cal_owner_shared,
                    CalendarOwner.MINE to R.string.home_cal_owner_mine,
                    CalendarOwner.PARTNER to R.string.home_cal_owner_partner_fallback,
                ).forEach { (owner, label) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(owner.color(), CircleShape))
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
