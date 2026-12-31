package com.twofold.app.feature.more

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twofold.app.R
import com.twofold.app.security.AppLock
import com.twofold.app.security.DeviceAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AppLockViewModel @Inject constructor(val lock: AppLock) : ViewModel()

private tailrec fun Context.findActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The "App lock" card of the More tab: one switch, protected by the phone's own screen lock. */
@Composable
fun AppLockSection(modifier: Modifier = Modifier, viewModel: AppLockViewModel = hiltViewModel()) {
    val enabled by viewModel.lock.enabled.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    var message by remember { mutableIntStateOf(0) }

    /** Turning the lock on or off needs the phone's screen lock too, so a borrowed unlocked phone cannot change it. */
    fun change(on: Boolean) {
        message = 0
        val activity = context.findActivity() ?: return
        if (!DeviceAuth.isAvailable(context)) {
            message = R.string.applock_no_screen_lock
            return
        }
        DeviceAuth.prompt(
            activity = activity,
            title = resources.getString(if (on) R.string.applock_confirm_on else R.string.applock_confirm_off),
            subtitle = resources.getString(R.string.lock_prompt_subtitle),
            onSuccess = { viewModel.lock.setEnabled(on) },
            onFailure = { },
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.applock_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.applock_intro), style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.applock_switch), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = enabled, onCheckedChange = ::change)
            }
            if (message != 0) {
                Text(stringResource(message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                stringResource(R.string.applock_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
