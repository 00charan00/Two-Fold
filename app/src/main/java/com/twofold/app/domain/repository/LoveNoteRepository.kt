package com.twofold.app.domain.repository

import com.twofold.app.domain.model.LoveNote
import kotlinx.coroutines.flow.Flow

/**
 * The couple's love notes for the active space (one per partner). Writes are saved locally at once and synchronised in
 * the background. Failures carry a [com.twofold.app.domain.model.LoveNoteException].
 */
interface LoveNoteRepository {
    fun observeAll(): Flow<List<LoveNote>>

    /** Writes (or rewrites) my note. Rewriting clears my partner's heart. */
    suspend fun saveMine(text: String): Result<Unit>

    /** Removes my note. */
    suspend fun deleteMine(): Result<Unit>

    /**
     * Deletes my note when it was written on an earlier day (a love note lasts one day). Returns true when it was deleted.
     * Only the writer can delete a note (the server rules say so), so each phone cleans up its own.
     */
    suspend fun deleteMineIfFromEarlierDay(): Result<Boolean>

    /** Sends a heart back on my partner's note. Does nothing if it already has one. */
    suspend fun heart(authorUid: String): Result<Unit>
}
