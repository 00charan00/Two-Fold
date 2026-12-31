package com.twofold.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R

/**
 * Home card for people who signed up before the About-you step: a friendly nudge, never a block. Disappears once the
 * gender and birthday are saved.
 */
@Composable
fun FinishProfileCard(viewModel: FinishProfileViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (!state.needed) return

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.finish_profile_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.finish_profile_body), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = viewModel::open) { Text(stringResource(R.string.finish_profile_action)) }
        }
    }

    if (state.dialogOpen) {
        AlertDialog(
            onDismissRequest = viewModel::close,
            title = { Text(stringResource(R.string.finish_profile_dialog_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AboutYouFields(
                        value = state.draft,
                        lockedGender = state.savedGender,
                        existingTogether = state.existingTogether,
                        enabled = !state.isSaving,
                        onGender = viewModel::onGender,
                        onBirthday = viewModel::onBirthday,
                        onCommitment = viewModel::onCommitment,
                    )
                    state.errorRes?.let {
                        Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = viewModel::save, enabled = !state.isSaving) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = { TextButton(onClick = viewModel::close) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}
