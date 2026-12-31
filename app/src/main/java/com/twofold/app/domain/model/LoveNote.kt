package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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

    /**
     * A love note lasts for the day it was written (or last rewritten) and is gone once that day has ended, by the clock of
     * the phone that looks at it. So a note from yesterday is never shown, even before it has been cleaned up.
     */
    fun isCurrent(note: LoveNote, today: LocalDate, zone: ZoneId): Boolean =
        !note.updatedAt.atZone(zone).toLocalDate().isBefore(today)

    /** Only the notes that are still current today. */
    fun current(notes: List<LoveNote>, today: LocalDate, zone: ZoneId): List<LoveNote> =
        notes.filter { isCurrent(it, today, zone) }

    /** Splits the stored notes into mine and my partner's. A note from anyone else (there is nobody else) is ignored. */
    fun split(notes: List<LoveNote>, myUid: String?, partnerUid: String?): LoveNotes = LoveNotes(
        mine = notes.firstOrNull { myUid != null && it.authorUid == myUid },
        partners = notes.firstOrNull { partnerUid != null && it.authorUid == partnerUid },
    )
}
