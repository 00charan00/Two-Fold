package com.twofold.app.domain.repository

import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateEdit
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * The couple's important dates for the active space. Reads come from the local database and update live; writes are
 * saved locally at once and synchronised in the background. Failures carry an
 * [com.twofold.app.domain.model.ImportantDateException].
 */
interface ImportantDateRepository {
    fun observeAll(): Flow<List<ImportantDate>>

    suspend fun get(id: String): ImportantDate?

    /** Returns the new date's ID. Use [setTogetherSince] for the "Together since" date. */
    suspend fun create(edit: ImportantDateEdit): Result<String>

    /** Changes the title, day and yearly flag; the kind never changes. A no-op edit performs no write. */
    suspend fun update(id: String, edit: ImportantDateEdit): Result<Unit>

    /** Sets (or changes) the one "Together since" date. */
    suspend fun setTogetherSince(date: LocalDate): Result<Unit>

    /**
     * Sets this person's own birthday record (fixed id `birthday_<uid>`, yearly): creates it, or changes its day and
     * title when they differ. A no-op when nothing changed.
     */
    suspend fun setBirthday(name: String, date: LocalDate): Result<Unit>

    /** Deleting needs the other partner's approval (see the delete gate). */
    suspend fun delete(id: String): Result<Unit>
}
