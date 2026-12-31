package com.twofold.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.ui.graphics.vector.ImageVector
import com.twofold.app.R

/**
 * The five bottom-navigation destinations.
 *
 * Module placement: Planner = Reminders, Bucket List, Travel, Office Schedule;
 * Explore = Places; Watchlist = Movies & TV; More = Subscriptions, settings, account, backup.
 */
enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Home("home", R.string.nav_home, Icons.Rounded.Favorite),
    Planner("planner", R.string.nav_planner, Icons.Rounded.EditCalendar),
    Explore("explore", R.string.nav_explore, Icons.Rounded.Explore),
    Watchlist("watchlist", R.string.nav_watchlist, Icons.Rounded.Movie),
    More("more", R.string.nav_more, Icons.Rounded.MoreHoriz),
}
