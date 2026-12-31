package com.twofold.app.data.vault

import android.content.Context
import com.twofold.app.data.backup.SecretBox
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the vault key on this phone after the passphrase has been typed once, so it is not asked for again. The key is
 * encrypted with a key that never leaves the Android Keystore ([SecretBox]), and filed under the person's uid and the key's
 * id, so someone else signing in on this phone never finds it.
 */
@Singleton
class VaultKeyStore @Inject constructor(
    @ApplicationContext context: Context,
    private val secrets: SecretBox,
) {
    private val prefs = context.getSharedPreferences("vault_keys", Context.MODE_PRIVATE)

    private val _changes = MutableStateFlow(0)

    /** Counts up whenever a key is saved or removed, so screens can re-check. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    private fun name(uid: String, keyId: String) = "$uid|$keyId"

    fun load(uid: String, keyId: String): ByteArray? {
        val sealed = prefs.getString(name(uid, keyId), null) ?: return null
        val text = secrets.open(sealed) ?: return null
        return try {
            Base64.getDecoder().decode(text)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    fun save(uid: String, keyId: String, key: ByteArray) {
        prefs.edit().putString(name(uid, keyId), secrets.seal(Base64.getEncoder().encodeToString(key))).apply()
        _changes.value += 1
    }

    /** Forgets every key this person has on this phone. */
    fun clear(uid: String) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("$uid|") }.forEach(editor::remove)
        editor.apply()
        _changes.value += 1
    }
}
