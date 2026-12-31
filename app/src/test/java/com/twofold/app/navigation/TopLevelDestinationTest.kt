package com.twofold.app.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TopLevelDestinationTest {
    @Test fun theBottomBarIsHomePlannerExploreHealthMore() {
        assertEquals(
            listOf("home", "planner", "explore", "health", "more"),
            TopLevelDestination.entries.map { it.route },
        )
    }

    @Test fun theWatchlistIsNoLongerATab() {
        assertFalse(TopLevelDestination.entries.any { it.route == "watchlist" })
    }

    @Test fun everyTabHasItsOwnRouteAndLabel() {
        assertEquals(5, TopLevelDestination.entries.map { it.route }.toSet().size)
        assertEquals(5, TopLevelDestination.entries.map { it.labelRes }.toSet().size)
    }
}
