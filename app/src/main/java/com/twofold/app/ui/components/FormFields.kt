package com.twofold.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/** A read-only field that opens a picker when tapped. */
@Composable
fun ClickableField(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        OutlinedTextField(value = value, onValueChange = {}, readOnly = true, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Box(
            Modifier
                .matchParentSize()
                // The invisible tap target needs a name, or screen readers cannot announce or use it.
                .semantics { contentDescription = "$label: $value"; role = Role.Button }
                .clickable(onClick = onClick),
        )
    }
}

private object CustomMarker

/**
 * A category dropdown whose last entry is "Custom". Choosing it shows a text field; what is typed belongs to this one item
 * only and is never added to [options]. [customText] is null while a listed option is chosen, and the typed text (possibly
 * empty) while Custom is chosen. [onChange] gets the option to store (always [customValue], the "Other" option, for Custom)
 * and the custom text. A blank custom text is saved as the plain "Other" option.
 */
@Composable
fun <T> CategoryDropdown(
    label: String,
    selected: T,
    customText: String?,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    customValue: T,
    onChange: (option: T, customText: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val customLabel = stringResource(R.string.category_custom)
    val isCustom = customText != null
    androidx.compose.foundation.layout.Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        DropdownField<Any?>(
            label = label,
            value = if (isCustom) customLabel else optionLabel(selected),
            options = options + CustomMarker,
            optionLabel = { option ->
                @Suppress("UNCHECKED_CAST")
                if (option === CustomMarker) customLabel else optionLabel(option as T)
            },
            onSelect = { option ->
                @Suppress("UNCHECKED_CAST")
                if (option === CustomMarker) onChange(customValue, customText ?: "") else onChange(option as T, null)
            },
        )
        if (customText != null) {
            OutlinedTextField(
                value = customText,
                onValueChange = { onChange(customValue, it.take(CUSTOM_CATEGORY_MAX_LENGTH)) },
                label = { Text(stringResource(R.string.category_custom_field)) },
                supportingText = { Text(stringResource(R.string.category_custom_hint, CUSTOM_CATEGORY_MAX_LENGTH)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The longest custom category text (matches the rule in `firestore.rules`). */
const val CUSTOM_CATEGORY_MAX_LENGTH = 30

/** A read-only field that opens a menu of [options] when tapped. */
@Composable
fun <T> DropdownField(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            Modifier
                .matchParentSize()
                .semantics { contentDescription = "$label: $value"; role = Role.Button }
                .clickable { expanded = true },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}
