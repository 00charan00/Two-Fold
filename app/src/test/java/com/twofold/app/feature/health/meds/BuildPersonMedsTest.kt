package com.twofold.app.feature.health.meds

import com.twofold.app.domain.health.MedicationSchedule
import com.twofold.app.domain.model.Medication
import com.twofold.app.domain.model.MedicationLog
import com.twofold.app.domain.model.MedicationRepeat
import com.twofold.app.domain.model.MedicationStatus
import com.twofold.app.domain.model.Owned
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BuildPersonMedsTest {
    private val today = LocalDate.of(2026, 12, 31) // a Thursday

    private fun med(id: String, name: String, time: String = "08:00", start: String = "2026-12-01", end: String? = null, repeat: MedicationRepeat = MedicationRepeat.DAILY) =
        Medication(id = id, name = name, time = time, startDate = start, endDate = end, repeat = repeat)

    @Test
    fun `due on the right days`() {
        assertTrue(MedicationSchedule.isDueOn("2026-12-01", null, MedicationRepeat.DAILY, today))
        assertFalse(MedicationSchedule.isDueOn("2027-01-01", null, MedicationRepeat.DAILY, today))
        assertFalse(MedicationSchedule.isDueOn("2026-12-01", "2026-12-30", MedicationRepeat.DAILY, today))
        assertTrue(MedicationSchedule.isDueOn("2026-12-01", "2026-12-31", MedicationRepeat.DAILY, today))
        // 2026-12-03 is a Thursday, so a weekly medication started then is due on Thursday 31 Dec but not on Friday 1 Jan.
        assertTrue(MedicationSchedule.isDueOn("2026-12-03", null, MedicationRepeat.WEEKLY, today))
        assertFalse(MedicationSchedule.isDueOn("2026-12-03", null, MedicationRepeat.WEEKLY, today.plusDays(1)))
        assertTrue(MedicationSchedule.isDueOn("2026-12-31", null, MedicationRepeat.ONCE, today))
        assertFalse(MedicationSchedule.isDueOn("2026-12-30", null, MedicationRepeat.ONCE, today))
        assertFalse(MedicationSchedule.isDueOn("not a date", null, MedicationRepeat.DAILY, today))
    }

    @Test
    fun `only the person's own medications and logs are used`() {
        val result = buildPersonMeds(
            "me", "Me", true,
            medications = listOf(Owned("me", med("a", "Vitamin D")), Owned("you", med("b", "Iron"))),
            logs = listOf(
                Owned("me", MedicationLog("a_2026-12-31", "a", "2026-12-31", MedicationStatus.TAKEN, "08:05")),
                Owned("you", MedicationLog("b_2026-12-31", "b", "2026-12-31", MedicationStatus.SKIPPED, "")),
            ),
            today = today,
        )
        assertEquals(listOf("a"), result.items.map { it.medication.id })
        assertEquals(MedicationStatus.TAKEN, result.items.single().today?.status)
    }

    @Test
    fun `yesterday's answer is not today's`() {
        val result = buildPersonMeds(
            "me", "Me", true,
            listOf(Owned("me", med("a", "Vitamin D"))),
            listOf(Owned("me", MedicationLog("a_2026-12-30", "a", "2026-12-30", MedicationStatus.TAKEN, "08:00"))),
            today,
        )
        assertNull(result.items.single().today)
        assertTrue(result.items.single().dueToday)
    }

    @Test
    fun `due today first then other active then finished, by time`() {
        val result = buildPersonMeds(
            "me", "Me", true,
            listOf(
                Owned("me", med("late", "Evening", time = "21:00")),
                Owned("me", med("early", "Morning", time = "07:30")),
                Owned("me", med("done", "Old", end = "2026-12-20")),
                Owned("me", med("weekly", "Weekly", start = "2026-12-01", repeat = MedicationRepeat.WEEKLY)), // Tuesdays: not today
            ),
            emptyList(), today,
        )
        assertEquals(listOf("early", "late", "weekly", "done"), result.items.map { it.medication.id })
        assertTrue(result.items.first { it.medication.id == "weekly" }.active)
        assertFalse(result.items.first { it.medication.id == "done" }.active)
    }

    @Test
    fun `a one-off in the past is finished`() {
        val result = buildPersonMeds("me", "Me", true, listOf(Owned("me", med("x", "Once", start = "2026-12-01", repeat = MedicationRepeat.ONCE))), emptyList(), today)
        assertFalse(result.items.single().active)
        assertFalse(result.items.single().dueToday)
    }
}
