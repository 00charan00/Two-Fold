package com.twofold.app.feature.planner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.twofold.app.R

/** The Planner tab: entry point to Reminders, Bucket List, Travel, Office Schedule and Subscriptions. */
@Composable
fun PlannerScreen(
    onOpenReminders: () -> Unit,
    onOpenBucket: () -> Unit,
    onOpenTravel: () -> Unit,
    onOpenOffice: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.nav_planner),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        ModuleCard(
            icon = Icons.Rounded.Notifications,
            title = stringResource(R.string.reminders_title),
            subtitle = stringResource(R.string.planner_reminders_subtitle),
            onClick = onOpenReminders,
        )
        ModuleCard(
            icon = Icons.Rounded.Checklist,
            title = stringResource(R.string.planner_bucket_list),
            subtitle = stringResource(R.string.planner_bucket_subtitle),
            onClick = onOpenBucket,
        )
        ModuleCard(
            icon = Icons.Rounded.Flight,
            title = stringResource(R.string.planner_travel),
            subtitle = stringResource(R.string.planner_travel_subtitle),
            onClick = onOpenTravel,
        )
        ModuleCard(
            icon = Icons.Rounded.EditCalendar,
            title = stringResource(R.string.planner_office),
            subtitle = stringResource(R.string.planner_office_subtitle),
            onClick = onOpenOffice,
        )
        ModuleCard(
            icon = Icons.Rounded.Subscriptions,
            title = stringResource(R.string.planner_subscriptions),
            subtitle = stringResource(R.string.planner_subscriptions_subtitle),
            onClick = onOpenSubscriptions,
        )
    }
}

/** A module entry. With no [onClick] it is shown dimmed and inert, labelled as not built yet. */
@Composable
internal fun ModuleCard(icon: ImageVector, title: String, subtitle: String, onClick: (() -> Unit)?) {
    val enabled = onClick != null
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
