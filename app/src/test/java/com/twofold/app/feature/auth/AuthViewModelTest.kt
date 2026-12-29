package com.twofold.app.feature.auth

import com.twofold.app.domain.model.AuthUser
import com.twofold.app.domain.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private class FakeAuth : AuthRepository {
        val user = MutableStateFlow<AuthUser?>(null)
        override val authUser: Flow<AuthUser?> = user
        override suspend fun signIn(email: String, password: String) = Result.success(Unit)
        override suspend fun signUp(email: String, password: String) = Result.success(Unit)
        override suspend fun sendPasswordReset(email: String) = Result.success(Unit)
        override fun signOut() {
            user.value = null
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun form_isWipedOnceSomeoneIsSignedIn_soCredentialsDoNotOutliveTheSession() {
        val auth = FakeAuth()
        val viewModel = AuthViewModel(auth)
        viewModel.onEmailChange("first@example.com")
        viewModel.onPasswordChange("super-secret-1")
        assertEquals("super-secret-1", viewModel.state.value.password)

        auth.user.value = AuthUser("uid-1", "first@example.com")

        assertEquals("", viewModel.state.value.email)
        assertEquals("", viewModel.state.value.password)
        assertFalse(viewModel.state.value.isSignUp)
    }

    @Test
    fun form_staysBlankAfterSigningOut() {
        val auth = FakeAuth()
        val viewModel = AuthViewModel(auth)
        viewModel.onEmailChange("first@example.com")
        viewModel.onPasswordChange("super-secret-1")
        auth.user.value = AuthUser("uid-1", "first@example.com")

        auth.signOut()

        assertEquals("", viewModel.state.value.email)
        assertEquals("", viewModel.state.value.password)
    }
}
