package com.twofold.app.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.twofold.app.R

/**
 * Shows [content] and, while the app is locked, covers it completely with a lock screen that asks the phone to confirm the
 * person. The content stays alive underneath (so the place in the app is kept) but is hidden from touch and screen readers.
 */
@Composable
fun AppLockGate(lock: AppLock, activity: FragmentActivity, content: @Composable () -> Unit) {
    val locked by lock.locked.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    var prompting by remember { mutableStateOf(false) }
    var failedOnce by remember { mutableStateOf(false) }
    var userBackedOut by remember { mutableStateOf(false) }

    fun ask() {
        if (prompting) return
        if (!DeviceAuth.isAvailable(context)) {
            // No screen lock on this phone any more: nothing can be asked, so the app lock is switched off, not stuck on.
            lock.disableBecauseNoScreenLock()
            return
        }
        prompting = true
        userBackedOut = false
        DeviceAuth.prompt(
            activity = activity,
            title = resources.getString(R.string.lock_prompt_title),
            subtitle = resources.getString(R.string.lock_prompt_subtitle),
            onSuccess = {
                prompting = false
                failedOnce = false
                lock.unlocked()
            },
            onFailure = { outcome ->
                prompting = false
                when (outcome) {
                    DeviceAuth.Outcome.USER_CANCELLED -> userBackedOut = true
                    DeviceAuth.Outcome.INTERRUPTED -> Unit
                    DeviceAuth.Outcome.FAILED -> failedOnce = true
                }
            },
        )
    }

    // Ask as soon as the lock screen appears, and again whenever the app is brought back while still locked, unless the
    // person just pressed Cancel (the "Unlock" button asks again then, and so does leaving and returning).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, locked) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (locked && !userBackedOut) ask()
                Lifecycle.Event.ON_STOP -> userBackedOut = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(Modifier.fillMaxSize()) {
        Box(if (locked) Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) { content() }
        if (locked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) { /* swallow every touch so nothing underneath can be used */ },
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.lock_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(if (failedOnce) R.string.lock_failed else R.string.lock_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = ::ask) { Text(stringResource(R.string.lock_unlock)) }
                }
            }
        }
    }
}
