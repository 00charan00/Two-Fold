package com.twofold.app.feature.more

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.data.backup.AutoBackupOutcome
import com.twofold.app.data.backup.AutoBackupProblem
import com.twofold.app.data.backup.AutoBackupRunner
import com.twofold.app.data.backup.AutoBackupSettings
import com.twofold.app.data.backup.AutoBackupStore
import com.twofold.app.data.backup.AutoBackupWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

@HiltViewModel
class AutoBackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: AutoBackupStore,
    private val runner: AutoBackupRunner,
) : ViewModel() {
    val settings: StateFlow<AutoBackupSettings> = store.settings

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _justSaved = MutableStateFlow<Int?>(null)

    /** How many records the "Back up now" button just saved, until dismissed. */
    val justSaved: StateFlow<Int?> = _justSaved.asStateFlow()

    private fun applyToWorker() = AutoBackupWorker.apply(context, store.settings.value)

    /** The person picked a folder: keep the permission to write to it across restarts, remember it and switch the job on. */
    fun onFolderPicked(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            return
        }
        store.setFolder(uri.toString())
        store.setEnabled(true)
        applyToWorker()
    }

    fun setEnabled(on: Boolean) {
        store.setEnabled(on)
        applyToWorker()
    }

    fun setEveryDays(days: Int) {
        store.setEveryDays(days)
        applyToWorker()
    }

    fun setPassword(password: CharArray) {
        store.setPassword(String(password))
        password.fill('\u0000')
    }

    fun clearPassword() = store.setPassword("")

    fun backupNow() {
        if (_busy.value) return
        _busy.value = true
        _justSaved.value = null
        viewModelScope.launch {
            val outcome = runner.run()
            if (outcome is AutoBackupOutcome.Saved) _justSaved.value = outcome.records
            _busy.value = false
        }
    }

    fun dismissSaved() {
        _justSaved.value = null
    }
}

/** The "Automatic backup" card: pick a folder once, then the phone saves a backup there every day or week. */
@Composable
fun AutoBackupSection(modifier: Modifier = Modifier, viewModel: AutoBackupViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val justSaved by viewModel.justSaved.collectAsStateWithLifecycle()
    var askPassword by rememberSaveable { mutableStateOf(false) }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderPicked(uri)
    }
    val locale = LocalConfiguration.current.locales[0]

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.autobackup_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.autobackup_intro), style = MaterialTheme.typography.bodyMedium)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.autobackup_switch), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = settings.enabled && settings.folder != null,
                    onCheckedChange = { on ->
                        if (on && settings.folder == null) folderLauncher.launch(null) else viewModel.setEnabled(on)
                    },
                )
            }

            Text(
                text = settings.folder?.let { stringResource(R.string.autobackup_folder, folderName(it)) }
                    ?: stringResource(R.string.autobackup_no_folder),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = { folderLauncher.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (settings.folder == null) R.string.autobackup_choose else R.string.autobackup_change))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.everyDays == 1,
                    onClick = { viewModel.setEveryDays(1) },
                    label = { Text(stringResource(R.string.autobackup_daily)) },
                )
                FilterChip(
                    selected = settings.everyDays == WEEK,
                    onClick = { viewModel.setEveryDays(WEEK) },
                    label = { Text(stringResource(R.string.autobackup_weekly)) },
                )
            }

            Text(
                stringResource(if (settings.hasPassword) R.string.autobackup_password_set else R.string.autobackup_password_none),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { askPassword = true }) {
                    Text(stringResource(if (settings.hasPassword) R.string.autobackup_password_change else R.string.autobackup_password_add))
                }
                if (settings.hasPassword) {
                    TextButton(onClick = viewModel::clearPassword) { Text(stringResource(R.string.autobackup_password_remove)) }
                }
            }

            Button(
                onClick = viewModel::backupNow,
                enabled = !busy && settings.enabled && settings.folder != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.autobackup_now)) }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            justSaved?.let { records ->
                Text(stringResource(R.string.backup_saved, records), color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = viewModel::dismissSaved) { Text(stringResource(R.string.common_ok)) }
            }
            settings.lastProblem?.let { problem ->
                Text(stringResource(problem.messageRes()), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            settings.lastSuccessMs?.let { ms ->
                val whenText = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                    .withLocale(locale).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
                Text(
                    stringResource(R.string.autobackup_last, whenText),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.autobackup_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (askPassword) {
        PasswordDialog(
            title = stringResource(R.string.autobackup_password_title),
            message = stringResource(R.string.autobackup_password_body),
            confirmLabel = stringResource(R.string.autobackup_password_save),
            askTwice = true,
            onConfirm = { password ->
                askPassword = false
                viewModel.setPassword(password)
            },
            onCancel = { askPassword = false },
        )
    }
}

private const val WEEK = 7

/** A readable name for the chosen folder: Android's "primary:Backups" is shown as "Internal storage / Backups". */
private fun folderName(uri: String): String = try {
    val id = Uri.decode(DocumentsContract.getTreeDocumentId(Uri.parse(uri)))
    if (id.startsWith("primary:")) "Internal storage / " + id.removePrefix("primary:") else id.replace(":", " / ")
} catch (e: IllegalArgumentException) {
    uri
}

@StringRes
private fun AutoBackupProblem.messageRes(): Int = when (this) {
    AutoBackupProblem.NO_FOLDER -> R.string.autobackup_err_no_folder
    AutoBackupProblem.FOLDER_GONE -> R.string.autobackup_err_folder_gone
    AutoBackupProblem.PASSWORD_LOST -> R.string.autobackup_err_password_lost
    AutoBackupProblem.NO_SPACE -> R.string.autobackup_err_no_space
    AutoBackupProblem.FAILED -> R.string.autobackup_err_failed
}
