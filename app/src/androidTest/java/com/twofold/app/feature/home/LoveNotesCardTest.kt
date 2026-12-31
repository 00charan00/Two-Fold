package com.twofold.app.feature.home

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.twofold.app.domain.model.LoveNote
import com.twofold.app.domain.model.LoveNotes
import com.twofold.app.ui.theme.TwoFoldTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Screen test of the love-notes card on Home, on a real (emulated) screen, with no network or database. */
@RunWith(AndroidJUnit4::class)
class LoveNotesCardTest {

    @get:Rule
    val compose = createComposeRule()

    private fun note(author: String, text: String, hearted: Boolean = false) =
        LoveNote(author, text, Instant.EPOCH, Instant.EPOCH, if (hearted) Instant.EPOCH else null, pendingSync = false)

    private fun state(mine: LoveNote? = null, theirs: LoveNote? = null, partnerUid: String? = "bob") = HomeUiState(
        partnerName = "Bob",
        partnerUid = partnerUid,
        loveNotes = LoveNotes(mine = mine, partners = theirs),
        isLoading = false,
    )

    private fun show(
        state: HomeUiState,
        onHeart: (String) -> Unit = {},
        onDelete: () -> Unit = {},
    ) = compose.setContent {
        TwoFoldTheme { LoveNotesCard(state, onSave = { _, _ -> }, onDelete = onDelete, onHeart = onHeart) }
    }

    @Test
    fun withoutAPartner_theCardIsNotShown() {
        show(state(partnerUid = null))
        compose.onNodeWithText("Love notes").assertDoesNotExist()
    }

    @Test
    fun withNoNotes_itInvitesYouToWriteOne() {
        show(state())
        compose.onNodeWithText("Love notes").assertExists()
        compose.onNodeWithText("No note from Bob right now.").assertExists()
        compose.onNodeWithText("Leave a note for Bob").assertExists()
    }

    @Test
    fun thePartnersNote_isShown_andTheHeartSendsItBack() {
        var hearted: String? = null
        show(state(theirs = note("bob", "Miss you")), onHeart = { hearted = it })

        compose.onNodeWithText("Miss you").assertExists()
        compose.onNodeWithContentDescription("Send a heart back").assertIsEnabled().performClick()

        assertEquals("bob", hearted)
    }

    @Test
    fun anAlreadyHeartedNote_cannotBeHeartedAgain() {
        show(state(theirs = note("bob", "Miss you", hearted = true)))
        compose.onNodeWithContentDescription("You sent a heart").assertIsNotEnabled()
    }

    @Test
    fun myOwnNote_showsWhenThePartnerSentAHeart_andCanBeRemoved() {
        var removed = false
        show(state(mine = note("alice", "Dinner tonight?", hearted = true)), onDelete = { removed = true })

        compose.onNodeWithText("Dinner tonight?").assertExists()
        compose.onNodeWithText("Bob sent you a heart for this").assertExists()
        compose.onNodeWithText("Remove").performClick()

        assertEquals(true, removed)
    }

    @Test
    fun writingANote_opensTheDialog_andSendIsOffUntilThereIsText() {
        show(state())
        compose.onNodeWithText("Leave a note for Bob").performClick()

        compose.onNodeWithText("A note for Bob").assertExists()
        compose.onNodeWithText("Send").assertIsNotEnabled()
    }
}
