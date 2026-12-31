package com.twofold.app.feature.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.DeleteOutcome
import com.twofold.app.domain.vault.VaultException
import com.twofold.app.domain.vault.VaultItem
import com.twofold.app.domain.vault.VaultProblem
import com.twofold.app.domain.vault.VaultRepository
import com.twofold.app.domain.vault.VaultSecret
import com.twofold.app.domain.vault.VaultStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VaultUiState(
    val status: VaultStatus = VaultStatus.LOADING,
    /** Entries that match the search, newest name order is applied by the screen. */
    val items: List<VaultItem> = emptyList(),
    val totalCount: Int = 0,
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val query: String = "",
    val busy: Boolean = false,
)

/** What the screen needs to show a problem with the typed entry, or nothing when it was saved. */
data class VaultSaveResult(val problemRes: Int?)

@HiltViewModel
class VaultViewModel @Inject constructor(
    private val repository: VaultRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val busy = MutableStateFlow(false)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** One-off messages (string resources) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<VaultUiState> = combine(
        repository.status, repository.observeEntries(), directory.names, holder.space, query,
    ) { status, items, names, space, q ->
        VaultUiState(
            status = status,
            items = items.filter { matches(it, q) },
            totalCount = items.size,
            names = names,
            myUid = space?.uid,
            query = q,
        )
    }.combine(busy) { state, isBusy -> state.copy(busy = isBusy) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultUiState())

    fun setQuery(text: String) = query.update { text }

    /** Creates the vault. [onDone] runs on success. */
    fun setUp(passphrase: String, onDone: () -> Unit = {}) = run(onDone) { repository.setUp(passphrase.toCharArray()) }

    fun unlock(passphrase: String, onDone: () -> Unit = {}) = run(onDone) { repository.unlock(passphrase.toCharArray()) }

    fun lock() = repository.lock()

    fun changePassphrase(old: String, new: String, onDone: () -> Unit) = run(onDone, R.string.vault_passphrase_changed) {
        repository.changePassphrase(old.toCharArray(), new.toCharArray())
    }

    /** Saves a new or changed entry. [onDone] runs only when it was saved. */
    fun save(id: String?, secret: VaultSecret, onDone: () -> Unit) = run(onDone, R.string.vault_saved) {
        repository.save(id, secret).map { }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            repository.delete(id)
                .onSuccess { if (it == DeleteOutcome.DELETED) messageChannel.send(R.string.vault_deleted) }
                .onFailure { messageChannel.send(it.vaultErrorRes()) }
        }
    }

    private fun run(onDone: () -> Unit, successMessage: Int? = null, block: suspend () -> Result<Unit>) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            block()
                .onSuccess {
                    successMessage?.let { messageChannel.send(it) }
                    onDone()
                }
                .onFailure { messageChannel.send(it.vaultErrorRes()) }
            busy.value = false
        }
    }

    private fun matches(item: VaultItem, q: String): Boolean {
        val text = q.trim()
        if (text.isEmpty()) return true
        val s = item.secret ?: return false
        return listOf(s.name, s.username, s.website, s.category).any { it.contains(text, ignoreCase = true) }
    }
}

internal fun Throwable.vaultErrorRes(): Int = when (this) {
    is VaultException.WrongPassphrase -> R.string.vault_error_wrong_passphrase
    is VaultException.WeakPassphrase -> R.string.vault_error_weak_passphrase
    is VaultException.NeedsConnection -> R.string.vault_error_needs_connection
    is VaultException.AlreadySetUp -> R.string.vault_error_already_set_up
    is VaultException.NotAllowed -> R.string.vault_error_not_allowed
    is VaultException.Locked -> R.string.vault_error_locked
    is VaultException.Invalid -> problem.res()
    else -> R.string.vault_error_generic
}

internal fun VaultProblem.res(): Int = when (this) {
    VaultProblem.NameEmpty -> R.string.vault_error_name_empty
    VaultProblem.TooLong -> R.string.vault_error_too_long
    VaultProblem.NothingToSave -> R.string.vault_error_nothing
}
