package com.twofold.app.feature.more

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.data.backup.BackupException
import com.twofold.app.data.backup.BackupService
import com.twofold.app.data.backup.RestorePlan
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** The result of the last export or restore, shown under the buttons. */
sealed interface BackupMessage {
    data class Exported(val records: Int) : BackupMessage
    data class Restored(val records: Int) : BackupMessage
    data object NothingToAdd : BackupMessage
    data class Failed(@StringRes val messageRes: Int, val detail: String? = null) : BackupMessage
}

data class BackupUiState(
    val busy: Boolean = false,
    val message: BackupMessage? = null,
    /** A checked backup waiting for the person's confirmation. Nothing is written until they confirm. */
    val plan: RestorePlan? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val service: BackupService,
) : ViewModel() {

    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    fun export(uri: Uri) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val result = service.export(uri)
            _state.update {
                it.copy(
                    busy = false,
                    message = result.fold({ s -> BackupMessage.Exported(s.records) }, { e -> failure(e) }),
                )
            }
        }
    }

    /** Reads the chosen file and shows what a restore would do; nothing is changed yet. */
    fun inspect(uri: Uri) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null, plan = null) }
        viewModelScope.launch {
            val result = service.inspect(uri)
            _state.update {
                result.fold(
                    onSuccess = { plan ->
                        if (plan.isEmpty) {
                            it.copy(busy = false, message = BackupMessage.NothingToAdd)
                        } else {
                            it.copy(busy = false, plan = plan)
                        }
                    },
                    onFailure = { e -> it.copy(busy = false, message = failure(e)) },
                )
            }
        }
    }

    fun confirmRestore() {
        val plan = _state.value.plan ?: return
        _state.update { it.copy(plan = null) }
        service.restore(plan).fold(
            onSuccess = { count -> _state.update { it.copy(message = BackupMessage.Restored(count)) } },
            onFailure = { e -> _state.update { it.copy(message = failure(e)) } },
        )
    }

    fun cancelRestore() = _state.update { it.copy(plan = null) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun failure(e: Throwable): BackupMessage.Failed = when (e) {
        is BackupException.NotJson -> BackupMessage.Failed(R.string.backup_err_not_json)
        is BackupException.NotABackup -> BackupMessage.Failed(R.string.backup_err_not_backup)
        is BackupException.TooNew -> BackupMessage.Failed(R.string.backup_err_too_new)
        is BackupException.Unsupported -> BackupMessage.Failed(R.string.backup_err_unsupported)
        is BackupException.TooLarge -> BackupMessage.Failed(R.string.backup_err_too_large)
        is BackupException.Malformed -> BackupMessage.Failed(R.string.backup_err_malformed, e.detail)
        is BackupException.WrongSpace -> BackupMessage.Failed(R.string.backup_err_wrong_space)
        is BackupException.NoActiveSpace -> BackupMessage.Failed(R.string.backup_err_no_space)
        is IOException, is SecurityException -> BackupMessage.Failed(R.string.backup_err_io)
        else -> BackupMessage.Failed(R.string.err_unknown)
    }
}
