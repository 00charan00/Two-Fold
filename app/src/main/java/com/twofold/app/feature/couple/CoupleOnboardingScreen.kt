package com.twofold.app.feature.couple

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.ui.components.OnboardingLayout

@Composable
fun CoupleOnboardingScreen(
    profile: UserProfile,
    onSignOut: () -> Unit,
    viewModel: CoupleOnboardingViewModel = hiltViewModel(key = profile.uid),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    OnboardingLayout(
        title = stringResource(R.string.couple_title),
        subtitle = stringResource(R.string.couple_subtitle),
    ) {
        OptionCard(
            title = stringResource(R.string.couple_create_title),
            body = stringResource(R.string.couple_create_body),
        ) {
            Button(
                onClick = { viewModel.createSpace(profile) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.couple_create_action)) }
        }

        OptionCard(
            title = stringResource(R.string.couple_join_title),
            body = stringResource(R.string.couple_join_body),
        ) {
            OutlinedTextField(
                value = state.code,
                onValueChange = viewModel::onCodeChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.couple_code_label)) },
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                enabled = !state.isBusy,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { viewModel.join(profile) }),
            )
            OutlinedButton(
                onClick = { viewModel.join(profile) },
                enabled = !state.isBusy && state.code.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.couple_join_action)) }
        }

        state.errorRes?.let {
            Text(text = stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        TextButton(onClick = onSignOut) { Text(stringResource(R.string.common_sign_out)) }
    }
}

@Composable
private fun OptionCard(title: String, body: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(text = body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
