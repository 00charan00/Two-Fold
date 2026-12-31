package com.twofold.app.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.feature.planner.ModuleCard

/** The Explore tab: a hub with one card for Places and one for the Watchlist, laid out like the Planner. */
@Composable
fun ExploreScreen(
    onOpenPlaces: () -> Unit,
    onOpenWatchlist: () -> Unit,
    onOpenVault: () -> Unit,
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
            text = stringResource(R.string.nav_explore),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        ModuleCard(
            icon = Icons.Rounded.Explore,
            title = stringResource(R.string.places_title),
            subtitle = stringResource(R.string.explore_places_subtitle),
            onClick = onOpenPlaces,
        )
        ModuleCard(
            icon = Icons.Rounded.Movie,
            title = stringResource(R.string.nav_watchlist),
            subtitle = stringResource(R.string.explore_watchlist_subtitle),
            onClick = onOpenWatchlist,
        )
        ModuleCard(
            icon = Icons.Rounded.Lock,
            title = stringResource(R.string.vault_title),
            subtitle = stringResource(R.string.explore_vault_subtitle),
            onClick = onOpenVault,
        )
    }
}
