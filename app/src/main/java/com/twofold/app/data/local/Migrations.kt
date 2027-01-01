package com.twofold.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit migrations. The SQL is copied from the exported schema (`app/schemas/.../<version>.json`) so Room's
 * validation on open passes. Existing data is preserved; the destructive fallback is deliberately not enabled.
 */

/** v1 -> v2: adds the `bucket_items` table (bucket list & wishlist). Reminders are untouched. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bucket_items` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`scope` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                "`description` TEXT NOT NULL, `notes` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                "`priority` TEXT NOT NULL, `targetDate` TEXT, `completed` INTEGER NOT NULL, " +
                "`completedAtMs` INTEGER, `createdBy` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bucket_items_coupleId` ON `bucket_items` (`coupleId`)")
    }
}

/** v2 -> v3: adds the `trips` table (travel planner). Reminders and bucket items are untouched. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `trips` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `destination` TEXT NOT NULL, `startDate` TEXT NOT NULL, " +
                "`endDate` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdBy` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_trips_coupleId` ON `trips` (`coupleId`)")
    }
}

/** v3 -> v4: adds the `itinerary_items` table (travel planner itinerary). Existing tables are untouched. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `itinerary_items` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`tripId` TEXT NOT NULL, `date` TEXT NOT NULL, `time` TEXT, `title` TEXT NOT NULL, " +
                "`place` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdBy` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_itinerary_items_coupleId` ON `itinerary_items` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_itinerary_items_tripId` ON `itinerary_items` (`tripId`)")
    }
}

/** v4 -> v5: adds `packing_items` and `packing_templates` (travel planner packing lists). Existing tables are untouched. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `packing_items` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`tripId` TEXT NOT NULL, `name` TEXT NOT NULL, `packed` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_packing_items_coupleId` ON `packing_items` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_packing_items_tripId` ON `packing_items` (`tripId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `packing_templates` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `itemsText` TEXT NOT NULL, `createdBy` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_packing_templates_coupleId` ON `packing_templates` (`coupleId`)")
    }
}

/** v5 -> v6: adds `expenses` and `trip_budgets` (travel planner budget). Existing tables are untouched. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `expenses` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`tripId` TEXT NOT NULL, `title` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, " +
                "`paidBy` TEXT NOT NULL, `split` TEXT NOT NULL, `category` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                "`createdBy` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_coupleId` ON `expenses` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_tripId` ON `expenses` (`tripId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `trip_budgets` (`tripId` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`currency` TEXT NOT NULL, `budgetMinor` INTEGER, `createdBy` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`tripId`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_trip_budgets_coupleId` ON `trip_budgets` (`coupleId`)")
    }
}

/** v6 -> v7: adds the office schedule tables (patterns, exceptions, holidays, leaves). Existing tables are untouched. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `office_patterns` (`uid` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`mon` TEXT NOT NULL, `tue` TEXT NOT NULL, `wed` TEXT NOT NULL, `thu` TEXT NOT NULL, " +
                "`fri` TEXT NOT NULL, `sat` TEXT NOT NULL, `sun` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`uid`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_patterns_coupleId` ON `office_patterns` (`coupleId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `office_exceptions` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`uid` TEXT NOT NULL, `date` TEXT NOT NULL, `mode` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_exceptions_coupleId` ON `office_exceptions` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_exceptions_uid` ON `office_exceptions` (`uid`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `holidays` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`date` TEXT NOT NULL, `name` TEXT NOT NULL, `createdBy` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_holidays_coupleId` ON `holidays` (`coupleId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `leaves` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `uid` TEXT NOT NULL, " +
                "`startDate` TEXT NOT NULL, `endDate` TEXT NOT NULL, `kind` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_leaves_coupleId` ON `leaves` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_leaves_uid` ON `leaves` (`uid`)")
    }
}

/** v7 -> v8: adds the `places` table (places explorer). Existing tables are untouched. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `places` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `area` TEXT NOT NULL, `address` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, `visitedOn` TEXT, `rating` INTEGER NOT NULL, `favourite` INTEGER NOT NULL, " +
                "`createdBy` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_places_coupleId` ON `places` (`coupleId`)")
    }
}

/**
 * v8 -> v9: places become personal-or-shared and gain a planned visit date. Every existing place was shared, so the new
 * columns default to shared with no owner (the owner of a shared place is not used).
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `places` ADD COLUMN `scope` TEXT NOT NULL DEFAULT 'shared'")
        db.execSQL("ALTER TABLE `places` ADD COLUMN `ownerUid` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `places` ADD COLUMN `plannedOn` TEXT")
    }
}

/**
 * v9 -> v10: the Travel Planner gaps. Trips get a chosen status (older trips read as upcoming, what they showed as),
 * itinerary items get an end time and a position among items at the same time, packing items get a category (older
 * ones are "other") and expenses get notes. Nothing is deleted or rewritten.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `trips` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'upcoming'")
        db.execSQL("ALTER TABLE `itinerary_items` ADD COLUMN `endTime` TEXT")
        db.execSQL("ALTER TABLE `itinerary_items` ADD COLUMN `position` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `packing_items` ADD COLUMN `category` TEXT NOT NULL DEFAULT 'other'")
        db.execSQL("ALTER TABLE `expenses` ADD COLUMN `notes` TEXT NOT NULL DEFAULT ''")
    }
}

/** v10 -> v11: leave can have a custom name ("other" leave such as Maternity). Older leave has none. */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `leaves` ADD COLUMN `typeName` TEXT NOT NULL DEFAULT ''")
    }
}

/** v11 -> v12: a place can have an optional map link. Older places have none. */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `places` ADD COLUMN `mapLink` TEXT NOT NULL DEFAULT ''")
    }
}

/** v12 -> v13: the watchlist (movies, series and other titles). A new table; nothing existing changes. */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `watch_items` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `scope` TEXT NOT NULL, " +
                "`ownerUid` TEXT NOT NULL, `title` TEXT NOT NULL, `type` TEXT NOT NULL, `genre` TEXT NOT NULL, " +
                "`language` TEXT NOT NULL, `platform` TEXT NOT NULL, `releaseYear` INTEGER, `description` TEXT NOT NULL, " +
                "`notes` TEXT NOT NULL, `status` TEXT NOT NULL, `rating` INTEGER NOT NULL, `watchedOn` TEXT, " +
                "`createdBy` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_items_coupleId` ON `watch_items` (`coupleId`)")
    }
}

/** v13 -> v14: subscriptions. A new table; nothing existing changes. */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `subscriptions` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `frequency` TEXT NOT NULL, " +
                "`customEvery` INTEGER NOT NULL, `customUnit` TEXT NOT NULL, `billingAnchor` TEXT NOT NULL, " +
                "`nextBilling` TEXT NOT NULL, `category` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `paidBy` TEXT NOT NULL, " +
                "`notes` TEXT NOT NULL, `status` TEXT NOT NULL, `cancelledOn` TEXT, `lastRenewedOn` TEXT, " +
                "`createdBy` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_subscriptions_coupleId` ON `subscriptions` (`coupleId`)")
    }
}

/** v14 -> v15: requests to delete shared items (both partners must agree). A new table; nothing existing changes. */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `delete_requests` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`itemId` TEXT NOT NULL, `title` TEXT NOT NULL, `requestedBy` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_delete_requests_coupleId` ON `delete_requests` (`coupleId`)")
    }
}

/** v15 -> v16: important dates (together since, anniversaries, birthdays). A new table; nothing existing changes. */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `important_dates` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `date` TEXT NOT NULL, `yearly` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_important_dates_coupleId` ON `important_dates` (`coupleId`)")
    }
}

/** v16 -> v17: love notes (one per partner). A new table; nothing existing changes. */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `love_notes` (`authorUid` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `heartedAtMs` INTEGER, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`authorUid`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_love_notes_coupleId` ON `love_notes` (`coupleId`)")
    }
}

/**
 * v17 -> v18: periods and health records (Floralis integration step 2): periods, her usual cycle length, weights, heights,
 * medications and the taken log. Six new tables; nothing existing changes. Every column name is quoted because `end`
 * and `date` are SQL words.
 */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `periods` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, " +
                "`start` TEXT NOT NULL, `end` TEXT, `flow` TEXT NOT NULL, `spotting` INTEGER NOT NULL, `notes` TEXT NOT NULL, " +
                "`dailyFlow` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_periods_coupleId` ON `periods` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_periods_ownerUid` ON `periods` (`ownerUid`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cycle_settings` (`ownerUid` TEXT NOT NULL, `coupleId` TEXT NOT NULL, " +
                "`avgCycleLength` INTEGER NOT NULL, `avgPeriodLength` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`ownerUid`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cycle_settings_coupleId` ON `cycle_settings` (`coupleId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `weights` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, " +
                "`date` TEXT NOT NULL, `kg` REAL NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_weights_coupleId` ON `weights` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_weights_ownerUid` ON `weights` (`ownerUid`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `heights` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, " +
                "`date` TEXT NOT NULL, `cm` REAL NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_heights_coupleId` ON `heights` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_heights_ownerUid` ON `heights` (`ownerUid`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `medications` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `dosage` TEXT NOT NULL, `time` TEXT NOT NULL, `startDate` TEXT NOT NULL, `endDate` TEXT, " +
                "`repeat` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_medications_coupleId` ON `medications` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_medications_ownerUid` ON `medications` (`ownerUid`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `medication_logs` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, " +
                "`medicationId` TEXT NOT NULL, `date` TEXT NOT NULL, `status` TEXT NOT NULL, `time` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_logs_coupleId` ON `medication_logs` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_logs_ownerUid` ON `medication_logs` (`ownerUid`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_logs_medicationId` ON `medication_logs` (`medicationId`)")
    }
}

/**
 * v18 -> v19: the password vault. Two new tables, nothing existing changes. The stored text is always ciphertext (see
 * `VaultCrypto`); the database never holds a plain password.
 */
val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `vault_entries` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, " +
                "`keyId` TEXT NOT NULL, `cipher` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_entries_coupleId` ON `vault_entries` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_entries_ownerUid` ON `vault_entries` (`ownerUid`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `vault_meta` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `keyId` TEXT NOT NULL, " +
                "`wrappedKey` TEXT NOT NULL, `salt` TEXT NOT NULL, `iv` TEXT NOT NULL, `iterations` INTEGER NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

/** Her safe-days switch moves from this phone's settings into her synced cycle settings (`safeDays`). */
val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `cycle_settings` ADD COLUMN `safeDays` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v20 -> v21: app visits (each time someone opens the app, shown to both partners; never edited, only deleted once expired). */
val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `app_visits` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, " +
                "`visitedAtMs` INTEGER NOT NULL, `pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_app_visits_coupleId` ON `app_visits` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_app_visits_ownerUid` ON `app_visits` (`ownerUid`)")
    }
}

/**
 * v21 -> v22: half-day leave (`leaves.part`, older leave is a full day) and the yearly leave allowance per person
 * (`leave_allowances`). Nothing existing is changed or lost.
 */
val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `leaves` ADD COLUMN `part` TEXT NOT NULL DEFAULT 'full'")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `leave_allowances` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `uid` TEXT NOT NULL, " +
                "`year` INTEGER NOT NULL, `onAnnual` INTEGER NOT NULL, `onCasual` INTEGER NOT NULL, `onSick` INTEGER NOT NULL, " +
                "`onBereavement` INTEGER NOT NULL, `onEarned` INTEGER NOT NULL, `annual` INTEGER NOT NULL, `casual` INTEGER NOT NULL, " +
                "`sick` INTEGER NOT NULL, `bereavement` INTEGER NOT NULL, `earned` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_leave_allowances_coupleId` ON `leave_allowances` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_leave_allowances_uid` ON `leave_allowances` (`uid`)")
    }
}

/** v22 -> v23: a usual week that starts on a date and can alternate over several weeks (`office_schedules`). Nothing existing changes. */
val MIGRATION_22_23 = object : Migration(22, 23) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `office_schedules` (`id` TEXT NOT NULL, `coupleId` TEXT NOT NULL, `uid` TEXT NOT NULL, " +
                "`startDate` TEXT NOT NULL, `repeatWeeks` INTEGER NOT NULL, `anchorWeek` INTEGER NOT NULL, `w1` TEXT NOT NULL, " +
                "`w2` TEXT NOT NULL, `w3` TEXT NOT NULL, `w4` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_schedules_coupleId` ON `office_schedules` (`coupleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_schedules_uid` ON `office_schedules` (`uid`)")
    }
}

/**
 * Schedules get an end date. A schedule saved earlier ends the day before the same person's next schedule starts, or
 * 89 days after its own start (about a quarter) when there is no later one. The usual week is gone: its table is dropped
 * (its data is not converted, by the user's choice).
 */
val MIGRATION_23_24 = object : Migration(23, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `office_schedules` ADD COLUMN `endDate` TEXT NOT NULL DEFAULT ''")
        db.execSQL(
            "UPDATE `office_schedules` SET `endDate` = COALESCE(" +
                "(SELECT date(MIN(s2.`startDate`), '-1 day') FROM `office_schedules` AS s2 " +
                "WHERE s2.`uid` = `office_schedules`.`uid` AND s2.`startDate` > `office_schedules`.`startDate`), " +
                "date(`startDate`, '+89 days'))",
        )
        db.execSQL("DROP TABLE IF EXISTS `office_patterns`")
    }
}

val ALL_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8,
    MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
    MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17,
    MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23,
    MIGRATION_23_24,
)
