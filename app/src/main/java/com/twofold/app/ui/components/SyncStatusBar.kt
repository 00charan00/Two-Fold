package com.twofold.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.model.SyncFailure
import com.twofold.app.domain.model.SyncStatus
import com.twofold.app.domain.model.SyncSummary

/**
 * One slim line that always tells the truth about synchronisation:
 * offline (with how many changes are waiting), syncing, synced, or failed (tap to dismiss).
 */
@Composable
fun SyncStatusBar(status: SyncStatus, onDismissFailure: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (icon, container, content) = when (status.summary) {
        SyncSummary.SYNCED -> Triple(Icons.Rounded.CheckCircle, colors.surfaceContainerLow, colors.onSurfaceVariant)
        SyncSummary.SYNCING -> Triple(Icons.Rounded.Sync, colors.secondaryContainer, colors.onSecondaryContainer)
        SyncSummary.OFFLINE -> Triple(Icons.Rounded.CloudOff, colors.surfaceContainerHigh, colors.onSurfaceVariant)
        SyncSummary.FAILED -> Triple(Icons.Rounded.ErrorOutline, colors.errorContainer, colors.onErrorContainer)
    }
    val text = statusText(status)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { if (status.summary == SyncSummary.FAILED) it.clickable(onClick = onDismissFailure) else it }
            .semantics { contentDescription = text },
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusIcon(icon, content)
            Text(text = text, style = MaterialTheme.typography.labelMedium, color = content)
        }
    }
}

@Composable
private fun StatusIcon(icon: ImageVector, tint: Color) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.padding(0.dp))
}

@Composable
private fun statusText(status: SyncStatus): String = when (status.summary) {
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
