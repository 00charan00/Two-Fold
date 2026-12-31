package com.twofold.app.data.session

import com.twofold.app.domain.model.AuthUser
import com.twofold.app.domain.model.Couple
import com.twofold.app.domain.model.CoupleSnapshot
import com.twofold.app.domain.model.Invite
import com.twofold.app.domain.model.Member
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.domain.repository.AuthRepository
import com.twofold.app.domain.repository.CoupleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultSessionRepositoryTest {

    private val alice = AuthUser("alice", "a@example.com")
    private val aliceMember = Member("alice", "Alice")
    private val bobMember = Member("bob", "Bob")

    private class FakeAuth(initial: AuthUser?) : AuthRepository {
        val user = MutableStateFlow(initial)
        override val authUser: Flow<AuthUser?> = user
        override suspend fun signIn(email: String, password: String) = Result.success(Unit)
        override suspend fun signUp(email: String, password: String) = Result.success(Unit)
        override suspend fun sendPasswordReset(email: String) = Result.success(Unit)
        override fun signOut() {
            user.value = null
        }
    }

    private class FakeCouples(
        val profile: UserProfile?,
        val snapshot: CoupleSnapshot?,
    ) : CoupleRepository {
        override fun observeProfile(uid: String): Flow<UserProfile?> = flow { emit(profile) }
        override fun observeCouple(coupleId: String): Flow<CoupleSnapshot?> = flow { emit(snapshot) }
        override suspend fun createProfile(uid: String, displayName: String, about: com.twofold.app.domain.model.AboutYou) = Result.success(Unit)
        override suspend fun saveAbout(uid: String, coupleId: String?, about: com.twofold.app.domain.model.AboutYou) = Result.success(Unit)
        override suspend fun createCouple(uid: String, displayName: String) = Result.success("c1")
        override suspend fun createInvite(uid: String, coupleId: String): Result<Invite> = error("unused")
        override suspend fun findActiveInvite(uid: String): Result<Invite?> = Result.success(null)
        override suspend fun joinCouple(uid: String, displayName: String, rawCode: String) = Result.success(Unit)
    }

    private suspend fun sessionOf(auth: AuthRepository, couples: CoupleRepository): SessionState =
        DefaultSessionRepository(auth, couples).session.first { it != SessionState.Loading }

    private fun snapshot(vararg members: Member) =
        CoupleSnapshot(Couple("c1", "alice", members.map { it.uid }), members.toList())

    @Test
    fun signedOut_whenThereIsNoUser() = runTest {
        assertEquals(SessionState.SignedOut, sessionOf(FakeAuth(null), FakeCouples(null, null)))
    }

    @Test
    fun needsProfile_whenProfileDocumentIsMissing() = runTest {
        val state = sessionOf(FakeAuth(alice), FakeCouples(profile = null, snapshot = null))
        assertEquals(SessionState.NeedsProfile(alice), state)
    }

    @Test
    fun needsCouple_whenProfileHasNoCouple() = runTest {
        val profile = UserProfile("alice", "Alice", coupleId = null)
        assertEquals(SessionState.NeedsCouple(profile), sessionOf(FakeAuth(alice), FakeCouples(profile, null)))
    }

    @Test
    fun awaitingPartner_whenOnlyOneMemberExists() = runTest {
        val profile = UserProfile("alice", "Alice", "c1")
        val state = sessionOf(FakeAuth(alice), FakeCouples(profile, snapshot(aliceMember)))
        assertTrue(state is SessionState.AwaitingPartner)
        assertEquals(aliceMember, (state as SessionState.AwaitingPartner).me)
    }

    @Test
    fun paired_whenBothMembersExist_andIdentifiesThePartner() = runTest {
        val profile = UserProfile("alice", "Alice", "c1")
        val state = sessionOf(FakeAuth(alice), FakeCouples(profile, snapshot(aliceMember, bobMember)))
        assertTrue(state is SessionState.Paired)
        state as SessionState.Paired
        assertEquals(aliceMember, state.me)
        assertEquals(bobMember, state.partner)
    }

    @Test
    fun loading_whenOwnMemberDocumentIsNotVisibleYet() {
        val profile = UserProfile("alice", "Alice", "c1")
        assertEquals(SessionState.Loading, DefaultSessionRepository.stateFor(profile, snapshot(bobMember)))
    }

    @Test
    fun error_whenCoupleDocumentIsUnreadable() {
        val profile = UserProfile("alice", "Alice", "c1")
        assertTrue(DefaultSessionRepository.stateFor(profile, null) is SessionState.Error)
    }

    @Test
    fun signingOut_returnsToSignedOut() = runTest {
        val auth = FakeAuth(alice)
        val repo = DefaultSessionRepository(auth, FakeCouples(UserProfile("alice", "Alice", null), null))
        assertTrue(repo.session.first { it != SessionState.Loading } is SessionState.NeedsCouple)
        auth.signOut()
        assertEquals(SessionState.SignedOut, repo.session.first { it != SessionState.Loading })
    }
}
