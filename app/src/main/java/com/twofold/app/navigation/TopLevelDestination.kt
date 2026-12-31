package com.twofold.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.ui.graphics.vector.ImageVector
import com.twofold.app.R

/**
 * The five bottom-navigation destinations.
 *
 * Module placement: Planner = Reminders, Bucket List, Travel, Office Schedule, Subscriptions;
 * Explore = a hub with Places and the Watchlist; Health = period, weight and medication (being built);
 * More = settings, account, backup.
 */
enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Home("home", R.string.nav_home, Icons.Rounded.Favorite),
    Planner("planner", R.string.nav_planner, Icons.Rounded.EditCalendar),
    Explore("explore", R.string.nav_explore, Icons.Rounded.Explore),
    Health("health", R.string.nav_health, Icons.Rounded.HealthAndSafety),
    More("more", R.string.nav_more, Icons.Rounded.MoreHoriz),
}
