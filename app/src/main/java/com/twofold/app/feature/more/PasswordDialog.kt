package com.twofold.app.feature.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.twofold.app.R

/** The shortest password the app accepts for a new backup password. */
internal const val MIN_BACKUP_PASSWORD = 6

/**
 * Asks for a backup password. With [askTwice] (setting a new one) it needs the same password typed twice and at least
 * [MIN_BACKUP_PASSWORD] characters; without it (opening a protected file) any non-empty text is passed on. With [allowSkip]
 * a button gives an empty password, meaning "no password".
 */
@Composable
internal fun PasswordDialog(
    title: String,
    message: String,
    confirmLabel: String,
    askTwice: Boolean,
    wrong: Boolean = false,
    skipLabel: String? = null,
    onConfirm: (CharArray) -> Unit,
    onSkip: () -> Unit = {},
    onCancel: () -> Unit,
) {
    var first by rememberSaveable { mutableStateOf("") }
    var second by rememberSaveable { mutableStateOf("") }
    val tooShort = askTwice && first.isNotEmpty() && first.length < MIN_BACKUP_PASSWORD
    val mismatch = askTwice && second.isNotEmpty() && first != second
    val valid = first.isNotEmpty() && !tooShort && (!askTwice || first == second)
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = it },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = wrong || tooShort,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (askTwice) {
                    OutlinedTextField(
                        value = second,
                        onValueChange = { second = it },
                        label = { Text(stringResource(R.string.backup_password_again)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = mismatch,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                when {
                    wrong -> Text(stringResource(R.string.backup_password_wrong), color = MaterialTheme.colorScheme.error)
                    tooShort -> Text(stringResource(R.string.backup_password_short, MIN_BACKUP_PASSWORD), color = MaterialTheme.colorScheme.error)
                    mismatch -> Text(stringResource(R.string.backup_password_mismatch), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(first.toCharArray()) }, enabled = valid) { Text(confirmLabel) } },
        dismissButton = {
            Column {
                if (skipLabel != null) TextButton(onClick = onSkip) { Text(skipLabel) }
                TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
            }
        },
    )
}
