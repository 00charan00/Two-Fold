package com.twofold.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkerLayoutTest {
    @Test
    fun aBusyDayShowsEveryIconUpToTheLimit() {
        // Month cell: 3 per row, 6 rows = 18 icons.
        for (total in listOf(1, 6, 7, 9, 12, 18)) {
            assertEquals("total $total", MarkerLayoutPlan(shown = total, hidden = 0), planMarkerLayout(total, perRow = 3, maxRows = 6))
        }
    }

    @Test
    fun beyondTheLimitTheLastSlotBecomesAPlusN() {
        assertEquals(MarkerLayoutPlan(shown = 17, hidden = 3), planMarkerLayout(20, perRow = 3, maxRows = 6))
    }

    @Test
    fun theWeekStripHoldsTwelveIcons() {
        assertEquals(MarkerLayoutPlan(shown = 12, hidden = 0), planMarkerLayout(12, perRow = 2, maxRows = 6))
        assertEquals(MarkerLayoutPlan(shown = 11, hidden = 2), planMarkerLayout(13, perRow = 2, maxRows = 6))
    }
}
