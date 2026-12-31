package com.twofold.app.domain

import com.twofold.app.domain.model.CalendarEvent
import com.twofold.app.domain.model.CalendarInputs
import com.twofold.app.domain.model.CalendarMarkers
import com.twofold.app.domain.model.CalendarOwner
import com.twofold.app.domain.model.CalendarSource
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.HomeCalendarLogic
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.MarkerKind
import com.twofold.app.domain.model.Medication
import com.twofold.app.domain.model.MedicationLog
import com.twofold.app.domain.model.MedicationStatus
import com.twofold.app.domain.model.Owned
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CalendarMarkersTest {
    private val day = LocalDate.of(2026, 6, 10)

    private fun event(source: CalendarSource, owner: CalendarOwner, office: DayKind? = null, dose: MedicationStatus? = null) =
        CalendarEvent(day, source, owner, "x", officeKind = office, dose = dose)

    @Test
    fun officeHomeAndDayOffGetTheirOwnIcons() {
        val kinds = CalendarMarkers.markersFor(
            listOf(
                event(CalendarSource.OFFICE, CalendarOwner.MINE, DayKind.OFFICE),
                event(CalendarSource.OFFICE, CalendarOwner.PARTNER, DayKind.HOME),
                event(CalendarSource.OFFICE, CalendarOwner.MINE, DayKind.OFF),
            ),
        ).map { it.kind }
        assertEquals(listOf(MarkerKind.OFFICE, MarkerKind.HOME, MarkerKind.DAY_OFF), kinds)
    }

    @Test
    fun oneIconPerKindAndPerson_soTwoRemindersDoNotRepeat() {
        val markers = CalendarMarkers.markersFor(
            listOf(
                event(CalendarSource.REMINDER, CalendarOwner.MINE),
                event(CalendarSource.REMINDER, CalendarOwner.MINE),
                event(CalendarSource.REMINDER, CalendarOwner.PARTNER),
                event(CalendarSource.REMINDER, CalendarOwner.SHARED),
            ),
        )
        assertEquals(listOf(CalendarOwner.MINE, CalendarOwner.PARTNER, CalendarOwner.SHARED), markers.map { it.owner })
    }

    @Test
    fun periodComesFirstAndIsNeverSplitByPerson() {
        val markers = CalendarMarkers.markersFor(
            listOf(event(CalendarSource.TRIP, CalendarOwner.SHARED), event(CalendarSource.PERIOD, CalendarOwner.PARTNER)),
        )
        assertEquals(MarkerKind.PERIOD, markers.first().kind)
        assertEquals(CalendarOwner.SHARED, markers.first().owner)
    }

    @Test
    fun aMedicationIconIsTickedOnlyWhenEveryDoseOfThatPersonWasTaken() {
        val allTaken = CalendarMarkers.markersFor(
            listOf(
                event(CalendarSource.MEDICATION, CalendarOwner.MINE, dose = MedicationStatus.TAKEN),
                event(CalendarSource.MEDICATION, CalendarOwner.MINE, dose = MedicationStatus.TAKEN),
            ),
        ).single()
        assertTrue(allTaken.ticked)
        val oneMissing = CalendarMarkers.markersFor(
            listOf(
                event(CalendarSource.MEDICATION, CalendarOwner.MINE, dose = MedicationStatus.TAKEN),
                event(CalendarSource.MEDICATION, CalendarOwner.MINE, dose = null),
            ),
        ).single()
        assertFalse(oneMissing.ticked)
        assertFalse(CalendarMarkers.markersFor(listOf(event(CalendarSource.MEDICATION, CalendarOwner.MINE, dose = MedicationStatus.SKIPPED))).single().ticked)
    }

    @Test
    fun medicationShowsOnEveryDayADoseIsDueWithWhatWasRecorded() {
        val med = Medication(id = "m1", name = "Vitamin", startDate = "2026-06-10")
        val log = MedicationLog(id = "l1", medicationId = "m1", date = "2026-06-10", status = MedicationStatus.TAKEN)
        val inputs = CalendarInputs(
            meUid = "me",
            medications = listOf(Owned("me", med)),
            medicationLogs = listOf(Owned("me", log)),
        )
        val events = HomeCalendarLogic.events(inputs, LocalDate.of(2026, 6, 8), LocalDate.of(2026, 6, 12), ZoneId.of("UTC"))
            .filter { it.source == CalendarSource.MEDICATION }
        assertEquals(listOf(10, 11, 12), events.map { it.date.dayOfMonth })
        assertEquals(listOf(MedicationStatus.TAKEN, null, null), events.map { it.dose })
        assertTrue(events.all { it.owner == CalendarOwner.MINE })
    }

    @Test
    fun aBirthdayBelongsToItsPersonAndOtherSpecialDaysAreShared() {
        fun date(id: String, kind: ImportantDateKind) = ImportantDate(
            id = id, kind = kind, title = id, date = LocalDate.of(1995, 6, 10), yearly = true,
            createdBy = "me", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
        )
        val inputs = CalendarInputs(
            meUid = "me",
            dates = listOf(
                date("birthday_me", ImportantDateKind.BIRTHDAY),
                date("birthday_partner", ImportantDateKind.BIRTHDAY),
                date("custom1", ImportantDateKind.CUSTOM),
            ),
        )
        val events = HomeCalendarLogic.events(inputs, day, day, ZoneId.of("UTC")).associateBy { it.title }
        assertEquals(CalendarOwner.MINE, events.getValue("birthday_me").owner)
        assertEquals(CalendarOwner.PARTNER, events.getValue("birthday_partner").owner)
        assertEquals(CalendarOwner.SHARED, events.getValue("custom1").owner)
        assertEquals(MarkerKind.BIRTHDAY, CalendarMarkers.markersFor(listOf(events.getValue("birthday_me"))).single().kind)
        assertEquals(MarkerKind.SPECIAL, CalendarMarkers.markersFor(listOf(events.getValue("custom1"))).single().kind)
    }
}
