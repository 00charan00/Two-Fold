package com.twofold.app.domain

import com.twofold.app.domain.model.AllowanceValidationError
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveAllowance
import com.twofold.app.domain.model.LeaveAllowanceEdit
import com.twofold.app.domain.model.LeaveAmount
import com.twofold.app.domain.model.LeaveBalance
import com.twofold.app.domain.model.LeaveBalances
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.LeavePart
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.OfficeValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class LeaveAllowanceTest {
    // 2027-03-01 is a Monday; the default pattern is Mon-Fri office, Sat/Sun off.
    private val mon = LocalDate.of(2027, 3, 1)

    // ---- amounts (hundredths of a day) ---------------------------------------------------------------------------------

    @Test
    fun amountsAreShownWithoutTrailingZeros() {
        assertEquals("12", LeaveAmount.format(1200))
        assertEquals("7.5", LeaveAmount.format(750))
        assertEquals("1.25", LeaveAmount.format(125))
        assertEquals("0.05", LeaveAmount.format(5))
        assertEquals("0", LeaveAmount.format(0))
        assertEquals("999.99", LeaveAmount.format(99_999))
        assertEquals("-2", LeaveAmount.format(-200))
        assertEquals("-0.5", LeaveAmount.format(-50))
    }

    @Test
    fun amountsAreReadFromWhatThePersonTypes() {
        assertEquals(1200, LeaveAmount.parse("12"))
        assertEquals(750, LeaveAmount.parse("7.5"))
        assertEquals(750, LeaveAmount.parse("7,5")) // a comma works too
        assertEquals(125, LeaveAmount.parse("1.25"))
        assertEquals(50, LeaveAmount.parse(".5"))
        assertEquals(300, LeaveAmount.parse("  3  "))
        assertEquals(0, LeaveAmount.parse("0"))
        assertEquals(99_999, LeaveAmount.parse("999.99"))
    }

    @Test
    fun badAmountsAreRefused() {
        for (bad in listOf("", "   ", "abc", "1.234", "-1", "1000", "12.", "1..2", "1,2,3", "1e2")) {
            assertNull("\"$bad\" should be refused", LeaveAmount.parse(bad))
        }
    }

    @Test
    fun formatAndParseAgree() {
        for (units in listOf(0, 5, 50, 100, 125, 750, 1200, 99_999)) {
            assertEquals(units, LeaveAmount.parse(LeaveAmount.format(units)))
        }
    }

    // ---- balances -----------------------------------------------------------------------------------------------

    private fun leave(start: LocalDate, end: LocalDate = start, kind: LeaveKind = LeaveKind.ANNUAL, part: LeavePart = LeavePart.FULL, uid: String = "alice") =
        Leave("l-$uid-$start-${part.key}", uid, start, end, kind, "", Instant.EPOCH, Instant.EPOCH, false, part = part)

    private fun allowance(
        uid: String = "alice",
        year: Int = 2027,
        enabled: Set<LeaveKind> = setOf(LeaveKind.ANNUAL, LeaveKind.EARNED),
        annual: Int = 1800,
        earned: List<Int> = List(12) { 0 },
    ) = LeaveAllowance(
        uid, year, enabled, mapOf(LeaveKind.ANNUAL to annual), earned, Instant.EPOCH, false,
    )

    private fun board(
        allowances: List<LeaveAllowance> = emptyList(),
        leaves: List<Leave> = emptyList(),
        holidays: List<Holiday> = emptyList(),
    ) = OfficeBoard(
        "alice", "bob", "Alice", "Bob",
        mapOf("alice" to OfficeLogic.defaultPattern("alice"), "bob" to OfficeLogic.defaultPattern("bob")),
        emptyList(), holidays, leaves, allowances,
    )

    @Test
    fun appliedLeaveReducesTheBalance() {
        val b = board(listOf(allowance()), listOf(leave(mon, mon.plusDays(6)))) // Mon-Sun: five working days
        val annual = b.balancesOf("alice", 2027).single { it.kind == LeaveKind.ANNUAL }
        assertEquals(LeaveBalance(LeaveKind.ANNUAL, 1800, 500), annual)
        assertEquals(1300, annual.left)
        assertFalse(annual.isOver)
    }

    @Test
    fun aHalfDayReducesItByHalf_andAnEditedOrDeletedLeaveGivesTheDaysBack() {
        val withHalf = board(listOf(allowance()), listOf(leave(mon, part = LeavePart.FIRST_HALF)))
        assertEquals(1750, withHalf.balancesOf("alice", 2027).first().left)
        // The balance is worked out from the leave records, so removing the leave restores it.
        assertEquals(1800, board(listOf(allowance())).balancesOf("alice", 2027).first().left)
    }

    @Test
    fun earnedLeaveIsTheSumOfTheMonthsEnteredMinusWhatWasTaken() {
        val earned = List(12) { if (it == 0) 125 else if (it == 1) 125 else 0 } // Jan and Feb: 1.25 each
        val b = board(listOf(allowance(earned = earned)), listOf(leave(mon, kind = LeaveKind.EARNED)))
        val balance = b.balancesOf("alice", 2027).single { it.kind == LeaveKind.EARNED }
        assertEquals(250, balance.allowed)
        assertEquals(100, balance.used)
        assertEquals(150, balance.left)
    }

    @Test
    fun onlyTheKindsTheOfficeHasShowABalance_inTheFixedOrder() {
        val all = allowance(enabled = LeaveAllowance.BALANCE_KINDS.toSet())
        assertEquals(LeaveAllowance.BALANCE_KINDS, board(listOf(all)).balancesOf("alice", 2027).map { it.kind })
        val some = allowance(enabled = setOf(LeaveKind.SICK, LeaveKind.ANNUAL))
        assertEquals(listOf(LeaveKind.ANNUAL, LeaveKind.SICK), board(listOf(some)).balancesOf("alice", 2027).map { it.kind })
    }

    @Test
    fun noAllowanceForTheYearMeansNoBalanceToShow() {
        assertTrue(board(emptyList(), listOf(leave(mon))).balancesOf("alice", 2027).isEmpty())
        assertTrue(board(listOf(allowance(year = 2026)), listOf(leave(mon))).balancesOf("alice", 2027).isEmpty())
        assertTrue(LeaveBalances.of(null, mapOf(LeaveKind.ANNUAL to 100)).isEmpty())
    }

    @Test
    fun goingOverTheBalanceGivesANegativeBalance() {
        val b = board(listOf(allowance(annual = 200)), listOf(leave(mon, mon.plusDays(3)))) // 4 days against 2
        val annual = b.balancesOf("alice", 2027).first()
        assertEquals(-200, annual.left)
        assertTrue(annual.isOver)
    }

    @Test
    fun eachPersonHasTheirOwnBalance_andTheirOwnHolidays() {
        val b = board(
            allowances = listOf(allowance("alice", annual = 1000), allowance("bob", annual = 2000)),
            leaves = listOf(leave(mon, mon.plusDays(1), uid = "alice"), leave(mon, mon.plusDays(1), uid = "bob")),
            holidays = listOf(Holiday("h1", mon, "Holi", "alice", Instant.EPOCH, false)), // Alice's office only
        )
        assertEquals(100, b.balancesOf("alice", 2027).first().used) // Monday is her holiday
        assertEquals(200, b.balancesOf("bob", 2027).first().used)
        assertEquals(900, b.balancesOf("alice", 2027).first().left)
        assertEquals(1800, b.balancesOf("bob", 2027).first().left)
    }

    // ---- Earned months ------------------------------------------------------------------------------------------

    @Test
    fun aMonthCanBeFilledInOnceItsLastDayHasCome() {
        assertFalse(LeaveBalances.canEnterEarned(2027, 3, LocalDate.of(2027, 3, 30)))
        assertTrue(LeaveBalances.canEnterEarned(2027, 3, LocalDate.of(2027, 3, 31)))
        assertTrue(LeaveBalances.canEnterEarned(2027, 3, LocalDate.of(2027, 4, 1)))
        assertFalse(LeaveBalances.canEnterEarned(2027, 12, LocalDate.of(2027, 6, 1)))
        assertTrue(LeaveBalances.canEnterEarned(2026, 12, LocalDate.of(2027, 1, 1)))
        // February in a leap year ends on the 29th.
        assertFalse(LeaveBalances.canEnterEarned(2028, 2, LocalDate.of(2028, 2, 28)))
        assertTrue(LeaveBalances.canEnterEarned(2028, 2, LocalDate.of(2028, 2, 29)))
    }

    // ---- which kinds can be chosen when applying ------------------------------------------------------------------

    @Test
    fun applicableKinds_followTheOfficesSwitches_andCarryForwardToANewYear() {
        assertEquals(listOf(LeaveKind.ANNUAL, LeaveKind.CASUAL, LeaveKind.SICK), board().applicableKinds("alice", 2027))

        val set = allowance(year = 2027, enabled = setOf(LeaveKind.EARNED, LeaveKind.ANNUAL, LeaveKind.BEREAVEMENT))
        val b = board(listOf(set))
        assertEquals(listOf(LeaveKind.ANNUAL, LeaveKind.BEREAVEMENT, LeaveKind.EARNED), b.applicableKinds("alice", 2027))
        // 2028 has no allowance yet, so the switches of the latest earlier year carry forward (the days do not).
        assertEquals(listOf(LeaveKind.ANNUAL, LeaveKind.BEREAVEMENT, LeaveKind.EARNED), b.applicableKinds("alice", 2028))
        assertNull(b.allowanceOf("alice", 2028))
        assertEquals(2027, b.previousAllowance("alice", 2028)?.year)
        assertNull(b.previousAllowance("alice", 2027))
    }

    @Test
    fun aNewYearStartsFromThePreviousSwitchesButWithNoDays() {
        val last = allowance(year = 2027, enabled = setOf(LeaveKind.ANNUAL, LeaveKind.EARNED), annual = 1800, earned = List(12) { 100 })
        val start = LeaveAllowanceEdit.startingPoint(existing = null, previous = last)
        assertEquals(setOf(LeaveKind.ANNUAL, LeaveKind.EARNED), start.enabled)
        assertTrue(start.allowed.isEmpty()) // nothing carries over
        assertEquals(List(12) { 0 }, start.earnedByMonth)
        assertEquals(LeaveAllowance.DEFAULT_ENABLED, LeaveAllowanceEdit.startingPoint(null, null).enabled)
        assertEquals(1800, LeaveAllowanceEdit.startingPoint(last, null).allowed[LeaveKind.ANNUAL]) // an existing year is edited as is
    }

    // ---- warning when a leave would go over ------------------------------------------------------------------------

    @Test
    fun overBalance_isHowFarOverTheLeaveWouldTakeYou() {
        val b = board(listOf(allowance(annual = 200)), listOf(leave(mon, mon.plusDays(1)))) // uses 2 of 2
        assertEquals(0, b.leaveOverBalance("alice", leave(mon.plusDays(7), part = LeavePart.FIRST_HALF).copy(id = "x", kind = LeaveKind.CASUAL), null))
        assertEquals(50, b.leaveOverBalance("alice", leave(mon.plusDays(7), part = LeavePart.FIRST_HALF).copy(id = "x"), null)) // half a day over
        assertEquals(300, b.leaveOverBalance("alice", leave(mon.plusDays(7), mon.plusDays(9)).copy(id = "y"), null))
    }

    @Test
    fun overBalance_ignoresTheLeaveBeingEdited_soEditingDoesNotCountItTwice() {
        val existing = leave(mon, mon.plusDays(1)) // 2 days of 2
        val b = board(listOf(allowance(annual = 200)), listOf(existing))
        assertEquals(0, b.leaveOverBalance("alice", existing.copy(endDate = mon.plusDays(1)), ignoreId = existing.id))
        assertEquals(100, b.leaveOverBalance("alice", existing.copy(endDate = mon.plusDays(2)), ignoreId = existing.id))
    }

    @Test
    fun overBalance_isZeroWhenThereIsNothingToCompareWith() {
        val candidate = leave(mon, mon.plusDays(4)).copy(id = "c")
        assertEquals(0, board().leaveOverBalance("alice", candidate, null)) // no allowance set
        assertEquals(0, board(listOf(allowance(annual = 0))).leaveOverBalance("alice", candidate.copy(kind = LeaveKind.CASUAL), null)) // casual is off
        assertEquals(0, board(listOf(allowance(annual = 0))).leaveOverBalance("alice", candidate.copy(kind = LeaveKind.OTHER), null)) // no balance for "other"
        assertEquals(0, board(listOf(allowance())).leaveOverBalance(null, candidate, null))
    }

    @Test
    fun overBalance_usesTheWorstYearWhenTheLeaveSpansTwo() {
        val b = board(listOf(allowance(year = 2026, annual = 100), allowance(year = 2027, annual = 1000)))
        // Mon 28 Dec 2026 - Fri 1 Jan 2027: four working days in 2026 (Mon-Thu) against 1 allowed, one in 2027 against 10.
        val over = b.leaveOverBalance("alice", leave(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 1)).copy(id = "z"), null)
        assertEquals(300, over)
    }

    // ---- validation ---------------------------------------------------------------------------------------------------

    @Test
    fun allowanceValidation() {
        fun edit(allowed: Map<LeaveKind, Int> = emptyMap(), earned: List<Int> = List(12) { 0 }, enabled: Set<LeaveKind> = setOf(LeaveKind.ANNUAL)) =
            LeaveAllowanceEdit(enabled, allowed, earned)
        assertNull(OfficeValidation.validateAllowance(edit(mapOf(LeaveKind.ANNUAL to LeaveAmount.MAX_UNITS))))
        assertEquals(AllowanceValidationError.NegativeOrTooBig, OfficeValidation.validateAllowance(edit(mapOf(LeaveKind.ANNUAL to -1))))
        assertEquals(AllowanceValidationError.NegativeOrTooBig, OfficeValidation.validateAllowance(edit(mapOf(LeaveKind.SICK to LeaveAmount.MAX_UNITS + 1))))
        assertEquals(AllowanceValidationError.NegativeOrTooBig, OfficeValidation.validateAllowance(edit(earned = List(12) { if (it == 5) -5 else 0 })))
        assertEquals(AllowanceValidationError.WrongMonthCount, OfficeValidation.validateAllowance(edit(earned = List(13) { 0 })))
        assertEquals(AllowanceValidationError.UnknownKind, OfficeValidation.validateAllowance(edit(enabled = setOf(LeaveKind.OTHER))))
        assertEquals(AllowanceValidationError.UnknownKind, OfficeValidation.validateAllowance(edit(allowed = mapOf(LeaveKind.OTHER to 100))))
    }

    @Test
    fun allowanceId_matchesTheSecurityRules() {
        // Mirrors `allowanceId == d.uid + '_' + string(d.year)` in firestore.rules.
        assertEquals("abc_2027", LeaveAllowance.id("abc", 2027))
    }
}
