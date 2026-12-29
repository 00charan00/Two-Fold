package com.twofold.app.core.sync

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers which couple space and user the local database belongs to, so it is only wiped when that really
 * changes (sign-out, a different account) and not on every app start.
 */
@Singleton
class ActiveSpaceStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("active_space", Context.MODE_PRIVATE)

    /** Null when the local database holds no user data. */
    fun current(): ActiveSpace? {
        val coupleId = prefs.getString(KEY_COUPLE, null) ?: return null
        val uid = prefs.getString(KEY_UID, null) ?: return null
        return ActiveSpace(coupleId, uid)
    }

    fun save(space: ActiveSpace?) {
        prefs.edit().apply {
            if (space == null) {
                remove(KEY_COUPLE).remove(KEY_UID)
            } else {
                putString(KEY_COUPLE, space.coupleId).putString(KEY_UID, space.uid)
            }
        }.apply()
    }

    private companion object {
        const val KEY_COUPLE = "coupleId"
        const val KEY_UID = "uid"
    }
}
