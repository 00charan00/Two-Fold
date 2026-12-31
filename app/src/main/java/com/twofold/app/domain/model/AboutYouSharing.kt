package com.twofold.app.domain.model

import java.time.LocalDate

/** What is known about one shared special-day record (the birthday, or "Together since"). */
sealed interface SharedRecord {
    /** There is no such record (confirmed), so it may be created. */
    data object Missing : SharedRecord

    /** The record exists with this day. */
    data class Present(val date: LocalDate) : SharedRecord

    /** It could not be checked (offline) or exists but has not reached this phone yet: leave it alone for now. */
    data object Unknown : SharedRecord
}

/** What to write to the shared special days. A null means "do nothing". */
data class SharedAboutActions(val birthday: LocalDate?, val together: LocalDate?) {
    val isEmpty: Boolean get() = birthday == null && together == null
}

/**
 * Decides how the private "About you" answers reach the shared special days, once the couple is paired:
 *  - the birthday becomes this person's own yearly birthday record, and follows the profile when the date differs;
 *  - the commitment date becomes "Together since" only if there is none yet. An existing "Together since" is the
 *    couple's, so it is never overwritten automatically (only by the person confirming it in "Finish your profile").
 * Anything that could not be checked is left alone, so a partner's record is never overwritten by a stale guess.
 */
object AboutYouSharing {
    fun plan(about: AboutYou, birthday: SharedRecord, together: SharedRecord): SharedAboutActions {
        val birthdayDay = about.birthday
        val writeBirthday = when {
            birthdayDay == null -> null
            birthday is SharedRecord.Missing -> birthdayDay
            birthday is SharedRecord.Present && birthday.date != birthdayDay -> birthdayDay
            else -> null
        }
        val commitment = about.commitmentDate
        val writeTogether = if (commitment != null && together is SharedRecord.Missing) commitment else null
        return SharedAboutActions(writeBirthday, writeTogether)
    }

    /** The title stored on the birthday record (a person's name plus the word). */
    fun birthdayTitle(name: String): String = "$name's birthday".take(ImportantDates.MAX_TITLE)
}
