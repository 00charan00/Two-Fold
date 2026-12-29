package com.twofold.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Local, queryable copy of the couple's data. It is a cache of Firestore (the server stays the source of
 * truth), wiped on sign-out. Schemas are exported to `app/schemas`; every change needs a version bump and an
 * explicit migration (destructive fallback is deliberately not enabled).
 */
@Database(
    entities = [ReminderEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class TwoFoldDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
}
