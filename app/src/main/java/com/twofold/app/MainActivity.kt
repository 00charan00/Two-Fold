package com.twofold.app

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.twofold.app.navigation.RootScreen
import com.twofold.app.security.AppLock
import com.twofold.app.security.AppLockGate
import com.twofold.app.ui.theme.TwoFoldTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A [FragmentActivity] (not just a ComponentActivity) because the system unlock prompt needs one. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject
    lateinit var appLock: AppLock

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // While the app lock is on, the screen must not show up in the recent-apps picture or in screenshots.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                appLock.enabled.collect { on ->
                    if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }
        setContent {
            TwoFoldTheme {
                AppLockGate(lock = appLock, activity = this) { RootScreen() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appLock.onForegrounded(SystemClock.elapsedRealtime())
    }

    override fun onStop() {
        appLock.onBackgrounded(SystemClock.elapsedRealtime())
        super.onStop()
    }
}
