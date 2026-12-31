package com.twofold.app.data.expenses

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.ExpenseDao
import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.local.TripBudgetDao
import com.twofold.app.data.local.TripBudgetEntity
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.local.TripEntity
import com.twofold.app.domain.model.BudgetEdit
import com.twofold.app.domain.model.BudgetException
import com.twofold.app.domain.model.BudgetValidationError
import com.twofold.app.domain.model.ExpenseCategory
import com.twofold.app.domain.model.ExpenseEdit
import com.twofold.app.domain.model.ExpenseException
import com.twofold.app.domain.model.ExpenseSplit
import com.twofold.app.domain.model.ExpenseValidationError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseRepositoryImplTest {

    private class FakeExpenseDao : ExpenseDao {
        val rows = MutableStateFlow<Map<String, ExpenseEntity>>(emptyMap())
        override fun observeForTrip(tripId: String): Flow<List<ExpenseEntity>> =
            rows.map { m -> m.values.filter { it.tripId == tripId } }
        override suspend fun countForTrip(tripId: String): Int = rows.value.values.count { it.tripId == tripId }
        override suspend fun get(id: String): ExpenseEntity? = rows.value[id]
        override suspend fun idsForTrip(tripId: String): List<String> =
            rows.value.values.filter { it.tripId == tripId }.map { it.id }
        override suspend fun upsert(entity: ExpenseEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<ExpenseEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeBudgetDao : TripBudgetDao {
        val rows = MutableStateFlow<Map<String, TripBudgetEntity>>(emptyMap())
        override fun observe(tripId: String): Flow<TripBudgetEntity?> = rows.map { it[tripId] }
        override suspend fun get(tripId: String): TripBudgetEntity? = rows.value[tripId]
        override suspend fun upsert(entity: TripBudgetEntity) {
            rows.value = rows.value + (entity.tripId to entity)
        }
        override suspend fun upsertAll(entities: List<TripBudgetEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(tripId: String) {
            rows.value = rows.value - tripId
        }
        override suspend fun deleteAll(tripIds: List<String>) = tripIds.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.tripId }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    /** Only [get] is used by these repositories. */
    private class FakeTripDao(var trip: TripEntity?) : TripDao {
        override fun observeAll(coupleId: String): Flow<List<TripEntity>> = throw UnsupportedOperationException()
        override fun observe(id: String): Flow<TripEntity?> = throw UnsupportedOperationException()
        override suspend fun get(id: String): TripEntity? = trip?.takeIf { it.id == id }
        override suspend fun upsert(entity: TripEntity) = throw UnsupportedOperationException()
        override suspend fun upsertAll(entities: List<TripEntity>) = throw UnsupportedOperationException()
        override suspend fun delete(id: String) = throw UnsupportedOperationException()
        override suspend fun deleteAll(ids: List<String>) = throw UnsupportedOperationException()
        override suspend fun confirmedIds(coupleId: String): List<String> = throw UnsupportedOperationException()
        override fun observePendingCount(): Flow<Int> = throw UnsupportedOperationException()
    }

    private class FakeExpenseRemote : ExpenseRemote {
        val creates = mutableListOf<ExpenseEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        val bulkDeletes = mutableListOf<List<String>>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: ExpenseEntity): RemoteWrite = write().also { creates += entity }
        override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite =
            write().also { updates += id to changes }
        override fun delete(space: ActiveSpace, id: String): RemoteWrite = write().also { deletes += id }
        override fun deleteAll(space: ActiveSpace, ids: List<String>): RemoteWrite = write().also { bulkDeletes += ids }
    }

    private class FakeBudgetRemote : BudgetRemote {
        val creates = mutableListOf<TripBudgetEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        private fun write() = RemoteWrite { }
        override fun create(space: ActiveSpace, entity: TripBudgetEntity): RemoteWrite = write().also { creates += entity }
        override fun update(space: ActiveSpace, tripId: String, changes: Map<String, Any?>): RemoteWrite =
            write().also { updates += tripId to changes }
        override fun delete(space: ActiveSpace, tripId: String): RemoteWrite = write().also { deletes += tripId }
    }

    private class FakeReporter : SyncReporter {
        val writeFailures = mutableListOf<Throwable>()
        override fun reportWriteFailure(error: Throwable) {
            writeFailures += error
        }
        override fun reportListenerFailure(error: Throwable) = Unit
        override fun reportUnreadable(count: Int) = Unit
        override fun listenerRecovered() = Unit
    }

    private val now = Instant.parse("2027-01-01T08:00:00Z")
    private val space = ActiveSpace("couple1", "alice")
    private val trip = TripEntity(
        id = "trip1", coupleId = "couple1", name = "Lisbon", destination = "Lisbon", startDate = "2027-07-01",
        endDate = "2027-07-03", notes = "", status = "upcoming", createdBy = "alice", createdAtMs = 0, updatedAtMs = 0,
        pendingSync = false,
    )
    private val expenseDao = FakeExpenseDao()
    private val budgetDao = FakeBudgetDao()
    private val tripDao = FakeTripDao(trip)
    private val expenseRemote = FakeExpenseRemote()
    private val budgetRemote = FakeBudgetRemote()
    private val reporter = FakeReporter()
    private val holder = ActiveSpaceHolder().also { it.set(space) }

    private fun TestScope.expenses() = ExpenseRepositoryImpl(
        expenseDao, tripDao, expenseRemote, holder, com.twofold.app.data.approvals.PassThroughGate, WriteTracker(reporter, backgroundScope),
        Clock.fixed(now, ZoneId.of("UTC")),
    )

    private fun TestScope.budgets() = BudgetRepositoryImpl(
        budgetDao, expenseDao, tripDao, budgetRemote, holder, WriteTracker(reporter, backgroundScope),
        Clock.fixed(now, ZoneId.of("UTC")),
    )

    private fun edit(
        title: String = "Dinner",
        amount: Long = 4550,
        paidBy: String = "alice",
        split: ExpenseSplit = ExpenseSplit.EQUAL,
    ) = ExpenseEdit(
        title = title, amountMinor = amount, paidBy = paidBy, split = split, category = ExpenseCategory.FOOD,
        date = LocalDate.of(2027, 7, 2),
    )

    // ---- expenses -----------------------------------------------------------------------------

    @Test
    fun add_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = expenses().add("trip1", edit(" Dinner ", amount = 4550, paidBy = "bob")).getOrThrow()

        val saved = expenseDao.rows.value.getValue(id)
        assertEquals("Dinner", saved.title)
        assertEquals(4550L, saved.amountMinor)
        assertEquals("bob", saved.paidBy)
        assertEquals("equal", saved.split)
        assertEquals("food", saved.category)
        assertEquals("2027-07-02", saved.date)
        assertEquals("trip1", saved.tripId)
        assertEquals("alice", saved.createdBy)
        assertTrue("pending until the server confirms", saved.pendingSync)
        assertEquals(listOf(saved), expenseRemote.creates)
    }

    @Test
    fun add_withInvalidInput_orMissingTrip_orNoSpace_writesNothing() = runTest {
        val repo = expenses()
        val blank = repo.add("trip1", edit(title = " "))
        assertEquals(ExpenseValidationError.TitleEmpty, (blank.exceptionOrNull() as ExpenseException.Invalid).error)
        val zero = repo.add("trip1", edit(amount = 0))
        assertEquals(ExpenseValidationError.AmountNotPositive, (zero.exceptionOrNull() as ExpenseException.Invalid).error)
        assertTrue(repo.add("nope", edit()).exceptionOrNull() is ExpenseException.TripNotFound)
        holder.set(null)
        assertTrue(repo.add("trip1", edit()).exceptionOrNull() is ExpenseException.NoActiveSpace)

        assertTrue(expenseDao.rows.value.isEmpty())
        assertTrue(expenseRemote.creates.isEmpty())
    }

    @Test
    fun update_sendsOnlyTheChangedFields_andNoChangeWritesNothing() = runTest {
        val repo = expenses()
        val id = repo.add("trip1", edit()).getOrThrow()

        repo.update(id, edit()).getOrThrow()
        assertTrue(expenseRemote.updates.isEmpty())

        repo.update(id, edit(amount = 5000, split = ExpenseSplit.NONE)).getOrThrow()
        val (updatedId, changes) = expenseRemote.updates.single()
        assertEquals(id, updatedId)
        assertEquals(setOf(ExpenseFields.AMOUNT_MINOR, ExpenseFields.SPLIT), changes.keys)
        assertEquals(5000L, expenseDao.rows.value.getValue(id).amountMinor)
    }

    @Test
    fun update_withInvalidInput_changesNothing_andUnknownIdIsNotFound() = runTest {
        val repo = expenses()
        val id = repo.add("trip1", edit()).getOrThrow()
        assertTrue(repo.update(id, edit(amount = -5)).exceptionOrNull() is ExpenseException.Invalid)
        assertEquals(4550L, expenseDao.rows.value.getValue(id).amountMinor)
        assertTrue(repo.update("missing", edit()).exceptionOrNull() is ExpenseException.NotFound)
        assertTrue(expenseRemote.updates.isEmpty())
    }

    @Test
    fun delete_removesLocallyAndSendsDelete_andUnknownIdIsNotFound() = runTest {
        val repo = expenses()
        val id = repo.add("trip1", edit()).getOrThrow()
        repo.delete(id).getOrThrow()
        assertTrue(expenseDao.rows.value.isEmpty())
        assertEquals(listOf(id), expenseRemote.deletes)
        assertTrue(repo.delete("missing").exceptionOrNull() is ExpenseException.NotFound)
    }

    @Test
    fun deleteForTrip_removesOnlyThatTripsExpenses_inOneBulkWrite_orNothingIfNone() = runTest {
        val repo = expenses()
        repo.deleteForTrip(space, "trip1")
        assertTrue(expenseRemote.bulkDeletes.isEmpty())

        val a = repo.add("trip1", edit("A")).getOrThrow()
        val b = repo.add("trip1", edit("B")).getOrThrow()
        expenseDao.upsert(expenseDao.rows.value.getValue(a).copy(id = "other", tripId = "trip2"))

        repo.deleteForTrip(space, "trip1")

        assertEquals(setOf("other"), expenseDao.rows.value.keys)
        assertEquals(setOf(a, b), expenseRemote.bulkDeletes.single().toSet())
    }

    @Test
    fun aRejectedWrite_isReportedToTheSyncStatus() = runTest {
        expenseRemote.failure = IllegalStateException("denied")
        expenses().add("trip1", edit()).getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
    }

    @Test
    fun observeForTrip_mapsToDomain_andSkipsUnreadableRows() = runTest {
        val repo = expenses()
        val id = repo.add("trip1", edit()).getOrThrow()
        expenseDao.upsert(expenseDao.rows.value.getValue(id).copy(id = "bad1", date = "not-a-date"))
        expenseDao.upsert(expenseDao.rows.value.getValue(id).copy(id = "bad2", split = "thirds"))
        expenseDao.upsert(expenseDao.rows.value.getValue(id).copy(id = "bad3", category = "drinks"))

        val items = repo.observeForTrip("trip1").first()

        assertEquals(listOf(id), items.map { it.id })
        assertEquals(LocalDate.of(2027, 7, 2), items.single().date)
        assertEquals(ExpenseSplit.EQUAL, items.single().split)
    }

    // ---- budget -------------------------------------------------------------------------------

    @Test
    fun budget_firstSaveCreatesTheRecordKeyedByTheTrip() = runTest {
        budgets().save("trip1", BudgetEdit(" eur ", 150_000)).getOrThrow()

        val saved = budgetDao.rows.value.getValue("trip1")
        assertEquals("EUR", saved.currency)
        assertEquals(150_000L, saved.budgetMinor)
        assertEquals("alice", saved.createdBy)
        assertTrue(saved.pendingSync)
        assertEquals(listOf(saved), budgetRemote.creates)
        assertTrue(budgetRemote.updates.isEmpty())
    }

    @Test
    fun budget_laterSavesSendOnlyWhatChanged_andNoChangeWritesNothing() = runTest {
        val repo = budgets()
        repo.save("trip1", BudgetEdit("EUR", 150_000)).getOrThrow()

        repo.save("trip1", BudgetEdit("EUR", 150_000)).getOrThrow()
        assertTrue(budgetRemote.updates.isEmpty())

        repo.save("trip1", BudgetEdit("EUR", 200_000)).getOrThrow()
        assertEquals(setOf(BudgetFields.BUDGET_MINOR), budgetRemote.updates.single().second.keys)

        repo.save("trip1", BudgetEdit("EUR", null)).getOrThrow()
        assertNull(budgetDao.rows.value.getValue("trip1").budgetMinor)
        assertTrue(budgetRemote.updates.last().second.containsKey(BudgetFields.BUDGET_MINOR))
        assertEquals(1, budgetRemote.creates.size)
    }

    @Test
    fun budget_currencyCanChangeWhileThereAreNoExpenses_butIsLockedOnceThereAre() = runTest {
        val repo = budgets()
        repo.save("trip1", BudgetEdit("EUR", null)).getOrThrow()
        repo.save("trip1", BudgetEdit("USD", null)).getOrThrow()
        assertEquals("USD", budgetDao.rows.value.getValue("trip1").currency)

        expenses().add("trip1", edit()).getOrThrow()

        val locked = repo.save("trip1", BudgetEdit("EUR", 100))
        assertTrue(locked.exceptionOrNull() is BudgetException.CurrencyLocked)
        assertEquals("USD", budgetDao.rows.value.getValue("trip1").currency)

        // The budget amount itself can still change, and re-saving the same currency is fine.
        repo.save("trip1", BudgetEdit("USD", 100)).getOrThrow()
        assertEquals(100L, budgetDao.rows.value.getValue("trip1").budgetMinor)
    }

    @Test
    fun budget_invalidInput_missingTrip_orNoSpace_writesNothing() = runTest {
        val repo = budgets()
        val badCurrency = repo.save("trip1", BudgetEdit("XYZ", null))
        assertEquals(BudgetValidationError.CurrencyInvalid, (badCurrency.exceptionOrNull() as BudgetException.Invalid).error)
        val badBudget = repo.save("trip1", BudgetEdit("EUR", 0))
        assertEquals(BudgetValidationError.BudgetNotPositive, (badBudget.exceptionOrNull() as BudgetException.Invalid).error)
        assertTrue(repo.save("nope", BudgetEdit("EUR", null)).exceptionOrNull() is BudgetException.TripNotFound)
        holder.set(null)
        assertTrue(repo.save("trip1", BudgetEdit("EUR", null)).exceptionOrNull() is BudgetException.NoActiveSpace)

        assertTrue(budgetDao.rows.value.isEmpty())
        assertTrue(budgetRemote.creates.isEmpty())
    }

    @Test
    fun budget_deleteForTrip_removesTheRecord_orDoesNothingIfThereIsNone() = runTest {
        val repo = budgets()
        repo.deleteForTrip(space, "trip1")
        assertTrue(budgetRemote.deletes.isEmpty())

        repo.save("trip1", BudgetEdit("EUR", 5)).getOrThrow()
        repo.deleteForTrip(space, "trip1")
        assertTrue(budgetDao.rows.value.isEmpty())
        assertEquals(listOf("trip1"), budgetRemote.deletes)
    }

    @Test
    fun budget_observe_emitsNullThenTheRecord() = runTest {
        val repo = budgets()
        assertNull(repo.observe("trip1").first())
        repo.save("trip1", BudgetEdit("EUR", 5)).getOrThrow()
        assertEquals("EUR", repo.observe("trip1").first()?.currency)
        assertEquals("trip1", repo.observe("trip1").first()?.tripId)
    }
}
