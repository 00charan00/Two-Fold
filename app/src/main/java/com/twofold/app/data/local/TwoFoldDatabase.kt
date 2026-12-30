package com.twofold.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Local, queryable copy of the couple's data. It is a cache of Firestore (the server stays the source of
 * truth), wiped on sign-out. Schemas are exported to `app/schemas`; every change needs a version bump and an
 * explicit migration in `Migrations.kt` (destructive fallback is deliberately not enabled).
 *
 * Version history: 1 = reminders; 2 = + bucket_items; 3 = + trips.
 */
@Database(
    entities = [ReminderEntity::class, BucketItemEntity::class, TripEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class TwoFoldDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun bucketItemDao(): BucketItemDao
    abstract fun tripDao(): TripDao
}
