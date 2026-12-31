package com.twofold.app.data.cycle

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.MedicationEntity
import com.twofold.app.data.local.MedicationLogEntity
import com.twofold.app.data.local.WeightEntity
import com.twofold.app.domain.model.HealthException
import com.twofold.app.domain.model.HealthProblem
import com.twofold.app.domain.model.MedicationRepeat
import com.twofold.app.domain.model.MedicationStatus
import com.twofold.app.domain.repository.MedicationDraft
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HealthRepositoryImplTest {
    private val now = Instant.parse("2027-03-10T08:00:00Z")
    private val weights = FakeWeightDao()
    private val heights = FakeHeightDao()
    private val meds = FakeMedicationDao()
    private val logs = FakeLogDao()
    private val remote = FakeCycleRemote()
    private val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }

    private fun TestScope.repo() = HealthRepositoryImpl(
        weights, heights, meds, logs, remote, holder, WriteTracker(QuietReporter(), backgroundScope), Clock.fixed(now, ZoneId.of("UTC")),
    )

    private fun day(text: String) = LocalDate.parse(text)

    private fun draft(name: String = "Vitamin D", time: String = "08:00", end: LocalDate? = null) =
        MedicationDraft(name = name, dosage = "1 tablet", time = time, startDate = day("2027-03-01"), endDate = end)

    private fun partnersWeight() = WeightEntity("bobs", "couple1", "bob", "2027-03-01", 78f, 1, 1, pendingSync = false)

    private fun partnersMedication() = MedicationEntity(
        "bobmed", "couple1", "bob", "Iron", "", "09:00", "2027-03-01", null, "DAILY", "", 1, 1, pendingSync = false,
    )

    // ---- weights ----

    @Test fun addingAWeightSavesItAsMineAndSendsOneCreate() = runTest {
        val id = repo().addWeight(day("2027-03-09"), 61.5f).getOrThrow()
        val saved = weights.rows.value.getValue(id)
        assertEquals("alice", saved.ownerUid); assertEquals("couple1", saved.coupleId)
        assertEquals(61.5f, saved.kg); assertTrue(saved.pendingSync)
        assertEquals(listOf(RemoteCall("create", CycleCollection.WEIGHTS, id, saved.toFirestoreCreate())).map { it.kind to it.id }, remote.calls.map { it.kind to it.id })
        assertEquals("alice", remote.calls.single().data[CycleFields.OWNER_UID])
    }

    @Test fun impossibleWeightsAndFutureDatesAreRefusedWithoutAnyWrite() = runTest {
        val r = repo()
        assertEquals(HealthProblem.WeightOutOfRange, (r.addWeight(day("2027-03-09"), 19f).exceptionOrNull() as HealthException.Invalid).problem)
        assertEquals(HealthProblem.WeightOutOfRange, (r.addWeight(day("2027-03-09"), 401f).exceptionOrNull() as HealthException.Invalid).problem)
        assertEquals(HealthProblem.FutureDate, (r.addWeight(day("2027-03-11"), 60f).exceptionOrNull() as HealthException.Invalid).problem)
        assertTrue(weights.rows.value.isEmpty()); assertTrue(remote.calls.isEmpty())
    }

    @Test fun iCanEditMyWeightButOnlySendTheChangedField() = runTest {
        val r = repo()
        val id = r.addWeight(day("2027-03-09"), 61.5f).getOrThrow()
        remote.calls.clear()
        r.updateWeight(id, day("2027-03-09"), 62f).getOrThrow()
        assertEquals(listOf("update"), remote.calls.map { it.kind })
        assertEquals(mapOf(CycleFields.KG to 62.0), remote.calls.single().data)
        remote.calls.clear()
        r.updateWeight(id, day("2027-03-09"), 62f).getOrThrow() // no change, no write
        assertTrue(remote.calls.isEmpty())
    }

    @Test fun iCannotEditOrDeleteMyPartnersWeight() = runTest {
        weights.upsert(partnersWeight())
        val r = repo()
        assertTrue(r.updateWeight("bobs", day("2027-03-01"), 70f).exceptionOrNull() is HealthException.NotAllowed)
        assertTrue(r.deleteWeight("bobs").exceptionOrNull() is HealthException.NotAllowed)
        assertEquals(78f, weights.rows.value.getValue("bobs").kg)
        assertTrue(remote.calls.isEmpty())
    }

    @Test fun bothPeoplesWeightsAreVisibleWithTheirOwner() = runTest {
        weights.upsert(partnersWeight())
        val r = repo()
        r.addWeight(day("2027-03-09"), 61.5f)
        val seen = r.observeWeights().first()
        assertEquals(setOf("alice", "bob"), seen.map { it.ownerUid }.toSet())
        assertEquals(78f, seen.first { it.ownerUid == "bob" }.value.kg)
    }

    @Test fun deletingMyWeightRemovesItLocallyAndRemotely() = runTest {
        val r = repo()
        val id = r.addWeight(day("2027-03-09"), 61.5f).getOrThrow()
        remote.calls.clear()
        r.deleteWeight(id).getOrThrow()
        assertNull(weights.rows.value[id])
        assertEquals(listOf("delete" to id), remote.calls.map { it.kind to it.id })
        assertTrue(r.deleteWeight(id).exceptionOrNull() is HealthException.NotFound)
    }

    @Test fun nothingWorksWithoutAnActiveSpace() = runTest {
        holder.set(null)
        val r = repo()
        assertTrue(r.addWeight(day("2027-03-09"), 61f).exceptionOrNull() is HealthException.NoActiveSpace)
        assertTrue(r.observeWeights().first().isEmpty())
    }

    // ---- heights ----

    @Test fun aHeightOnTheSameDayReplacesTheOldOne() = runTest {
        val r = repo()
        val first = r.addHeight(day("2027-03-01"), 165f).getOrThrow()
        remote.calls.clear()
        val again = r.addHeight(day("2027-03-01"), 166f).getOrThrow()
        assertEquals(first, again)
        assertEquals(1, heights.rows.value.size)
        assertEquals(166f, heights.rows.value.getValue(first).cm)
        assertEquals(listOf("update"), remote.calls.map { it.kind })
        r.addHeight(day("2027-03-02"), 167f)
        assertEquals(2, heights.rows.value.size)
    }

    @Test fun impossibleHeightsAreRefused() = runTest {
        val r = repo()
        assertEquals(HealthProblem.HeightOutOfRange, (r.addHeight(day("2027-03-01"), 99f).exceptionOrNull() as HealthException.Invalid).problem)
        assertEquals(HealthProblem.HeightOutOfRange, (r.addHeight(day("2027-03-01"), 231f).exceptionOrNull() as HealthException.Invalid).problem)
        assertTrue(heights.rows.value.isEmpty())
    }

    // ---- medications ----

    @Test fun addingAMedicationTrimsAndOwnsIt() = runTest {
        val id = repo().addMedication(draft(name = "  Vitamin D ")).getOrThrow()
        val saved = meds.rows.value.getValue(id)
        assertEquals("Vitamin D", saved.name); assertEquals("alice", saved.ownerUid)
        assertEquals("DAILY", saved.repeat); assertNull(saved.endDate)
        assertEquals("create", remote.calls.single().kind)
    }

    @Test fun badMedicationsAreRefused() = runTest {
        val r = repo()
        assertEquals(HealthProblem.NameEmpty, (r.addMedication(draft(name = " ")).exceptionOrNull() as HealthException.Invalid).problem)
        assertEquals(HealthProblem.BadTime, (r.addMedication(draft(time = "8:00")).exceptionOrNull() as HealthException.Invalid).problem)
        assertEquals(HealthProblem.BadTime, (r.addMedication(draft(time = "24:00")).exceptionOrNull() as HealthException.Invalid).problem)
        assertEquals(HealthProblem.EndBeforeStart, (r.addMedication(draft(end = day("2027-02-01"))).exceptionOrNull() as HealthException.Invalid).problem)
        assertEquals(HealthProblem.NameTooLong, (r.addMedication(draft(name = "x".repeat(61))).exceptionOrNull() as HealthException.Invalid).problem)
        assertTrue(meds.rows.value.isEmpty())
    }

    @Test fun iCannotEditOrDeleteMyPartnersMedication() = runTest {
        meds.upsert(partnersMedication())
        val r = repo()
        assertTrue(r.updateMedication("bobmed", draft()).exceptionOrNull() is HealthException.NotAllowed)
        assertTrue(r.deleteMedication("bobmed").exceptionOrNull() is HealthException.NotAllowed)
        assertTrue(r.setTaken("bobmed", day("2027-03-09"), MedicationStatus.TAKEN, "").exceptionOrNull() is HealthException.NotAllowed)
        assertEquals("Iron", meds.rows.value.getValue("bobmed").name)
        assertTrue(remote.calls.isEmpty())
    }

    @Test fun editingAMedicationSendsOnlyWhatChanged() = runTest {
        val r = repo()
        val id = r.addMedication(draft()).getOrThrow()
        remote.calls.clear()
        r.updateMedication(id, draft().copy(repeat = MedicationRepeat.WEEKLY, endDate = day("2027-06-01"))).getOrThrow()
        assertEquals(setOf(CycleFields.REPEAT, CycleFields.END_DATE), remote.calls.single().data.keys)
    }

    // ---- the taken log ----

    @Test fun takenIsOneEntryPerDayAndCanBeChanged() = runTest {
        val r = repo()
        val med = r.addMedication(draft()).getOrThrow()
        remote.calls.clear()
        r.setTaken(med, day("2027-03-09"), MedicationStatus.TAKEN, "08:05").getOrThrow()
        val id = "${med}_2027-03-09"
        assertEquals("TAKEN", logs.rows.value.getValue(id).status)
        assertEquals("create", remote.calls.single().kind); assertEquals(id, remote.calls.single().id)
        remote.calls.clear()
        r.setTaken(med, day("2027-03-09"), MedicationStatus.SKIPPED, "").getOrThrow()
        assertEquals(1, logs.rows.value.size)
        assertEquals("SKIPPED", logs.rows.value.getValue(id).status)
        assertEquals(listOf("update"), remote.calls.map { it.kind })
        r.clearTaken(med, day("2027-03-09")).getOrThrow()
        assertTrue(logs.rows.value.isEmpty())
        assertEquals("delete", remote.calls.last().kind)
    }

    @Test fun takenNeedsARealMedicationAndAValidTime() = runTest {
        val r = repo()
        assertTrue(r.setTaken("ghost", day("2027-03-09"), MedicationStatus.TAKEN, "").exceptionOrNull() is HealthException.NotFound)
        val med = r.addMedication(draft()).getOrThrow()
        assertTrue(r.setTaken(med, day("2027-03-09"), MedicationStatus.TAKEN, "7pm").exceptionOrNull() is HealthException.Invalid)
        assertTrue(logs.rows.value.isEmpty())
    }

    @Test fun deletingAMedicationDeletesItsLogFirst() = runTest {
        val r = repo()
        val med = r.addMedication(draft()).getOrThrow()
        r.setTaken(med, day("2027-03-08"), MedicationStatus.TAKEN, "")
        r.setTaken(med, day("2027-03-09"), MedicationStatus.SKIPPED, "")
        remote.calls.clear()
        r.deleteMedication(med).getOrThrow()
        assertTrue(meds.rows.value.isEmpty()); assertTrue(logs.rows.value.isEmpty())
        val order = remote.calls.map { it.collection }
        assertEquals(listOf(CycleCollection.MEDICATION_LOGS, CycleCollection.MEDICATION_LOGS, CycleCollection.MEDICATIONS), order)
    }

    @Test fun anOtherPeoplesLogRowsAreVisibleButNotMine() = runTest {
        logs.upsert(MedicationLogEntity("bobmed_2027-03-09", "couple1", "bob", "bobmed", "2027-03-09", "TAKEN", "", 1, 1, false))
        meds.upsert(partnersMedication())
        val r = repo()
        assertEquals("bob", r.observeMedicationLogs().first().single().ownerUid)
        assertTrue(r.clearTaken("bobmed", day("2027-03-09")).exceptionOrNull() is HealthException.NotAllowed)
        assertNotNull(logs.rows.value["bobmed_2027-03-09"])
    }
}
