package com.twofold.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.model.CalendarOwner
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DayMarker
import com.twofold.app.domain.model.MarkerKind

/** Whose a marker is, for its colour: his blue, her pink, both of them half and half. */
enum class MarkerPerson { HIM, HER, BOTH, ME_UNKNOWN, PARTNER_UNKNOWN }

/** Maps "mine / my partner's / shared" to a person, using the gender of whoever holds this phone (null = not chosen yet). */
fun markerPerson(owner: CalendarOwner, meIsGirl: Boolean?): MarkerPerson = when (owner) {
    CalendarOwner.SHARED -> MarkerPerson.BOTH
    CalendarOwner.MINE -> when (meIsGirl) {
        true -> MarkerPerson.HER
        false -> MarkerPerson.HIM
        null -> MarkerPerson.ME_UNKNOWN
    }
    CalendarOwner.PARTNER -> when (meIsGirl) {
        true -> MarkerPerson.HIM
        false -> MarkerPerson.HER
        null -> MarkerPerson.PARTNER_UNKNOWN
    }
}

private val DropRed = Color(0xFFC62828)
private val TickGreen = Color(0xFF2E7D32)

@Composable
private fun herColor(): Color = if (isSystemInDarkTheme()) Color(0xFFFF8AB5) else Color(0xFFE0407F)

@Composable
private fun himColor(): Color = if (isSystemInDarkTheme()) Color(0xFF7DB2FF) else Color(0xFF2F7DE1)

/** The single colour of a person, or null for [MarkerPerson.BOTH] (which uses two). */
@Composable
fun MarkerPerson.singleColor(): Color? = when (this) {
    MarkerPerson.HIM -> himColor()
    MarkerPerson.HER -> herColor()
    MarkerPerson.BOTH -> null
    // Someone who has not chosen Girl or Boy yet keeps the older rose and lavender until they do.
    MarkerPerson.ME_UNKNOWN -> if (isSystemInDarkTheme()) Color(0xFFFFC4D0) else Color(0xFFF2A0B4)
    MarkerPerson.PARTNER_UNKNOWN -> if (isSystemInDarkTheme()) Color(0xFFB9A6FF) else Color(0xFF8E78E0)
}

/** Draws only the left or the right half of whatever it clips. */
private class HalfShape(private val left: Boolean) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val half = size.width / 2f
        return Outline.Rectangle(if (left) Rect(0f, 0f, half, size.height) else Rect(half, 0f, size.width, size.height))
    }
}

/** One icon in a person's colour. [BOTH][MarkerPerson.BOTH] is drawn half pink, half blue. [ticked] adds a small green tick. */
@Composable
fun MarkerIcon(icon: ImageVector, person: MarkerPerson?, size: Dp, modifier: Modifier = Modifier, ticked: Boolean = false) {
    Box(modifier = modifier.size(size).clearAndSetSemantics { }) {
        when {
            person == null -> Icon(icon, contentDescription = null, tint = DropRed, modifier = Modifier.fillMaxSize())
            person == MarkerPerson.BOTH -> {
                Icon(icon, contentDescription = null, tint = herColor(), modifier = Modifier.fillMaxSize().clip(HalfShape(left = true)))
                Icon(icon, contentDescription = null, tint = himColor(), modifier = Modifier.fillMaxSize().clip(HalfShape(left = false)))
            }
            else -> Icon(icon, contentDescription = null, tint = person.singleColor() ?: DropRed, modifier = Modifier.fillMaxSize())
        }
        if (ticked) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * TICK_FRACTION)
                    .background(MaterialTheme.colorScheme.surface, CircleShape),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = TickGreen, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

private const val TICK_FRACTION = 0.6f

/** A small round dot for filter chips and keys: one colour, or half and half for "shared". */
@Composable
fun OwnerDot(owner: CalendarOwner, meIsGirl: Boolean?, size: Dp = 10.dp) {
    val person = markerPerson(owner, meIsGirl)
    val single = person.singleColor()
    if (single != null) {
        Box(Modifier.size(size).background(single, CircleShape))
    } else {
        Row(Modifier.size(size).clip(CircleShape)) {
            Box(Modifier.size(size / 2, size).background(herColor()))
            Box(Modifier.size(size / 2, size).background(himColor()))
        }
    }
}

// ---------------------------------------------------------------------------------------------------- icons and words

fun MarkerKind.icon(): ImageVector = when (this) {
    MarkerKind.PERIOD -> Icons.Rounded.WaterDrop
    MarkerKind.OFFICE -> Icons.Rounded.Business
    MarkerKind.HOME -> Icons.Rounded.Home
    MarkerKind.DAY_OFF -> Icons.Rounded.Weekend
    MarkerKind.MEDICATION -> CapsuleIcon
    MarkerKind.LEAVE -> Icons.Rounded.BeachAccess
    MarkerKind.HOLIDAY -> Icons.Rounded.Celebration
    MarkerKind.TRIP -> Icons.Rounded.Flight
    MarkerKind.PLAN -> Icons.Rounded.Event
    MarkerKind.REMINDER -> Icons.Rounded.Notifications
    MarkerKind.BUCKET -> Icons.Rounded.Flag
    MarkerKind.PLACE -> Icons.Rounded.Place
    MarkerKind.WATCH -> Icons.Rounded.Movie
    MarkerKind.RENEWAL -> Icons.Rounded.CreditCard
    MarkerKind.BIRTHDAY -> Icons.Rounded.Cake
    MarkerKind.SPECIAL -> Icons.Rounded.Favorite
}

fun MarkerKind.labelRes(): Int = when (this) {
    MarkerKind.PERIOD -> R.string.cal_key_period
    MarkerKind.OFFICE -> R.string.cal_key_office
    MarkerKind.HOME -> R.string.cal_key_home
    MarkerKind.DAY_OFF -> R.string.cal_key_day_off
    MarkerKind.MEDICATION -> R.string.cal_key_medication
    MarkerKind.LEAVE -> R.string.cal_key_leave
    MarkerKind.HOLIDAY -> R.string.cal_key_holiday
    MarkerKind.TRIP -> R.string.cal_key_trip
    MarkerKind.PLAN -> R.string.cal_key_plan
    MarkerKind.REMINDER -> R.string.cal_key_reminder
    MarkerKind.BUCKET -> R.string.cal_key_bucket
    MarkerKind.PLACE -> R.string.cal_key_place
    MarkerKind.WATCH -> R.string.cal_key_watch
    MarkerKind.RENEWAL -> R.string.cal_key_renewal
    MarkerKind.BIRTHDAY -> R.string.cal_key_birthday
    MarkerKind.SPECIAL -> R.string.cal_key_special
}

/** The icon for a day of the office schedule (the Office screen shows one per person). */
fun DayKind.markerKind(): MarkerKind? = when (this) {
    DayKind.OFFICE -> MarkerKind.OFFICE
    DayKind.HOME -> MarkerKind.HOME
    DayKind.OFF -> MarkerKind.DAY_OFF
    DayKind.LEAVE -> MarkerKind.LEAVE
    DayKind.HOLIDAY -> MarkerKind.HOLIDAY
    DayKind.UNSET -> null
}

// ---------------------------------------------------------------------------------------------------- cells and key

/** How many icons a day cell shows and how many it hides behind "+N" (the "+N" itself takes the last slot). */
data class MarkerLayoutPlan(val shown: Int, val hidden: Int)

fun planMarkerLayout(total: Int, perRow: Int, maxRows: Int): MarkerLayoutPlan {
    val capacity = perRow * maxRows
    return if (total <= capacity) MarkerLayoutPlan(total, 0) else MarkerLayoutPlan(capacity - 1, total - (capacity - 1))
}

/**
 * The icons of one day cell: [perRow] per line, at most [maxRows] lines, and "+N" when there are more. Each carries its
 * person's colour; a medication icon gets a tick when every dose that day was taken.
 */
@Composable
fun MarkerGrid(
    markers: List<DayMarker>,
    meIsGirl: Boolean?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 14.dp,
    perRow: Int = 3,
    // Six lines hold 18 icons: every icon of a busy day is shown and the cell grows taller; "+N" only beyond that.
    maxRows: Int = 6,
) {
    if (markers.isEmpty()) return
    val layout = planMarkerLayout(markers.size, perRow, maxRows)
    val overflow = layout.hidden > 0
    val shown = markers.take(layout.shown)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        shown.chunked(perRow).forEachIndexed { index, line ->
            val isLast = index == (shown.size - 1) / perRow
            Row(horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically) {
                line.forEach { marker ->
                    MarkerIcon(
                        icon = marker.kind.icon(),
                        person = if (marker.kind == MarkerKind.PERIOD) null else markerPerson(marker.owner, meIsGirl),
                        size = iconSize,
                        ticked = marker.ticked,
                    )
                }
                if (overflow && isLast) {
                    Text("+${layout.hidden}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

/**
 * A folded bar under a calendar: the (i) icon, the word "Legend", a small preview and an arrow. It starts closed (the
 * calendar stays uncluttered) and a tap opens [content]. The open or closed state lasts while the screen is shown.
 */
@Composable
fun LegendBar(
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val hide = stringResource(R.string.cal_key_hide)
    val show = stringResource(R.string.cal_key_show)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = if (open) hide else show) { open = !open }
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.cal_key_title), style = MaterialTheme.typography.labelLarge)
            Box(modifier = Modifier.weight(1f).clipToBounds()) {
                // The preview is only a hint of what is inside, so it is hidden once the key is open.
                if (!open) preview()
            }
            Icon(
                if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (open) hide else show,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) content()
    }
}

/**
 * The key under a calendar: every icon in [kinds] with its word, folded behind a [LegendBar]. It shows what an icon is, not
 * whose colour it is (the colours are plain to see), so the icons here are drawn in a neutral colour.
 */
@Composable
fun CalendarKey(kinds: List<MarkerKind>, modifier: Modifier = Modifier, showTick: Boolean = false) {
    LegendBar(
        modifier = modifier,
        preview = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                kinds.forEach { kind ->
                    Icon(
                        kind.icon(),
                        contentDescription = null,
                        tint = if (kind == MarkerKind.PERIOD) DropRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        },
    ) { KeyContent(kinds, showTick) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyContent(kinds: List<MarkerKind>, showTick: Boolean) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        kinds.forEach { kind ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(
                    kind.icon(),
                    contentDescription = null,
                    tint = if (kind == MarkerKind.PERIOD) DropRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(stringResource(kind.labelRes()), style = MaterialTheme.typography.labelSmall)
            }
        }
        if (showTick) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = TickGreen, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.cal_key_tick), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Every kind the combined calendar can show, in the order of the key. */
val AllMarkerKinds: List<MarkerKind> = MarkerKind.entries.toList()

/** The kinds the office calendar uses. */
val OfficeMarkerKinds: List<MarkerKind> = listOf(MarkerKind.OFFICE, MarkerKind.HOME, MarkerKind.DAY_OFF, MarkerKind.LEAVE, MarkerKind.HOLIDAY)
