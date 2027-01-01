package com.twofold.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import com.twofold.app.R
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.twofold.app.domain.model.SessionState
import com.twofold.app.feature.bucket.BucketEditScreen
import com.twofold.app.feature.bucket.BucketEditViewModel
import com.twofold.app.feature.bucket.BucketScreen
import com.twofold.app.feature.explore.ExploreScreen
import com.twofold.app.feature.health.HealthScreen
import com.twofold.app.feature.home.HomeCalendarScreen
import com.twofold.app.feature.home.HomeNavigation
import com.twofold.app.feature.home.HomeScreen
import com.twofold.app.feature.more.MoreScreen
import com.twofold.app.feature.office.HolidaysScreen
import com.twofold.app.feature.office.LeaveScreen
import com.twofold.app.feature.office.OfficeScreen
import com.twofold.app.feature.office.PatternScreen
import com.twofold.app.feature.places.PlaceEditScreen
import com.twofold.app.feature.places.PlaceEditViewModel
import com.twofold.app.feature.places.PlacesScreen
import com.twofold.app.feature.watch.WatchEditScreen
import com.twofold.app.feature.vault.VaultScreen
import com.twofold.app.feature.watch.WatchEditViewModel
import com.twofold.app.feature.watch.WatchlistScreen
import com.twofold.app.feature.planner.PlannerScreen
import com.twofold.app.feature.reminders.ReminderEditScreen
import com.twofold.app.feature.reminders.ReminderEditViewModel
import com.twofold.app.feature.reminders.RemindersScreen
import com.twofold.app.feature.subscriptions.SubscriptionEditScreen
import com.twofold.app.feature.subscriptions.SubscriptionEditViewModel
import com.twofold.app.feature.subscriptions.SubscriptionsScreen
import com.twofold.app.feature.trips.BudgetScreen
import com.twofold.app.feature.trips.BudgetViewModel
import com.twofold.app.feature.trips.ExpenseEditScreen
import com.twofold.app.feature.trips.ExpenseEditViewModel
import com.twofold.app.feature.trips.ItineraryEditScreen
import com.twofold.app.feature.trips.ItineraryEditViewModel
import com.twofold.app.feature.trips.PackingScreen
import com.twofold.app.feature.trips.PackingViewModel
import com.twofold.app.feature.trips.TemplateEditScreen
import com.twofold.app.feature.trips.TemplateEditViewModel
import com.twofold.app.feature.trips.TripDetailScreen
import com.twofold.app.feature.trips.TripDetailViewModel
import com.twofold.app.feature.trips.TripEditScreen
import com.twofold.app.feature.trips.TripEditViewModel
import com.twofold.app.feature.trips.TripsScreen
import com.twofold.app.ui.components.SyncIndicatorStrip

/** Routes inside the Planner tab (a nested graph whose route is [TopLevelDestination.Planner]). */
private object PlannerRoutes {
    const val HUB = "planner/hub"
    const val BUCKET = "planner/bucket"
    const val BUCKET_EDIT = "planner/bucket/edit?${BucketEditViewModel.ARG_ITEM_ID}={${BucketEditViewModel.ARG_ITEM_ID}}"
    const val TRIPS = "planner/trips"
    const val TRIP_EDIT = "planner/trips/edit?${TripEditViewModel.ARG_TRIP_ID}={${TripEditViewModel.ARG_TRIP_ID}}"
    const val TRIP_DETAIL = "planner/trip/{${TripDetailViewModel.ARG_TRIP_ID}}"
    const val BUDGET = "planner/trip/{${BudgetViewModel.ARG_TRIP_ID}}/budget"
    const val EXPENSE_EDIT =
        "planner/trip/{${ExpenseEditViewModel.ARG_TRIP_ID}}/expense" +
            "?${ExpenseEditViewModel.ARG_EXPENSE_ID}={${ExpenseEditViewModel.ARG_EXPENSE_ID}}"
    const val PACKING = "planner/trip/{${PackingViewModel.ARG_TRIP_ID}}/packing"
    const val TEMPLATE_EDIT = "planner/template/{${TemplateEditViewModel.ARG_TEMPLATE_ID}}"
    const val ITINERARY_EDIT =
        "planner/trip/{${ItineraryEditViewModel.ARG_TRIP_ID}}/plan" +
            "?${ItineraryEditViewModel.ARG_ITEM_ID}={${ItineraryEditViewModel.ARG_ITEM_ID}}" +
            "&${ItineraryEditViewModel.ARG_DATE}={${ItineraryEditViewModel.ARG_DATE}}"
    const val OFFICE = "planner/office"
    const val OFFICE_PATTERN = "planner/office/week"
    const val OFFICE_HOLIDAYS = "planner/office/holidays"
    const val OFFICE_LEAVE = "planner/office/leave"
    const val SUBSCRIPTIONS = "planner/subscriptions"
    const val SUBSCRIPTION_EDIT =
        "planner/subscriptions/edit?${SubscriptionEditViewModel.ARG_SUBSCRIPTION_ID}={${SubscriptionEditViewModel.ARG_SUBSCRIPTION_ID}}"
    const val REMINDERS = "planner/reminders"
    const val REMINDER_EDIT = "planner/reminders/edit?${ReminderEditViewModel.ARG_REMINDER_ID}={${ReminderEditViewModel.ARG_REMINDER_ID}}"

    fun bucketEdit(id: String?): String =
        if (id == null) "planner/bucket/edit" else "planner/bucket/edit?${BucketEditViewModel.ARG_ITEM_ID}=$id"

    fun tripDetail(id: String): String = "planner/trip/$id"

    fun subscriptionEdit(id: String?): String =
        if (id == null) {
            "planner/subscriptions/edit"
        } else {
            "planner/subscriptions/edit?${SubscriptionEditViewModel.ARG_SUBSCRIPTION_ID}=$id"
        }

    fun packing(tripId: String): String = "planner/trip/$tripId/packing"

    fun templateEdit(templateId: String): String = "planner/template/$templateId"

    fun budget(tripId: String): String = "planner/trip/$tripId/budget"

    fun expenseNew(tripId: String): String = "planner/trip/$tripId/expense"

    fun expenseEdit(tripId: String, expenseId: String): String =
        "planner/trip/$tripId/expense?${ExpenseEditViewModel.ARG_EXPENSE_ID}=$expenseId"

    /** A new plan on [date] of the trip. */
    fun itineraryNew(tripId: String, date: String): String = "planner/trip/$tripId/plan?${ItineraryEditViewModel.ARG_DATE}=$date"

    fun itineraryEdit(tripId: String, itemId: String): String =
        "planner/trip/$tripId/plan?${ItineraryEditViewModel.ARG_ITEM_ID}=$itemId"

    fun tripEdit(id: String?): String =
        if (id == null) "planner/trips/edit" else "planner/trips/edit?${TripEditViewModel.ARG_TRIP_ID}=$id"

    fun reminderEdit(id: String?): String =
        if (id == null) "planner/reminders/edit" else "planner/reminders/edit?${ReminderEditViewModel.ARG_REMINDER_ID}=$id"
}

/** The full-screen Home calendar; a plain route of the top-level graph, opened from the card on Home. */
private const val CALENDAR_ROUTE = "home/calendar"
private const val DATES_ROUTE = "home/dates"

/**
 * Routes inside the Explore tab (a nested graph whose route is [TopLevelDestination.Explore]): a hub with a card for Places
 * and one for the Watchlist, and each module's own screens below it.
 */
private object ExploreRoutes {
    const val HUB = "explore/hub"
    const val PLACES = "explore/places"
    const val VAULT = "explore/vault"
    const val PLACE_EDIT = "explore/place?${PlaceEditViewModel.ARG_PLACE_ID}={${PlaceEditViewModel.ARG_PLACE_ID}}"
    const val WATCHLIST = "explore/watchlist"
    const val WATCH_EDIT = "explore/watchlist/item?${WatchEditViewModel.ARG_ITEM_ID}={${WatchEditViewModel.ARG_ITEM_ID}}"

    fun placeEdit(id: String?): String =
        if (id == null) "explore/place" else "explore/place?${PlaceEditViewModel.ARG_PLACE_ID}=$id"

    fun watchEdit(id: String?): String =
        if (id == null) "explore/watchlist/item" else "explore/watchlist/item?${WatchEditViewModel.ARG_ITEM_ID}=$id"
}

/** The screen a tab opens on: Planner and Explore have a start page inside their own graph. */
private fun TopLevelDestination.startRoute(): String = when (this) {
    TopLevelDestination.Planner -> PlannerRoutes.HUB
    TopLevelDestination.Explore -> ExploreRoutes.HUB
    else -> route
}

/** App shell for a fully paired couple: sync status, bottom navigation and the top-level NavHost. */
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
    // Counts taps on the Home tab that should scroll Home back to the top.
    var homeScrollToTop by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }

    val snackbarHost = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(shellViewModel) {
        shellViewModel.deleteNotices.collect { notice ->
            snackbarHost.showSnackbar(
                resources.getString(
                    if (notice.alreadyAsked) R.string.delete_notice_already else R.string.delete_notice_asked,
                    notice.title,
                ),
            )
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val label = stringResource(destination.labelRes)
                    // The Home calendar and special-days screens belong to Home, so Home stays highlighted there.
                    val isSelected = currentDestination?.hierarchy?.any { it.route == destination.route } == true ||
                        (destination == TopLevelDestination.Home &&
                            (currentDestination?.route == CALENDAR_ROUTE || currentDestination?.route == DATES_ROUTE))
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = {
                            val startRoute = destination.startRoute()
                            val action = TabNavigation.actionFor(
                                tab = destination,
                                isSelected = isSelected,
                                atStartView = currentDestination?.route == startRoute,
                            )
                            when (action) {
                                // Every tab opens its default view: nothing that was open there before is brought back.
                                TabAction.OPEN_DEFAULT -> navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = false }
                                    launchSingleTop = true
                                    restoreState = false
                                }
                                TabAction.SCROLL_HOME_TO_TOP -> homeScrollToTop++
                                TabAction.POP_TO_START -> {
                                    navController.popBackStack(startRoute, inclusive = false)
                                    if (destination == TopLevelDestination.Home) homeScrollToTop++
                                }
                                TabAction.RESET_SCREEN -> navController.navigate(destination.route) {
                                    popUpTo(destination.route) { inclusive = true }
                                    launchSingleTop = true
                                }
                                TabAction.NOTHING -> Unit
                            }
                        },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        // Tab names are short and the bar is narrow: cap the text size so they never break mid-word.
                        label = {
                            com.twofold.app.ui.components.CappedFontScale {
                                Text(label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            // The sync state is a small indicator at the top right of every screen (tap it for the details).
            SyncIndicatorStrip(status = syncStatus, onDismissFailure = shellViewModel::dismissSyncFailure)
            NavHost(
                navController = navController,
                startDestination = TopLevelDestination.Home.route,
                modifier = Modifier.weight(1f),
            ) {
                composable(TopLevelDestination.Home.route) {
                    HomeScreen(
                        scrollToTopSignal = homeScrollToTop,
                        navigation = HomeNavigation(
                            onOpenReminders = { navController.navigate(PlannerRoutes.REMINDERS) },
                            onOpenTrips = { navController.navigate(PlannerRoutes.TRIPS) },
                            onOpenBucket = { navController.navigate(PlannerRoutes.BUCKET) },
                            onOpenOffice = { navController.navigate(PlannerRoutes.OFFICE) },
                            onOpenWatchlist = { navController.navigate(ExploreRoutes.WATCHLIST) },
                            onOpenSubscriptions = { navController.navigate(PlannerRoutes.SUBSCRIPTIONS) },
                            onOpenCalendar = { navController.navigate(CALENDAR_ROUTE) },
                            onOpenDates = { navController.navigate(DATES_ROUTE) },
                    onAddReminder = { navController.navigate(PlannerRoutes.reminderEdit(null)) },
                    onAddPlace = { navController.navigate(ExploreRoutes.placeEdit(null)) },
                    onOpenHealth = {
                        navController.navigate(TopLevelDestination.Health.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = false }
                            launchSingleTop = true
                            restoreState = false
                        }
                    },
                        ),
                    )
                }
                composable(DATES_ROUTE) {
                    com.twofold.app.feature.dates.ImportantDatesScreen(onBack = { navController.popBackStack() })
                }
                composable(CALENDAR_ROUTE) {
                    HomeCalendarScreen(onBack = { navController.popBackStack() })
                }
                navigation(route = TopLevelDestination.Planner.route, startDestination = PlannerRoutes.HUB) {
                    composable(PlannerRoutes.HUB) {
                        PlannerScreen(
                            onOpenReminders = { navController.navigate(PlannerRoutes.REMINDERS) },
                            onOpenBucket = { navController.navigate(PlannerRoutes.BUCKET) },
                            onOpenTravel = { navController.navigate(PlannerRoutes.TRIPS) },
                            onOpenOffice = { navController.navigate(PlannerRoutes.OFFICE) },
                            onOpenSubscriptions = { navController.navigate(PlannerRoutes.SUBSCRIPTIONS) },
                        )
                    }
                    composable(PlannerRoutes.SUBSCRIPTIONS) {
                        SubscriptionsScreen(
                            onBack = { navController.popBackStack() },
                            onAdd = { navController.navigate(PlannerRoutes.subscriptionEdit(null)) },
                            onOpen = { id -> navController.navigate(PlannerRoutes.subscriptionEdit(id)) },
                        )
                    }
                    composable(
                        route = PlannerRoutes.SUBSCRIPTION_EDIT,
                        arguments = listOf(
                            navArgument(SubscriptionEditViewModel.ARG_SUBSCRIPTION_ID) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        SubscriptionEditScreen(onClose = { navController.popBackStack() })
                    }
                    composable(PlannerRoutes.OFFICE) {
                        OfficeScreen(
                            onBack = { navController.popBackStack() },
                            onOpenPattern = { navController.navigate(PlannerRoutes.OFFICE_PATTERN) },
                            onOpenHolidays = { navController.navigate(PlannerRoutes.OFFICE_HOLIDAYS) },
                            onOpenLeave = { navController.navigate(PlannerRoutes.OFFICE_LEAVE) },
                        )
                    }
                    composable(PlannerRoutes.OFFICE_PATTERN) {
                        PatternScreen(onClose = { navController.popBackStack() })
                    }
                    composable(PlannerRoutes.OFFICE_HOLIDAYS) {
                        HolidaysScreen(onBack = { navController.popBackStack() })
                    }
                    composable(PlannerRoutes.OFFICE_LEAVE) {
                        LeaveScreen(onBack = { navController.popBackStack() })
                    }
                    composable(PlannerRoutes.TRIPS) {
                        TripsScreen(
                            onBack = { navController.popBackStack() },
                            onAdd = { navController.navigate(PlannerRoutes.tripEdit(null)) },
                            onOpen = { id -> navController.navigate(PlannerRoutes.tripDetail(id)) },
                        )
                    }
                    composable(
                        route = PlannerRoutes.TRIP_DETAIL,
                        arguments = listOf(navArgument(TripDetailViewModel.ARG_TRIP_ID) { type = NavType.StringType }),
                    ) {
                        TripDetailScreen(
                            onBack = { navController.popBackStack() },
                            onEditTrip = { id -> navController.navigate(PlannerRoutes.tripEdit(id)) },
                            onAddItem = { tripId, date -> navController.navigate(PlannerRoutes.itineraryNew(tripId, date.toString())) },
                            onOpenItem = { tripId, itemId -> navController.navigate(PlannerRoutes.itineraryEdit(tripId, itemId)) },
                            onOpenPacking = { tripId -> navController.navigate(PlannerRoutes.packing(tripId)) },
                            onOpenBudget = { tripId -> navController.navigate(PlannerRoutes.budget(tripId)) },
                        )
                    }
                    composable(
                        route = PlannerRoutes.BUDGET,
                        arguments = listOf(navArgument(BudgetViewModel.ARG_TRIP_ID) { type = NavType.StringType }),
                    ) { entry ->
                        val tripId = entry.arguments?.getString(BudgetViewModel.ARG_TRIP_ID).orEmpty()
                        BudgetScreen(
                            onBack = { navController.popBackStack() },
                            onAddExpense = { navController.navigate(PlannerRoutes.expenseNew(tripId)) },
                            onOpenExpense = { id -> navController.navigate(PlannerRoutes.expenseEdit(tripId, id)) },
                        )
                    }
                    composable(
                        route = PlannerRoutes.EXPENSE_EDIT,
                        arguments = listOf(
                            navArgument(ExpenseEditViewModel.ARG_TRIP_ID) { type = NavType.StringType },
                            navArgument(ExpenseEditViewModel.ARG_EXPENSE_ID) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        ExpenseEditScreen(onClose = { navController.popBackStack() })
                    }
                    composable(
                        route = PlannerRoutes.PACKING,
                        arguments = listOf(navArgument(PackingViewModel.ARG_TRIP_ID) { type = NavType.StringType }),
                    ) {
                        PackingScreen(
                            onBack = { navController.popBackStack() },
                            onEditTemplate = { id -> navController.navigate(PlannerRoutes.templateEdit(id)) },
                        )
                    }
                    composable(
                        route = PlannerRoutes.TEMPLATE_EDIT,
                        arguments = listOf(navArgument(TemplateEditViewModel.ARG_TEMPLATE_ID) { type = NavType.StringType }),
                    ) {
                        TemplateEditScreen(onClose = { navController.popBackStack() })
                    }
                    composable(
                        route = PlannerRoutes.ITINERARY_EDIT,
                        arguments = listOf(
                            navArgument(ItineraryEditViewModel.ARG_TRIP_ID) { type = NavType.StringType },
                            navArgument(ItineraryEditViewModel.ARG_ITEM_ID) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument(ItineraryEditViewModel.ARG_DATE) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        ItineraryEditScreen(onClose = { navController.popBackStack() })
                    }
                    composable(
                        route = PlannerRoutes.TRIP_EDIT,
                        arguments = listOf(
                            navArgument(TripEditViewModel.ARG_TRIP_ID) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        TripEditScreen(onClose = { navController.popBackStack() })
                    }
                    composable(PlannerRoutes.BUCKET) {
                        BucketScreen(
                            onBack = { navController.popBackStack() },
                            onAdd = { navController.navigate(PlannerRoutes.bucketEdit(null)) },
                            onEdit = { id -> navController.navigate(PlannerRoutes.bucketEdit(id)) },
                        )
                    }
                    composable(
                        route = PlannerRoutes.BUCKET_EDIT,
                        arguments = listOf(
                            navArgument(BucketEditViewModel.ARG_ITEM_ID) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        BucketEditScreen(onClose = { navController.popBackStack() })
                    }
                    composable(PlannerRoutes.REMINDERS) {
                        RemindersScreen(
                            onBack = { navController.popBackStack() },
                            onAdd = { navController.navigate(PlannerRoutes.reminderEdit(null)) },
                            onEdit = { id -> navController.navigate(PlannerRoutes.reminderEdit(id)) },
                        )
                    }
                    composable(
                        route = PlannerRoutes.REMINDER_EDIT,
                        arguments = listOf(
                            navArgument(ReminderEditViewModel.ARG_REMINDER_ID) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        ReminderEditScreen(onClose = { navController.popBackStack() })
                    }
                }
                navigation(route = TopLevelDestination.Explore.route, startDestination = ExploreRoutes.HUB) {
                    composable(ExploreRoutes.HUB) {
                        ExploreScreen(
                            onOpenPlaces = { navController.navigate(ExploreRoutes.PLACES) },
                            onOpenWatchlist = { navController.navigate(ExploreRoutes.WATCHLIST) },
                            onOpenVault = { navController.navigate(ExploreRoutes.VAULT) },
                        )
                    }
                    composable(ExploreRoutes.VAULT) {
                        VaultScreen(onBack = { navController.popBackStack() })
                    }
                    composable(ExploreRoutes.PLACES) {
                        PlacesScreen(
                            onBack = { navController.popBackStack() },
                            onAdd = { navController.navigate(ExploreRoutes.placeEdit(null)) },
                            onEdit = { id -> navController.navigate(ExploreRoutes.placeEdit(id)) },
                        )
                    }
                    composable(
                        route = ExploreRoutes.PLACE_EDIT,
                        arguments = listOf(
                            navArgument(PlaceEditViewModel.ARG_PLACE_ID) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        PlaceEditScreen(onClose = { navController.popBackStack() })
                    }
                    composable(ExploreRoutes.WATCHLIST) {
                        WatchlistScreen(
                            onBack = { navController.popBackStack() },
                            onAdd = { navController.navigate(ExploreRoutes.watchEdit(null)) },
                            onEdit = { id -> navController.navigate(ExploreRoutes.watchEdit(id)) },
                        )
                    }
                    composable(
                        route = ExploreRoutes.WATCH_EDIT,
                        arguments = listOf(
                            navArgument(WatchEditViewModel.ARG_ITEM_ID) {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        WatchEditScreen(onClose = { navController.popBackStack() })
                    }
                }
                composable(TopLevelDestination.Health.route) {
                    HealthScreen()
                }
                composable(TopLevelDestination.More.route) {
                    MoreScreen(session = session, onSignOut = onSignOut)
                }
            }
        }
    }
}
