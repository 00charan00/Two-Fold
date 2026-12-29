package com.twofold.app.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.SessionState
import com.twofold.app.feature.auth.AuthScreen
import com.twofold.app.feature.couple.CoupleOnboardingScreen
import com.twofold.app.feature.couple.InviteScreen
import com.twofold.app.feature.profile.ProfileScreen
import com.twofold.app.ui.components.LoadingScreen

/** Chooses what to show from the current [SessionState]: sign-in, profile, pairing, or the app itself. */
@Composable
fun RootScreen(viewModel: RootViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    when (val session = state) {
        SessionState.Loading -> LoadingScreen()
        SessionState.SignedOut -> AuthScreen()
        is SessionState.NeedsProfile -> ProfileScreen(session.user, onSignOut = viewModel::signOut)
        is SessionState.NeedsCouple -> CoupleOnboardingScreen(session.profile, onSignOut = viewModel::signOut)
        is SessionState.AwaitingPartner ->
            InviteScreen(session.profile, session.couple, onSignOut = viewModel::signOut)
        is SessionState.Paired -> TwoFoldApp(session, onSignOut = viewModel::signOut)
        is SessionState.Error -> SessionErrorScreen(onRetry = viewModel::retry, onSignOut = viewModel::signOut)
    }
}

@Composable
private fun SessionErrorScreen(onRetry: () -> Unit, onSignOut: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.session_error_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.session_error_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onRetry) { Text(stringResource(R.string.common_retry)) }
            TextButton(onClick = onSignOut) { Text(stringResource(R.string.common_sign_out)) }
        }
    }
}
