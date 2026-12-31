package com.twofold.app.domain.model

import java.time.Instant

/**
 * A short note one partner leaves for the other. Each partner has at most one current note, identified by
 * [authorUid]. [heartedAt] is set when the other partner sends a heart back, and cleared when the note is rewritten.
 */
data class LoveNote(
    val authorUid: String,
    val text: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val heartedAt: Instant?,
    val pendingSync: Boolean,
)

enum class LoveNoteValidationError { Empty, TooLong }

sealed class LoveNoteException(message: String) : Exception(message) {
    class NoActiveSpace : LoveNoteException("No active couple space")
    class NotFound : LoveNoteException("Note not found")
    class Invalid(val error: LoveNoteValidationError) : LoveNoteException("Invalid note: $error")

    /** Only the other partner's note can be hearted. */
    class NotPartners : LoveNoteException("You can only heart your partner's note")
}

/** The two notes as seen by one person. */
data class LoveNotes(val mine: LoveNote?, val partners: LoveNote?)

object LoveNoteLogic {
    const val MAX_LENGTH = 280

    fun validate(text: String): LoveNoteValidationError? = when {
        text.trim().isEmpty() -> LoveNoteValidationError.Empty
        text.trim().length > MAX_LENGTH -> LoveNoteValidationError.TooLong
        else -> null
    }

    /** Splits the stored notes into mine and my partner's. A note from anyone else (there is nobody else) is ignored. */
    fun split(notes: List<LoveNote>, myUid: String?, partnerUid: String?): LoveNotes = LoveNotes(
        mine = notes.firstOrNull { myUid != null && it.authorUid == myUid },
        partners = notes.firstOrNull { partnerUid != null && it.authorUid == partnerUid },
    )
}
