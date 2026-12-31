package com.twofold.app.domain.model

import java.time.LocalDate
import java.time.Period

/**
 * Girl or Boy, as chosen by the person. Set once at signup (or later through "Finish your profile") and then locked.
 * The key is what is stored; never rename a key.
 */
enum class Gender(val key: String) {
    GIRL("GIRL"),
    BOY("BOY"),
    ;

    companion object {
        fun fromKey(key: String?): Gender? = entries.firstOrNull { it.key == key }
    }
}

/**
 * The "About you" answers. Every part is optional so people who signed up before this existed are never blocked;
 * [isComplete] says whether the "Finish your profile" card can go away.
 */
data class AboutYou(
    val gender: Gender? = null,
    val birthday: LocalDate? = null,
    val commitmentDate: LocalDate? = null,
) {
    /** Gender and birthday are what the cycle features need; the commitment date is a nice-to-have. */
    val isComplete: Boolean get() = gender != null && birthday != null
}

enum class AboutYouError {
    GenderMissing,
    BirthdayMissing,
    BirthdayInFuture,
    BirthdayTooOld,
    BirthdayTooYoung,
    CommitmentInFuture,
    CommitmentBeforeBirthday,
    GenderLocked,
}

object AboutYouValidation {
    /** Nobody is older than this, so a typo such as 1824 is caught. */
    const val MAX_AGE_YEARS = 120

    /** The youngest age the app accepts (the app is for two adults who are a couple). */
    const val MIN_AGE_YEARS = 13

    /**
     * Checks [input] against what the person already saved ([saved]). With [requireAll] (signup) gender and birthday
     * must be given; without it (editing later) only what is given is checked. A saved gender can never change.
     */
    fun validate(input: AboutYou, saved: AboutYou, today: LocalDate, requireAll: Boolean): AboutYouError? {
        val lockedGender = saved.gender
        if (lockedGender != null && input.gender != null && input.gender != lockedGender) return AboutYouError.GenderLocked
        if (requireAll && input.gender == null && lockedGender == null) return AboutYouError.GenderMissing
        val birthday = input.birthday
        if (requireAll && birthday == null && saved.birthday == null) return AboutYouError.BirthdayMissing
        if (birthday != null) {
            if (birthday.isAfter(today)) return AboutYouError.BirthdayInFuture
            val age = Period.between(birthday, today).years
            if (age > MAX_AGE_YEARS) return AboutYouError.BirthdayTooOld
            if (age < MIN_AGE_YEARS) return AboutYouError.BirthdayTooYoung
        }
        val commitment = input.commitmentDate
        if (commitment != null) {
            if (commitment.isAfter(today)) return AboutYouError.CommitmentInFuture
            val born = birthday ?: saved.birthday
            if (born != null && commitment.isBefore(born)) return AboutYouError.CommitmentBeforeBirthday
        }
        return null
    }

    /** The answers to store: what was given wins, but a saved gender is kept and never replaced. */
    fun merge(saved: AboutYou, input: AboutYou): AboutYou = AboutYou(
        gender = saved.gender ?: input.gender,
        birthday = input.birthday ?: saved.birthday,
        commitmentDate = input.commitmentDate ?: saved.commitmentDate,
    )
}

/** The id of the shared birthday record for one person: no other id is used, so it is never created twice. */
fun birthdayDateId(uid: String): String = "birthday_$uid"
