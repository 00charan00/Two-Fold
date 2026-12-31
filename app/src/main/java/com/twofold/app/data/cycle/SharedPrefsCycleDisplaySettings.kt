package com.twofold.app.data.cycle

import android.content.Context
import android.content.SharedPreferences
import com.twofold.app.domain.repository.CycleDisplaySettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/** Device-local display settings in SharedPreferences, one key per account. */
@Singleton
class SharedPrefsCycleDisplaySettings @Inject constructor(
    @ApplicationContext context: Context,
) : CycleDisplaySettings {
    private val prefs: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun key(uid: String) = "safe_days_$uid"

    override fun safeDaysEnabled(uid: String): Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed -> if (changed == key(uid)) trySend(read(uid)) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(read(uid))
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    override suspend fun setSafeDaysEnabled(uid: String, enabled: Boolean) {
        prefs.edit().putBoolean(key(uid), enabled).apply()
    }

    private fun read(uid: String) = prefs.getBoolean(key(uid), false)

    private companion object {
        const val FILE = "cycle_display"
    }
}
