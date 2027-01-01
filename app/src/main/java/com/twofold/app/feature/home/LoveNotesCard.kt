package com.twofold.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.twofold.app.ui.components.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.model.LoveNoteLogic

/**
 * The love notes card: my partner's note for me (with a heart button), and my own note for them (write, change, remove).
 * Shown only once the partner has joined, because a note needs someone to read it.
 */
@Composable
internal fun LoveNotesCard(
    state: HomeUiState,
    onSave: (String, () -> Unit) -> Unit,
    onDelete: () -> Unit,
    onHeart: (String) -> Unit,
) {
    val partnerUid = state.partnerUid ?: return
    val partner = state.partnerName ?: stringResource(R.string.delete_pending_partner_fallback)
    var editing by rememberSaveable { mutableStateOf(false) }
    val theirs = state.loveNotes.partners
    val mine = state.loveNotes.mine

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.notes_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.notes_one_day),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (theirs != null) {
                Text(
                    text = stringResource(R.string.notes_from, partner),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = theirs.text,
                        style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    val hearted = theirs.heartedAt != null
                    IconButton(onClick = { onHeart(partnerUid) }, enabled = !hearted) {
                        Icon(
                            imageVector = if (hearted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(if (hearted) R.string.notes_hearted else R.string.notes_send_heart),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.notes_none_from, partner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            if (mine != null) {
                Text(
                    text = stringResource(R.string.notes_mine, partner),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = mine.text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (mine.heartedAt != null) {
                    Text(
                        text = stringResource(R.string.notes_partner_hearted, partner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { editing = true }) { Text(stringResource(R.string.notes_change)) }
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.notes_remove)) }
                }
            } else {
                TextButton(onClick = { editing = true }) { Text(stringResource(R.string.notes_write, partner)) }
            }
        }
    }

    if (editing) {
        NoteDialog(
            partner = partner,
            initial = mine?.text.orEmpty(),
            onSave = { text -> onSave(text) { editing = false } },
            onDismiss = { editing = false },
        )
    }
}

@Composable
private fun NoteDialog(partner: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val tooLong = text.trim().length > LoveNoteLogic.MAX_LENGTH
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.notes_dialog_title, partner)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.notes_dialog_hint, partner), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.notes_dialog_label)) },
                    minLines = 3,
                    isError = tooLong,
                    supportingText = { Text("${text.trim().length} / ${LoveNoteLogic.MAX_LENGTH}") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = LoveNoteLogic.validate(text) == null, onClick = { onSave(text) }) {
                Text(stringResource(R.string.notes_send))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
