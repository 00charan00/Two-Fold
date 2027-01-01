package com.twofold.app.feature.vault

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.domain.vault.VaultItem
import com.twofold.app.domain.vault.VaultProblem
import com.twofold.app.domain.vault.VaultSecret
import com.twofold.app.domain.vault.VaultStatus
import com.twofold.app.domain.vault.VaultValidation
import com.twofold.app.security.DeviceAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CLIPBOARD_CLEAR_MS = 30_000L

private tailrec fun Context.findActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The shared password vault, opened from the Explore hub. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: VaultViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = context.resources
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var editing by remember { mutableStateOf<EditTarget?>(null) }
    var confirmDelete by remember { mutableStateOf<VaultItem?>(null) }
    var changingPassphrase by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    // Nothing on this screen may end up in a screenshot or the recent-apps picture.
    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        val alreadySecure = window != null && (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (!alreadySecure) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!alreadySecure) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) }
    }

    /** Runs [action] only after the phone's own PIN, pattern or fingerprint was accepted. */
    fun authenticated(action: () -> Unit) {
        val activity = context.findActivity() ?: return
        if (!DeviceAuth.isAvailable(context)) {
            scope.launch { snackbar.showSnackbar(resources.getString(R.string.vault_needs_screen_lock)) }
            return
        }
        DeviceAuth.prompt(
            activity = activity,
            title = resources.getString(R.string.vault_auth_title),
            subtitle = resources.getString(R.string.vault_auth_subtitle),
            onSuccess = action,
            onFailure = { },
        )
    }

    fun copySecret(label: String, text: String, sensitive: Boolean) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        }
        clipboard.setPrimaryClip(clip)
        scope.launch {
            snackbar.showSnackbar(
                resources.getString(if (sensitive) R.string.vault_copied_password else R.string.vault_copied),
            )
        }
        if (sensitive) {
            scope.launch {
                delay(CLIPBOARD_CLEAR_MS)
                val current = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                if (current == text) clipboard.clearPrimaryClip()
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.vault_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    if (state.status == VaultStatus.UNLOCKED) {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.vault_more))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.vault_lock_here)) },
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    viewModel.lock()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.vault_change_passphrase)) },
                                onClick = {
                                    menuOpen = false
                                    changingPassphrase = true
                                },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (state.status == VaultStatus.UNLOCKED) {
                FloatingActionButton(onClick = { editing = EditTarget(null, VaultSecret("", "", "", "", "", "")) }) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.vault_add))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state.status) {
                VaultStatus.LOADING -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                VaultStatus.NOT_SET_UP -> SetUpPane(busy = state.busy, onSetUp = { viewModel.setUp(it) })
                VaultStatus.LOCKED -> UnlockPane(busy = state.busy, onUnlock = { viewModel.unlock(it) })
                VaultStatus.UNLOCKED -> EntriesPane(
                    items = state.items,
                    totalCount = state.totalCount,
                    names = state.names,
                    myUid = state.myUid,
                    query = state.query,
                    onQuery = viewModel::setQuery,
                    onCopyPlain = { label, text -> copySecret(label, text, sensitive = false) },
                    onCopyPassword = { text -> authenticated { copySecret("password", text, sensitive = true) } },
                    onReveal = ::authenticated,
                    onEdit = { item -> authenticated { editing = EditTarget(item.id, item.secret ?: return@authenticated) } },
                    onDelete = { confirmDelete = it },
                )
            }
        }
    }

    editing?.let { target ->
        EntryDialog(
            initial = target.secret,
            isNew = target.id == null,
            busy = state.busy,
            onDismiss = { editing = null },
            onSave = { secret -> viewModel.save(target.id, secret) { editing = null } },
        )
    }

    confirmDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.vault_delete_title)) },
            text = { Text(stringResource(R.string.vault_delete_body, item.secret?.name.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    viewModel.delete(item.id)
                }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (changingPassphrase) {
        ChangePassphraseDialog(
            busy = state.busy,
            onDismiss = { changingPassphrase = false },
            onChange = { old, new -> viewModel.changePassphrase(old, new) { changingPassphrase = false } },
        )
    }
}

private data class EditTarget(val id: String?, val secret: VaultSecret)

@Composable
private fun SecretField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        supportingText = supporting?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(if (visible) R.string.vault_hide_typing else R.string.vault_show_typing),
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun SetUpPane(busy: Boolean, onSetUp: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val tooShort = first.isNotEmpty() && first.length < com.twofold.app.domain.vault.VaultCrypto.MIN_PASSPHRASE
    val mismatch = second.isNotEmpty() && first != second
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.vault_setup_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.vault_setup_body), style = MaterialTheme.typography.bodyMedium)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Text(
                stringResource(R.string.vault_setup_warning),
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        SecretField(
            value = first,
            onValueChange = { first = it },
            label = stringResource(R.string.vault_passphrase),
            supporting = if (tooShort) stringResource(R.string.vault_error_weak_passphrase) else null,
        )
        SecretField(
            value = second,
            onValueChange = { second = it },
            label = stringResource(R.string.vault_passphrase_repeat),
            supporting = if (mismatch) stringResource(R.string.vault_error_mismatch) else null,
        )
        Button(
            onClick = { onSetUp(first) },
            enabled = !busy && first.length >= com.twofold.app.domain.vault.VaultCrypto.MIN_PASSPHRASE && first == second,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(if (busy) R.string.vault_working else R.string.vault_setup_button)) }
    }
}

@Composable
private fun UnlockPane(busy: Boolean, onUnlock: (String) -> Unit) {
    var passphrase by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.vault_unlock_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.vault_unlock_body), style = MaterialTheme.typography.bodyMedium)
        SecretField(value = passphrase, onValueChange = { passphrase = it }, label = stringResource(R.string.vault_passphrase))
        Button(
            onClick = { onUnlock(passphrase) },
            enabled = !busy && passphrase.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(if (busy) R.string.vault_working else R.string.vault_unlock_button)) }
    }
}

@Composable
private fun EntriesPane(
    items: List<VaultItem>,
    totalCount: Int,
    names: Map<String, String>,
    myUid: String?,
    query: String,
    onQuery: (String) -> Unit,
    onCopyPlain: (String, String) -> Unit,
    onCopyPassword: (String) -> Unit,
    onReveal: (() -> Unit) -> Unit,
    onEdit: (VaultItem) -> Unit,
    onDelete: (VaultItem) -> Unit,
) {
    val sorted = remember(items, myUid) {
        items.sortedWith(compareBy<VaultItem> { it.ownerUid != myUid }.thenBy { it.secret?.name?.lowercase().orEmpty() })
    }
    Column(Modifier.fillMaxSize()) {
        if (totalCount > 0) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                label = { Text(stringResource(R.string.vault_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (sorted.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(if (totalCount == 0) R.string.vault_empty else R.string.vault_no_match),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(sorted, key = { it.id }) { item ->
                    val mine = item.ownerUid == myUid
                    EntryCard(
                        item = item,
                        ownerLabel = if (mine) {
                            stringResource(R.string.vault_owner_you)
                        } else {
                            stringResource(R.string.vault_owner_partner, names[item.ownerUid] ?: stringResource(R.string.vault_partner_fallback))
                        },
                        mine = mine,
                        onCopyPlain = onCopyPlain,
                        onCopyPassword = onCopyPassword,
                        onReveal = onReveal,
                        onEdit = { onEdit(item) },
                        onDelete = { onDelete(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EntryCard(
    item: VaultItem,
    ownerLabel: String,
    mine: Boolean,
    onCopyPlain: (String, String) -> Unit,
    onCopyPassword: (String) -> Unit,
    onReveal: (() -> Unit) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val secret = item.secret
    var revealed by remember { mutableStateOf(false) }
    // Hide the password again whenever the entry changes.
    LaunchedEffect(item.updatedAt) { revealed = false }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (secret == null) {
                Text(stringResource(R.string.vault_cannot_open), style = MaterialTheme.typography.bodyMedium)
                Text(ownerLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(secret.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOf(ownerLabel, secret.category).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (mine) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.vault_edit))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.vault_delete))
                    }
                }
            }
            if (secret.username.isNotBlank()) {
                CopyRow(secret.username, stringResource(R.string.vault_copy_username)) {
                    onCopyPlain("username", secret.username)
                }
            }
            if (secret.password.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (revealed) secret.password else "••••••••",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { if (revealed) revealed = false else onReveal { revealed = true } }) {
                        Icon(
                            if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(if (revealed) R.string.vault_hide else R.string.vault_show),
                        )
                    }
                    IconButton(onClick = { onCopyPassword(secret.password) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.vault_copy_password))
                    }
                }
            }
            if (secret.website.isNotBlank()) {
                Text(secret.website, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (secret.note.isNotBlank()) {
                Text(secret.note, style = MaterialTheme.typography.bodyMedium)
            }
            if (item.pendingSync) {
                Text(
                    stringResource(R.string.vault_waiting_sync),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CopyRow(text: String, description: String, onCopy: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onCopy) { Icon(Icons.Rounded.ContentCopy, contentDescription = description) }
    }
}

@Composable
private fun EntryDialog(
    initial: VaultSecret,
    isNew: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (VaultSecret) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var website by remember { mutableStateOf(initial.website) }
    var category by remember { mutableStateOf(initial.category) }
    var note by remember { mutableStateOf(initial.note) }
    val secret = VaultSecret(name.trim(), username.trim(), password, website.trim(), category.trim(), note.trim())
    val problem = VaultValidation.problem(secret)
    val suggestions = listOf(
        stringResource(R.string.vault_cat_email),
        stringResource(R.string.vault_cat_bank),
        stringResource(R.string.vault_cat_shopping),
        stringResource(R.string.vault_cat_social),
        stringResource(R.string.vault_cat_streaming),
        stringResource(R.string.vault_cat_work),
        stringResource(R.string.vault_cat_other),
    )
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (isNew) R.string.vault_new_title else R.string.vault_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(stringResource(R.string.vault_field_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username, onValueChange = { username = it }, singleLine = true,
                    label = { Text(stringResource(R.string.vault_field_username)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                SecretField(value = password, onValueChange = { password = it }, label = stringResource(R.string.vault_field_password))
                OutlinedTextField(
                    value = website, onValueChange = { website = it }, singleLine = true,
                    label = { Text(stringResource(R.string.vault_field_website)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = category, onValueChange = { category = it }, singleLine = true,
                    label = { Text(stringResource(R.string.vault_field_category)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { option ->
                        androidx.compose.material3.AssistChip(onClick = { category = option }, label = { Text(option) })
                    }
                }
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text(stringResource(R.string.vault_field_note)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (problem == VaultProblem.TooLong) {
                    Text(stringResource(R.string.vault_error_too_long), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(secret) }, enabled = !busy && problem == null) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun ChangePassphraseDialog(busy: Boolean, onDismiss: () -> Unit, onChange: (String, String) -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val valid = old.isNotEmpty() &&
        new.length >= com.twofold.app.domain.vault.VaultCrypto.MIN_PASSPHRASE && new == again
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.vault_change_passphrase)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.vault_change_body), style = MaterialTheme.typography.bodyMedium)
                SecretField(old, { old = it }, stringResource(R.string.vault_passphrase_current))
                SecretField(new, { new = it }, stringResource(R.string.vault_passphrase_new))
                SecretField(
                    again, { again = it }, stringResource(R.string.vault_passphrase_repeat),
                    supporting = if (again.isNotEmpty() && new != again) stringResource(R.string.vault_error_mismatch) else null,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onChange(old, new) }, enabled = !busy && valid) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.common_cancel)) } },
    )
}
