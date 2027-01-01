package com.twofold.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Local, queryable copy of the couple's data. It is a cache of Firestore (the server stays the source of
 * truth), wiped on sign-out. Schemas are exported to `app/schemas`; every change needs a version bump and an
 * explicit migration in `Migrations.kt` (destructive fallback is deliberately not enabled).
 *
 * Version history: 1 = reminders; 2 = + bucket_items; 3 = + trips; 4 = + itinerary_items;
 * 5 = + packing_items, packing_templates; 6 = + expenses, trip_budgets;
 * 7 = + office_patterns, office_exceptions, holidays, leaves; 8 = + places; 9 = places gain scope, ownerUid, plannedOn;
 * 10 = trips.status, itinerary_items.endTime/position, packing_items.category, expenses.notes;
 * 11 = leaves.typeName; 12 = places.mapLink; 13 = + watch_items; 14 = + subscriptions; 15 = + delete_requests; 16 = + important_dates; 17 = + love_notes;
 * 18 = + periods, cycle_settings, weights, heights, medications, medication_logs;
 * 19 = + vault_entries, vault_meta (the encrypted password vault);
 * 20 = cycle_settings.safeDays; 21 = + app_visits (each time someone opens the app, shown to both partners);
 * 22 = leaves.part (half-day leave) + leave_allowances (yearly leave allowance and balance);
 * 23 = + office_schedules (a usual week that starts on a date and can alternate over several weeks, for each quarter).
 */
@Database(
    entities = [
        ReminderEntity::class,
        BucketItemEntity::class,
        TripEntity::class,
        ItineraryItemEntity::class,
        PackingItemEntity::class,
        PackingTemplateEntity::class,
        ExpenseEntity::class,
        TripBudgetEntity::class,
        OfficePatternEntity::class,
        OfficeExceptionEntity::class,
        HolidayEntity::class,
        LeaveEntity::class,
        PlaceEntity::class,
        WatchItemEntity::class,
        SubscriptionEntity::class,
        DeleteRequestEntity::class,
        ImportantDateEntity::class,
        LoveNoteEntity::class,
        PeriodEntity::class,
        CycleSettingsEntity::class,
        WeightEntity::class,
        HeightEntity::class,
        MedicationEntity::class,
        MedicationLogEntity::class,
        VaultEntryEntity::class,
        VaultMetaEntity::class,
        AppVisitEntity::class,
        LeaveAllowanceEntity::class,
        OfficeScheduleEntity::class,
    ],
    version = 23,
    exportSchema = true,
)
abstract class TwoFoldDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun bucketItemDao(): BucketItemDao
    abstract fun tripDao(): TripDao
    abstract fun itineraryItemDao(): ItineraryItemDao
    abstract fun packingItemDao(): PackingItemDao
    abstract fun packingTemplateDao(): PackingTemplateDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun tripBudgetDao(): TripBudgetDao
    abstract fun officePatternDao(): OfficePatternDao
    abstract fun officeExceptionDao(): OfficeExceptionDao
    abstract fun holidayDao(): HolidayDao
    abstract fun leaveDao(): LeaveDao
    abstract fun placeDao(): PlaceDao
    abstract fun watchItemDao(): WatchItemDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun deleteRequestDao(): DeleteRequestDao
    abstract fun importantDateDao(): ImportantDateDao
    abstract fun loveNoteDao(): LoveNoteDao
    abstract fun periodDao(): PeriodDao
    abstract fun cycleSettingsDao(): CycleSettingsDao
    abstract fun weightDao(): WeightDao
    abstract fun heightDao(): HeightDao
    abstract fun medicationDao(): MedicationDao
    abstract fun medicationLogDao(): MedicationLogDao
    abstract fun vaultEntryDao(): VaultEntryDao
    abstract fun vaultMetaDao(): VaultMetaDao
    abstract fun appVisitDao(): AppVisitDao
    abstract fun leaveAllowanceDao(): LeaveAllowanceDao
    abstract fun officeScheduleDao(): OfficeScheduleDao
}
