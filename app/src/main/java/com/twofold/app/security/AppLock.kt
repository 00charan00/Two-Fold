package com.twofold.app.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The whole-app lock. It uses the phone's own screen lock (PIN, pattern, password or fingerprint), so there is no second
 * code to remember. It is off until the person turns it on, and the choice is per phone (it is not shared with the partner).
 *
 * The app is locked when it starts, and again when it comes back after being away longer than the grace time of
 * [LockPolicy]. Quick trips to a file picker or another app do not lock it.
 */
@Singleton
class AppLock @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE)
    private val policy = LockPolicy(graceMs = GRACE_MS)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /** Starts true when the lock is on: a fresh start of the app always asks first. */
    private val _locked = MutableStateFlow(_enabled.value)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        _enabled.value = on
        // Turning it on happens from inside the app, after the person proved who they are: do not ask again at once.
        _locked.value = false
    }

    fun unlocked() {
        _locked.value = false
    }

    fun onBackgrounded(nowMs: Long) {
        if (_enabled.value) policy.onBackgrounded(nowMs)
    }

    fun onForegrounded(nowMs: Long) {
        if (_enabled.value && policy.shouldLockOnReturn(nowMs)) _locked.value = true
    }

    /** The phone no longer has a screen lock, so it cannot be asked: switch the app lock off instead of locking people out. */
    fun disableBecauseNoScreenLock() = setEnabled(false)

    companion object {
        const val GRACE_MS = 60_000L
        private const val KEY_ENABLED = "enabled"
    }
}
