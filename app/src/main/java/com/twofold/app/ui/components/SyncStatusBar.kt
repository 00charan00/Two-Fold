package com.twofold.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twofold.app.R
import com.twofold.app.domain.model.SyncFailure
import com.twofold.app.domain.model.SyncStatus
import com.twofold.app.domain.model.SyncSummary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The four looks of the sync indicator. */
enum class SyncIndicatorKind {
    /** Everything is saved and synced: a solid green dot. */
    SYNCED_DOT,

    /** Changes are being sent: an orange dot that blinks. */
    SYNCING_DOT,

    /** Something could not be synced: a red hexagon with a white exclamation mark that blinks. */
    ERROR_HEXAGON,

    /** No connection: a Wi-Fi-off icon. */
    OFFLINE_ICON,
    ;

    /** Only the two "something is going on" looks blink, so a calm, synced phone has a calm screen. */
    val blinks: Boolean get() = this == SYNCING_DOT || this == ERROR_HEXAGON
}

/** Which look a sync status gets. Pure, so it is unit tested. */
fun syncIndicatorKind(status: SyncStatus): SyncIndicatorKind = when (status.summary) {
    SyncSummary.SYNCED -> SyncIndicatorKind.SYNCED_DOT
    SyncSummary.SYNCING -> SyncIndicatorKind.SYNCING_DOT
    SyncSummary.FAILED -> SyncIndicatorKind.ERROR_HEXAGON
    SyncSummary.OFFLINE -> SyncIndicatorKind.OFFLINE_ICON
}

private val SyncGreen = Color(0xFF2E7D32)
private val SyncOrange = Color(0xFFF57C00)
private val SyncRed = Color(0xFFD32F2F)

/**
 * The slim strip at the top of every screen: the sync indicator at the top right. Tap it for the words (and, after an
 * error, to dismiss the message). Screen readers hear the same words as the indicator's description.
 */
@Composable
fun SyncIndicatorStrip(status: SyncStatus, onDismissFailure: () -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val text = syncStatusText(status)
    val kind = syncIndicatorKind(status)
    Row(modifier = modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.End) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.sync_indicator_details)) { open = true }
                .semantics {
                    contentDescription = text
                    liveRegion = LiveRegionMode.Polite
                },
            contentAlignment = Alignment.Center,
        ) {
            SyncIndicator(kind)
        }
    }
    if (open) {
        val failed = status.summary == SyncSummary.FAILED
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(if (failed) R.string.sync_dialog_title_failed else R.string.sync_dialog_title)) },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.sync_dialog_close)) } },
            dismissButton = if (failed) {
                {
                    TextButton(onClick = {
                        open = false
                        onDismissFailure()
                    }) { Text(stringResource(R.string.sync_dialog_dismiss)) }
                }
            } else {
                null
            },
        )
    }
}

/** The drawn indicator itself (about 16 dp). Its blinking stops when the phone's animations are switched off. */
@Composable
fun SyncIndicator(kind: SyncIndicatorKind, modifier: Modifier = Modifier) {
    val blink by rememberBlink(kind.blinks)
    when (kind) {
        SyncIndicatorKind.SYNCED_DOT -> Box(modifier.size(14.dp).clip(CircleShape).drawBehind { drawCircle(SyncGreen) })
        SyncIndicatorKind.SYNCING_DOT -> Box(
            modifier.size(14.dp).graphicsLayer { alpha = blink }.clip(CircleShape).drawBehind { drawCircle(SyncOrange) },
        )
        SyncIndicatorKind.OFFLINE_ICON -> Icon(
            Icons.Rounded.WifiOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.size(20.dp),
        )
        SyncIndicatorKind.ERROR_HEXAGON -> Box(
            modifier = modifier.size(22.dp).graphicsLayer { alpha = blink },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(22.dp)) {
                val r = size.minDimension / 2f
                val c = Offset(size.width / 2f, size.height / 2f)
                val path = Path()
                for (i in 0 until 6) {
                    val angle = (PI / 180.0) * (60.0 * i - 90.0)
                    val x = c.x + r * cos(angle).toFloat()
                    val y = c.y + r * sin(angle).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, SyncRed)
            }
            Text("!", color = Color.White, fontSize = 13.sp, lineHeight = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** 1 when not blinking; between 0.25 and 1 while blinking (and 1 all the time if the system animations are off). */
@Composable
private fun rememberBlink(active: Boolean): State<Float> {
    if (!active || !animationsEnabled()) return remember { mutableFloatStateOf(1f) }
    val transition = rememberInfiniteTransition(label = "syncBlink")
    return transition.animateFloat(1f, 0.25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "syncBlinkAlpha")
}

/** The words for a status: what the screen reader says and what the details dialog shows. */
@Composable
fun syncStatusText(status: SyncStatus): String = when (status.summary) {
    SyncSummary.SYNCED -> stringResource(R.string.sync_synced)
    SyncSummary.SYNCING -> pluralStringResource(R.plurals.sync_syncing, status.pendingCount, status.pendingCount)
    SyncSummary.OFFLINE ->
        if (status.pendingCount > 0) {
            pluralStringResource(R.plurals.sync_offline_pending, status.pendingCount, status.pendingCount)
        } else {
            stringResource(R.string.sync_offline)
        }
    SyncSummary.FAILED -> stringResource(
        when (status.failure) {
            SyncFailure.WriteRejected -> R.string.sync_failed_rejected
            SyncFailure.RecordGone -> R.string.sync_failed_gone
            SyncFailure.ListenerFailed -> R.string.sync_failed_connection
            SyncFailure.UnreadableRecords -> R.string.sync_failed_unreadable
            SyncFailure.Other, null -> R.string.sync_failed_other
        },
    )
}
