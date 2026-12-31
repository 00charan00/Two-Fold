package com.twofold.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AboutYouSharingTest {
    private val birthday = LocalDate.of(1998, 4, 12)
    private val commitment = LocalDate.of(2023, 12, 31)
    private val about = AboutYou(Gender.GIRL, birthday, commitment)

    private fun plan(
        about: AboutYou = this.about,
        b: SharedRecord = SharedRecord.Missing,
        t: SharedRecord = SharedRecord.Missing,
    ) = AboutYouSharing.plan(about, b, t)

    @Test fun missingRecordsAreCreated() {
        assertEquals(SharedAboutActions(birthday, commitment), plan())
    }

    @Test fun nothingToShareWhenTheAnswersAreEmpty() {
        assertTrue(plan(about = AboutYou()).isEmpty)
        assertNull(plan(about = AboutYou(Gender.BOY)).birthday)
    }

    @Test fun anExistingTogetherSinceIsNeverOverwrittenAutomatically() {
        val other = LocalDate.of(2022, 2, 2)
        assertNull(plan(t = SharedRecord.Present(other)).together)
        assertNull(plan(t = SharedRecord.Present(commitment)).together)
    }

    @Test fun anUnknownRecordIsLeftAlone() {
        val actions = plan(b = SharedRecord.Unknown, t = SharedRecord.Unknown)
        assertTrue(actions.isEmpty)
    }

    @Test fun theBirthdayRecordFollowsTheProfileWhenTheDayDiffers() {
        assertEquals(birthday, plan(b = SharedRecord.Present(LocalDate.of(1998, 4, 13))).birthday)
        assertNull(plan(b = SharedRecord.Present(birthday)).birthday)
    }

    @Test fun noCommitmentDateMeansNoTogetherSinceIsCreated() {
        assertNull(plan(about = about.copy(commitmentDate = null)).together)
    }

    @Test fun theBirthdayTitleNamesThePersonAndStaysWithinTheLimit() {
        assertEquals("Sharu's birthday", AboutYouSharing.birthdayTitle("Sharu"))
        val long = "x".repeat(40)
        assertTrue(AboutYouSharing.birthdayTitle(long).length <= ImportantDates.MAX_TITLE)
    }
}
