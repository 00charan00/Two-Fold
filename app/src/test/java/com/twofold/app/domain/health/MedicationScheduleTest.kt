package com.twofold.app.domain.health

import com.twofold.app.domain.model.MedicationRepeat
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class MedicationScheduleTest {
    private val now = LocalDateTime.of(2026, 6, 10, 12, 0)
    private fun next(start: String, end: String?, repeat: MedicationRepeat, time: String) = MedicationSchedule.next(start, end, repeat, time, now)

    @Test fun dailyRingsTomorrowWhenTodaysTimeHasPassed() {
        assertEquals(LocalDateTime.of(2026, 6, 11, 8, 0), next("2026-06-01", null, MedicationRepeat.DAILY, "08:00"))
        assertEquals(LocalDateTime.of(2026, 6, 10, 20, 0), next("2026-06-01", null, MedicationRepeat.DAILY, "20:00"))
    }

    @Test fun anEndedMedicationNeverRings() {
        assertNull(next("2026-06-01", "2026-06-09", MedicationRepeat.DAILY, "08:00"))
    }

    @Test fun lastDayIsIncluded() {
        assertEquals(LocalDateTime.of(2026, 6, 10, 20, 0), next("2026-06-01", "2026-06-10", MedicationRepeat.DAILY, "20:00"))
        assertNull(next("2026-06-01", "2026-06-10", MedicationRepeat.DAILY, "08:00"))
    }

    @Test fun weeklyRingsOnTheStartWeekday() {
        // 2026-06-07 is a Sunday, so the next one after Wednesday 2026-06-10 is Sunday 2026-06-14.
        assertEquals(LocalDateTime.of(2026, 6, 14, 9, 0), next("2026-06-07", null, MedicationRepeat.WEEKLY, "09:00"))
    }

    @Test fun aOneOffRingsOnlyOnItsDay() {
        assertNull(next("2026-06-01", null, MedicationRepeat.ONCE, "08:00"))
        assertEquals(LocalDateTime.of(2026, 6, 12, 8, 0), next("2026-06-12", null, MedicationRepeat.ONCE, "08:00"))
    }

    @Test fun aMedicationThatHasNotStartedWaitsForItsStart() {
        assertEquals(LocalDateTime.of(2026, 7, 1, 8, 0), next("2026-07-01", null, MedicationRepeat.DAILY, "08:00"))
    }

    @Test fun unreadableDatesGiveNothingAndUnreadableTimeFallsBackTo8() {
        assertNull(next("nope", null, MedicationRepeat.DAILY, "08:00"))
        assertEquals(LocalTime.of(8, 0), MedicationSchedule.parseTime("later"))
        assertEquals(LocalTime.of(21, 30), MedicationSchedule.parseTime("21:30"))
    }
}
