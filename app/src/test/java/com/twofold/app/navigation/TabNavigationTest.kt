package com.twofold.app.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class TabNavigationTest {
    private fun action(tab: TopLevelDestination, selected: Boolean, atStart: Boolean) = TabNavigation.actionFor(tab, selected, atStart)

    @Test
    fun aTabThatIsNotSelectedOpensItsDefaultView() {
        TopLevelDestination.entries.forEach { tab ->
            assertEquals(TabAction.OPEN_DEFAULT, action(tab, selected = false, atStart = false))
            assertEquals(TabAction.OPEN_DEFAULT, action(tab, selected = false, atStart = true))
        }
    }

    @Test
    fun tappingHomeAgainAtItsStartScrollsToTheTop() {
        assertEquals(TabAction.SCROLL_HOME_TO_TOP, action(TopLevelDestination.Home, selected = true, atStart = true))
    }

    @Test
    fun tappingATabWhileInsideOneOfItsScreensReturnsToItsStart() {
        TopLevelDestination.entries.forEach { tab ->
            assertEquals(TabAction.POP_TO_START, action(tab, selected = true, atStart = false))
        }
    }

    @Test
    fun plannerAndExploreAtTheirStartDoNothing() {
        assertEquals(TabAction.NOTHING, action(TopLevelDestination.Planner, selected = true, atStart = true))
        assertEquals(TabAction.NOTHING, action(TopLevelDestination.Explore, selected = true, atStart = true))
    }

    @Test
    fun healthAndMoreAtTheirStartShowFresh() {
        assertEquals(TabAction.RESET_SCREEN, action(TopLevelDestination.Health, selected = true, atStart = true))
        assertEquals(TabAction.RESET_SCREEN, action(TopLevelDestination.More, selected = true, atStart = true))
    }
}
