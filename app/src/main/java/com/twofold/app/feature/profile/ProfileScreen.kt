package com.twofold.app.feature.profile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.AuthUser
import com.twofold.app.ui.components.OnboardingLayout

@Composable
fun ProfileScreen(
    user: AuthUser,
    onSignOut: () -> Unit,
    // Keyed by user so one person's typed name is never shown to the next user of this device.
    viewModel: ProfileViewModel = hiltViewModel(key = user.uid),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    OnboardingLayout(
        title = stringResource(R.string.profile_title),
        subtitle = stringResource(R.string.profile_subtitle),
    ) {
        OutlinedTextField(
            value = state.name,
            onValueChange = viewModel::onNameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.profile_name_label)) },
            singleLine = true,
            enabled = !state.isSaving,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { viewModel.save(user.uid) }),
        )
        AboutYouFields(
            value = state.about,
            lockedGender = null,
            existingTogether = null,
            enabled = !state.isSaving,
            onGender = viewModel::onGender,
            onBirthday = viewModel::onBirthday,
            onCommitment = viewModel::onCommitment,
        )
        state.errorRes?.let {
            Text(text = stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = { viewModel.save(user.uid) },
            enabled = !state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.profile_continue))
            }
        }
        TextButton(onClick = onSignOut) { Text(stringResource(R.string.common_sign_out)) }
    }
}
