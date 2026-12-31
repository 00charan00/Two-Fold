package com.twofold.app.data.cycle

import com.twofold.app.data.local.MedicationEntity
import com.twofold.app.data.local.MedicationLogEntity
import com.twofold.app.data.local.PeriodEntity
import com.twofold.app.domain.model.MedicationRepeat
import com.twofold.app.domain.model.MedicationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleMappingTest {
    private fun period(daily: String = "", end: String? = "2027-03-05") = PeriodEntity(
        "p", "c", "alice", "2027-03-01", end, "MEDIUM", false, "", daily, 1, 1, false,
    )

    @Test fun dailyFlowTextIsSortedAndRoundTrips() {
        val map = mapOf("2027-03-02" to "HEAVY", "2027-03-01" to "LIGHT")
        val text = DailyFlowCodec.encode(map)
        assertEquals("2027-03-01=LIGHT;2027-03-02=HEAVY", text)
        assertEquals(map, DailyFlowCodec.decode(text))
        assertEquals("", DailyFlowCodec.encode(emptyMap()))
        assertTrue(DailyFlowCodec.decode("").isEmpty())
    }

    @Test fun unreadableDailyFlowPairsAreDroppedNotFatal() {
        val decoded = DailyFlowCodec.decode("garbage;2027-03-01=LIGHT;2027-13-01=HEAVY;2027-03-02=TORRENT;=HEAVY;2027-03-03=NONE")
        assertEquals(mapOf("2027-03-01" to "LIGHT", "2027-03-03" to "NONE"), decoded)
    }

    @Test fun periodChangesListOnlyWhatDiffers() {
        val old = period()
        assertTrue(periodChanges(old, old).isEmpty())
        assertEquals(mapOf(CycleFields.END to "2027-03-06"), periodChanges(old, old.copy(end = "2027-03-06")))
        // ending a period that was open, and re-opening one, are both real changes (a null is sent explicitly)
        assertEquals(mapOf(CycleFields.END to null), periodChanges(old, old.copy(end = null)))
        assertEquals(
            mapOf(CycleFields.DAILY_FLOW to mapOf("2027-03-01" to "HEAVY")),
            periodChanges(old, old.copy(dailyFlow = "2027-03-01=HEAVY")),
        )
        assertEquals(mapOf(CycleFields.NOTES to "cramps"), periodChanges(old, old.copy(notes = "cramps")))
    }

    @Test fun theCreateMapHasExactlyTheFieldsTheRulesAllow() {
        val allowed = setOf("ownerUid", "start", "end", "flow", "spotting", "notes", "dailyFlow", "createdAt", "updatedAt")
        assertEquals(allowed, period().toFirestoreCreate().keys)
        val med = MedicationEntity("m", "c", "alice", "Iron", "", "08:00", "2027-03-01", null, "DAILY", "", 1, 1, false)
        assertEquals(
            setOf("ownerUid", "name", "dosage", "time", "startDate", "endDate", "repeat", "notes", "createdAt", "updatedAt"),
            med.toFirestoreCreate().keys,
        )
        val log = MedicationLogEntity("m_2027-03-01", "c", "alice", "m", "2027-03-01", "TAKEN", "", 1, 1, false)
        assertEquals(setOf("ownerUid", "medicationId", "date", "status", "time", "createdAt", "updatedAt"), log.toFirestoreCreate().keys)
        assertNull(med.toFirestoreCreate()["endDate"])
    }

    @Test fun medicationAndLogRowsWithUnknownValuesAreSkippedNotCrashed() {
        val med = MedicationEntity("m", "c", "alice", "Iron", "", "08:00", "2027-03-01", null, "HOURLY", "", 1, 1, false)
        assertNull(med.toDomain())
        assertEquals(MedicationRepeat.WEEKLY, med.copy(repeat = "WEEKLY").toDomain()!!.repeat)
        val log = MedicationLogEntity("l", "c", "alice", "m", "2027-03-01", "MAYBE", "", 1, 1, false)
        assertNull(log.toDomain())
        assertEquals(MedicationStatus.SKIPPED, log.copy(status = "SKIPPED").toDomain()!!.status)
    }

    @Test fun periodRoundTripsBetweenEntityAndDomain() {
        val domain = period("2027-03-01=LIGHT").toDomain()
        assertEquals(mapOf("2027-03-01" to "LIGHT"), domain.dailyFlow)
        val back = domain.toEntity("c", "alice", 5L, period("2027-03-01=LIGHT"))
        assertEquals("alice", back.ownerUid); assertEquals(1L, back.createdAtMs); assertEquals(5L, back.updatedAtMs)
        assertEquals("2027-03-01=LIGHT", back.dailyFlow)
    }

    @Test fun anExistingOwnerIsNeverReplacedByTheEditor() {
        val back = period().toDomain().toEntity("c", "bob", 5L, period())
        assertEquals("alice", back.ownerUid)
    }
}
