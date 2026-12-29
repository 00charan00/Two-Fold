package com.twofold.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.twofold.app.R
import com.twofold.app.domain.model.SessionState
import com.twofold.app.feature.more.MoreScreen
import com.twofold.app.ui.components.SyncStatusBar
import com.twofold.app.ui.components.UnderConstructionScreen

/** App shell for a fully paired couple: bottom navigation + the top-level NavHost. */
@Composable
fun TwoFoldApp(
    session: SessionState.Paired,
    onSignOut: () -> Unit,
    shellViewModel: ShellViewModel = hiltViewModel(key = session.me.uid),
) {
    val syncStatus by shellViewModel.status.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val label = stringResource(destination.labelRes)
                    NavigationBarItem(
                        selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            SyncStatusBar(status = syncStatus, onDismissFailure = shellViewModel::dismissSyncFailure)
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.Home.route,
            modifier = Modifier.weight(1f),
        ) {
            // Screens are replaced by real feature screens in later phases.
            composable(TopLevelDestination.Home.route) {
                UnderConstructionScreen(stringResource(R.string.nav_home))
            }
            composable(TopLevelDestination.Planner.route) {
                UnderConstructionScreen(stringResource(R.string.nav_planner))
            }
            composable(TopLevelDestination.Explore.route) {
                UnderConstructionScreen(stringResource(R.string.nav_explore))
            }
            composable(TopLevelDestination.Watchlist.route) {
                UnderConstructionScreen(stringResource(R.string.nav_watchlist))
            }
            composable(TopLevelDestination.More.route) {
                MoreScreen(session = session, onSignOut = onSignOut)
            }
        }
        }
    }
}
