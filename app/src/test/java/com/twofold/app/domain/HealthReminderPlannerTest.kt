package com.twofold.app.domain

import com.twofold.app.domain.model.Medication
import com.twofold.app.domain.model.MedicationRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class HealthReminderPlannerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val on = HealthReminderSettings()

    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
    private fun med(id: String = "m1", time: String = "08:00", start: String = "2026-12-01", end: String? = null, repeat: MedicationRepeat = MedicationRepeat.DAILY) =
        Medication(id = id, name = "Vitamin D", dosage = "1 tablet", time = time, startDate = start, endDate = end, repeat = repeat)

    private fun plan(
        meds: List<Medication> = emptyList(),
        answered: Set<String> = emptySet(),
        last: LocalDate? = null,
        settings: HealthReminderSettings = on,
        now: String,
        shown: Set<String> = emptySet(),
    ) = HealthReminderPlanner.plan(meds, answered, last, settings, at(now), zone, shown)

    @Test
    fun `a dose before its time waits for it`() {
        val p = plan(listOf(med()), now = "2026-12-31T07:00:00")
        assertTrue(p.due.isEmpty())
        assertEquals(at("2026-12-31T08:00:00"), p.nextWakeUp)
    }

    @Test
    fun `a dose rings at its time and only once`() {
        val first = plan(listOf(med()), now = "2026-12-31T08:00:00")
        val notice = first.due.single() as HealthNotice.Dose
        assertEquals("Vitamin D", notice.name)
        val again = plan(listOf(med()), now = "2026-12-31T08:01:00", shown = setOf(notice.key))
        assertTrue(again.due.isEmpty())
        assertEquals(at("2027-01-01T08:00:00"), again.nextWakeUp)
    }

    @Test
    fun `a dose already taken or skipped does not ring`() {
        val answered = setOf(HealthReminderPlanner.answerKey("m1", LocalDate.of(2026, 12, 31)))
        val p = plan(listOf(med()), answered = answered, now = "2026-12-31T08:30:00")
        assertTrue(p.due.isEmpty())
    }

    @Test
    fun `a phone that was off still rings within three hours but not after`() {
        assertEquals(1, plan(listOf(med()), now = "2026-12-31T10:59:00").due.size)
        assertTrue(plan(listOf(med()), now = "2026-12-31T11:00:00").due.isEmpty())
    }

    @Test
    fun `a late-night dose that crosses midnight still rings`() {
        val p = plan(listOf(med(time = "23:30")), now = "2027-01-01T00:10:00")
        assertEquals(1, p.due.size)
    }

    @Test
    fun `finished and not yet started medications never ring`() {
        assertTrue(plan(listOf(med(end = "2026-12-30")), now = "2026-12-31T08:00:00").due.isEmpty())
        assertNull(plan(listOf(med(end = "2026-12-30")), now = "2026-12-31T08:00:00").nextWakeUp)
        val future = plan(listOf(med(start = "2027-01-05")), now = "2026-12-31T08:00:00")
        assertTrue(future.due.isEmpty())
        assertEquals(at("2027-01-05T08:00:00"), future.nextWakeUp)
    }

    @Test
    fun `a weekly medication rings only on its weekday`() {
        // started on Thursday 3 Dec 2026, so Thursday 31 Dec yes, Friday 1 Jan no
        assertEquals(1, plan(listOf(med(start = "2026-12-03", repeat = MedicationRepeat.WEEKLY)), now = "2026-12-31T08:00:00").due.size)
        val friday = plan(listOf(med(start = "2026-12-03", repeat = MedicationRepeat.WEEKLY)), now = "2027-01-01T08:00:00")
        assertTrue(friday.due.isEmpty())
        assertEquals(at("2027-01-07T08:00:00"), friday.nextWakeUp)
    }

    @Test
    fun `the switch turns medication reminders off`() {
        val p = plan(listOf(med()), settings = HealthReminderSettings(medicationEnabled = false), now = "2026-12-31T08:00:00")
        assertTrue(p.due.isEmpty())
        assertNull(p.nextWakeUp)
    }

    @Test
    fun `a weigh-in is due a month after the last weight at nine`() {
        val last = LocalDate.of(2026, 11, 30)
        val before = plan(last = last, now = "2026-12-30T08:00:00")
        assertTrue(before.due.isEmpty())
        assertEquals(at("2026-12-30T09:00:00"), before.nextWakeUp)
        val onTheDay = plan(last = last, now = "2026-12-30T09:00:00")
        assertEquals(1, onTheDay.due.size)
        assertEquals(at("2027-01-06T09:00:00"), onTheDay.nextWakeUp)
    }

    @Test
    fun `an overdue weigh-in repeats weekly, once each`() {
        val last = LocalDate.of(2026, 11, 1) // due 1 Dec; repeats 8, 15, 22, 29 Dec, 5 Jan
        val p = plan(last = last, now = "2026-12-31T10:00:00")
        val notice = p.due.single() as HealthNotice.WeighIn
        assertEquals(LocalDate.of(2026, 12, 29), notice.dueDate)
        assertEquals(at("2027-01-05T09:00:00"), p.nextWakeUp)
        val shown = plan(last = last, now = "2026-12-31T10:00:00", shown = setOf(notice.key))
        assertTrue(shown.due.isEmpty())
    }

    @Test
    fun `someone who never logged a weight is not nagged and the switch works`() {
        assertTrue(plan(last = null, now = "2026-12-31T10:00:00").due.isEmpty())
        val off = plan(last = LocalDate.of(2026, 11, 1), settings = HealthReminderSettings(weightEnabled = false), now = "2026-12-31T10:00:00")
        assertTrue(off.due.isEmpty())
        assertNull(off.nextWakeUp)
    }
}
