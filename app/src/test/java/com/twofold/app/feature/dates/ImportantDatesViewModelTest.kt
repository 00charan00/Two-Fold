package com.twofold.app.feature.dates

import com.twofold.app.R
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateEdit
import com.twofold.app.domain.model.ImportantDateException
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.ImportantDateValidationError
import com.twofold.app.domain.model.ImportantDates
import com.twofold.app.domain.repository.ImportantDateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ImportantDatesViewModelTest {

    /** A repository that keeps the dates in memory and records what the screen asked it to do. */
    private class FakeRepository : ImportantDateRepository {
        val dates = MutableStateFlow<List<ImportantDate>>(emptyList())
        val calls = mutableListOf<String>()
        var failWith: Throwable? = null

        override fun observeAll(): Flow<List<ImportantDate>> = dates
        override suspend fun get(id: String): ImportantDate? = dates.value.firstOrNull { it.id == id }
        override suspend fun create(edit: ImportantDateEdit): Result<String> {
            calls += "create:${edit.title}"
            return failWith?.let { Result.failure(it) } ?: Result.success("new")
        }
        override suspend fun update(id: String, edit: ImportantDateEdit): Result<Unit> {
            calls += "update:$id:${edit.title}"
            return failWith?.let { Result.failure(it) } ?: Result.success(Unit)
        }
        override suspend fun setBirthday(name: String, date: LocalDate): Result<Unit> {
        calls += "birthday:$date"
        return failWith?.let { Result.failure(it) } ?: Result.success(Unit)
    }
    override suspend fun setTogetherSince(date: LocalDate): Result<Unit> {
            calls += "together:$date"
            return failWith?.let { Result.failure(it) } ?: Result.success(Unit)
        }
        override suspend fun delete(id: String): Result<Unit> {
            calls += "delete:$id"
            return failWith?.let { Result.failure(it) } ?: Result.success(Unit)
        }
    }

    private val clock = Clock.fixed(Instant.parse("2027-03-10T08:00:00Z"), ZoneId.of("UTC"))
    private val repo = FakeRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun date(id: String, on: String, kind: ImportantDateKind = ImportantDateKind.ANNIVERSARY, yearly: Boolean = true) =
        ImportantDate(id, kind, id, LocalDate.parse(on), yearly, "me", Instant.EPOCH, Instant.EPOCH, false)

    private fun edit(title: String = "Us", kind: ImportantDateKind = ImportantDateKind.ANNIVERSARY) =
        ImportantDateEdit(kind, title, LocalDate.of(2024, 2, 14), yearly = true)

    @Test
    fun withNoDates_theListsAreEmpty_andItIsNoLongerLoading() = runTest {
        val vm = ImportantDatesViewModel(repo, clock)
        backgroundScope.launch { vm.state.collect { } }
        runCurrent()
        val state = vm.state.value
        assertFalse(state.isLoading)
        assertNull(state.together)
        assertTrue(state.upcoming.isEmpty())
        assertTrue(state.past.isEmpty())
    }

    @Test
    fun togetherSince_isSeparatedAndCounted_andOtherDatesAreSortedSoonestFirst() = runTest {
        repo.dates.value = listOf(
            date("far", "2020-12-25"),
            date("soon", "2020-03-12"),
            date("once-over", "2027-01-01", ImportantDateKind.CUSTOM, yearly = false),
            date(ImportantDates.TOGETHER_ID, "2024-12-05", ImportantDateKind.TOGETHER, yearly = false),
        )
        val vm = ImportantDatesViewModel(repo, clock)
        backgroundScope.launch { vm.state.collect { } }
        runCurrent()

        val state = vm.state.value
        assertEquals(ImportantDates.TOGETHER_ID, state.together?.id)
        assertEquals(2, state.togetherFor?.years)
        assertEquals(3, state.togetherFor?.months)
        assertEquals(listOf("soon", "far"), state.upcoming.map { it.item.id })
        assertEquals(listOf("once-over"), state.past.map { it.id })
    }

    @Test
    fun saving_routesToTheRightRepositoryCall() = runTest {
        val vm = ImportantDatesViewModel(repo, clock)
        var saved = 0

        vm.save(null, edit("New one")) { saved++ }
        vm.save("abc", edit("Changed")) { saved++ }
        vm.save(null, ImportantDateEdit(ImportantDateKind.TOGETHER, "ignored", LocalDate.of(2024, 12, 5), false)) { saved++ }

        assertEquals(listOf("create:New one", "update:abc:Changed", "together:2024-12-05"), repo.calls)
        assertEquals(3, saved)
    }

    @Test
    fun aFailedSave_doesNotCloseTheDialog_andSendsAMessage() = runTest {
        repo.failWith = ImportantDateException.Invalid(ImportantDateValidationError.TitleEmpty)
        val vm = ImportantDatesViewModel(repo, clock)
        var saved = false

        vm.save(null, edit("")) { saved = true }

        assertFalse(saved)
        assertEquals(R.string.dates_err_title_empty, vm.messages.first())
    }

    @Test
    fun errorsMapToTheirOwnMessages() = runTest {
        val vm = ImportantDatesViewModel(repo, clock)
        val expected = listOf(
            ImportantDateException.Invalid(ImportantDateValidationError.TitleTooLong) to R.string.dates_err_title_long,
            ImportantDateException.Invalid(ImportantDateValidationError.TogetherInFuture) to R.string.dates_err_together_future,
            ImportantDateException.NotFound() to R.string.dates_err_gone,
            ImportantDateException.NoActiveSpace() to R.string.dates_err_generic,
        )
        for ((error, message) in expected) {
            repo.failWith = error
            vm.save(null, edit()) { }
            assertEquals(message, vm.messages.first())
        }
    }

    @Test
    fun delete_closesTheDialogOnlyOnSuccess() = runTest {
        val vm = ImportantDatesViewModel(repo, clock)
        var closed = 0
        vm.delete("a") { closed++ }
        repo.failWith = ImportantDateException.NotFound()
        vm.delete("b") { closed++ }

        assertEquals(listOf("delete:a", "delete:b"), repo.calls)
        assertEquals(1, closed)
        assertNotNull(vm.messages.first())
    }
}
