package com.twofold.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.twofold.app.R

/**
 * A delete icon for a card or row. Tapping it always asks "Are you sure?" first. When [needsPartner] is true (a shared
 * item) the dialog also says that the partner has to agree; the repository's delete gate then asks them (see
 * `DeleteGate`), so nothing shared disappears on one person's tap alone. [itemName] is read out for screen readers.
 */
@Composable
fun DeleteIconButton(
    itemName: String,
    needsPartner: Boolean,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { asking = true }, modifier = modifier) {
        Icon(
            Icons.Rounded.Delete,
            contentDescription = stringResource(R.string.delete_icon_cd, itemName),
            tint = MaterialTheme.colorScheme.error,
        )
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.delete_confirm_title, itemName)) },
            text = {
                Text(stringResource(if (needsPartner) R.string.delete_confirm_shared else R.string.delete_confirm_personal))
            },
            confirmButton = {
                Button(
                    onClick = {
                        asking = false
                        onConfirm()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(if (needsPartner) R.string.delete_confirm_ask else R.string.common_delete)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}
