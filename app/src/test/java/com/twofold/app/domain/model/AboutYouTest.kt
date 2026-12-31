package com.twofold.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AboutYouTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val none = AboutYou()
    private val ok = AboutYou(Gender.GIRL, LocalDate.of(1998, 4, 12), LocalDate.of(2023, 12, 31))

    private fun check(input: AboutYou, saved: AboutYou = none, requireAll: Boolean = true) =
        AboutYouValidation.validate(input, saved, today, requireAll)

    @Test fun aCompleteAnswerIsAccepted() {
        assertNull(check(ok))
    }

    @Test fun signupNeedsGenderAndBirthdayButNotTheCommitmentDate() {
        assertEquals(AboutYouError.GenderMissing, check(ok.copy(gender = null)))
        assertEquals(AboutYouError.BirthdayMissing, check(ok.copy(birthday = null)))
        assertNull(check(ok.copy(commitmentDate = null)))
    }

    @Test fun editingLaterOnlyChecksWhatIsGiven() {
        assertNull(check(AboutYou(), saved = ok, requireAll = false))
        assertNull(check(AboutYou(commitmentDate = LocalDate.of(2024, 1, 1)), saved = ok, requireAll = false))
        // Already saved gender and birthday satisfy "required" for a person finishing their profile.
        assertNull(check(AboutYou(commitmentDate = LocalDate.of(2024, 1, 1)), saved = ok))
    }

    @Test fun aSavedGenderCanNeverChange() {
        assertEquals(AboutYouError.GenderLocked, check(ok.copy(gender = Gender.BOY), saved = ok))
        assertNull(check(ok.copy(gender = Gender.GIRL), saved = ok))
    }

    @Test fun birthdayMustBeAPlausibleDay() {
        assertEquals(AboutYouError.BirthdayInFuture, check(ok.copy(birthday = today.plusDays(1))))
        assertEquals(AboutYouError.BirthdayTooOld, check(ok.copy(birthday = LocalDate.of(1824, 1, 1))))
        assertEquals(AboutYouError.BirthdayTooYoung, check(ok.copy(birthday = today.minusYears(12))))
        assertNull(check(ok.copy(birthday = today.minusYears(13))))
        assertNull(check(ok.copy(birthday = today.minusYears(120))))
        assertEquals(AboutYouError.BirthdayTooOld, check(ok.copy(birthday = today.minusYears(121))))
    }

    @Test fun theCommitmentDateCannotBeInTheFutureOrBeforeTheBirthday() {
        assertEquals(AboutYouError.CommitmentInFuture, check(ok.copy(commitmentDate = today.plusDays(1))))
        assertNull(check(ok.copy(commitmentDate = today)))
        assertEquals(AboutYouError.CommitmentBeforeBirthday, check(ok.copy(commitmentDate = LocalDate.of(1990, 1, 1))))
        // the saved birthday counts when none is given now
        assertEquals(
            AboutYouError.CommitmentBeforeBirthday,
            check(AboutYou(commitmentDate = LocalDate.of(1990, 1, 1)), saved = ok, requireAll = false),
        )
    }

    @Test fun mergeKeepsTheSavedGenderAndPrefersNewDates() {
        val merged = AboutYouValidation.merge(
            saved = AboutYou(Gender.GIRL, LocalDate.of(1998, 4, 12), null),
            input = AboutYou(Gender.BOY, LocalDate.of(1998, 4, 13), LocalDate.of(2024, 1, 1)),
        )
        assertEquals(AboutYou(Gender.GIRL, LocalDate.of(1998, 4, 13), LocalDate.of(2024, 1, 1)), merged)
        assertEquals(ok, AboutYouValidation.merge(ok, none))
    }

    @Test fun completeMeansGenderAndBirthday() {
        assertTrue(ok.isComplete)
        assertTrue(ok.copy(commitmentDate = null).isComplete)
        assertFalse(ok.copy(gender = null).isComplete)
        assertFalse(ok.copy(birthday = null).isComplete)
        assertFalse(none.isComplete)
    }

    @Test fun genderKeysRoundTripAndUnknownKeysAreNull() {
        Gender.entries.forEach { assertEquals(it, Gender.fromKey(it.key)) }
        assertNull(Gender.fromKey("girl"))
        assertNull(Gender.fromKey(null))
        assertEquals("GIRL", Gender.GIRL.key)
        assertEquals("BOY", Gender.BOY.key)
    }

    @Test fun theBirthdayRecordHasOneFixedIdPerPerson() {
        assertEquals("birthday_alice", birthdayDateId("alice"))
        assertTrue(birthdayDateId("alice") != birthdayDateId("bob"))
    }
}
