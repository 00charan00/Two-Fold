package com.twofold.app.core.di

import android.content.Context
import androidx.room.Room
import com.twofold.app.core.sync.PendingChangeSource
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.ALL_MIGRATIONS
import com.twofold.app.data.local.BucketItemDao
import com.twofold.app.data.local.DeleteRequestDao
import com.twofold.app.data.local.ExpenseDao
import com.twofold.app.data.local.HolidayDao
import com.twofold.app.data.local.LeaveDao
import com.twofold.app.data.local.OfficeExceptionDao
import com.twofold.app.data.local.OfficePatternDao
import com.twofold.app.data.local.ItineraryItemDao
import com.twofold.app.data.local.PackingItemDao
import com.twofold.app.data.local.PackingTemplateDao
import com.twofold.app.data.local.ReminderDao
import com.twofold.app.data.local.PlaceDao
import com.twofold.app.data.local.SubscriptionDao
import com.twofold.app.data.local.WatchItemDao
import com.twofold.app.data.local.TripBudgetDao
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.local.TwoFoldDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock
import javax.inject.Qualifier
import javax.inject.Singleton

/** A scope that lives as long as the process; for work that must outlive any screen (e.g. awaiting sync). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    // Uses the device's time zone (recurrence and "today" are calendar concepts); instants are still UTC.
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TwoFoldDatabase =
        Room.databaseBuilder(context, TwoFoldDatabase::class.java, "twofold.db")
            .addMigrations(*ALL_MIGRATIONS)
            .build()

    @Provides
    fun provideReminderDao(db: TwoFoldDatabase): ReminderDao = db.reminderDao()

    @Provides
    fun provideBucketItemDao(db: TwoFoldDatabase): BucketItemDao = db.bucketItemDao()

    @Provides
    fun provideTripDao(db: TwoFoldDatabase): TripDao = db.tripDao()

    @Provides
    fun provideItineraryItemDao(db: TwoFoldDatabase): ItineraryItemDao = db.itineraryItemDao()

    @Provides
    fun providePackingItemDao(db: TwoFoldDatabase): PackingItemDao = db.packingItemDao()

    @Provides
    fun provideExpenseDao(db: TwoFoldDatabase): ExpenseDao = db.expenseDao()

    @Provides
    fun provideTripBudgetDao(db: TwoFoldDatabase): TripBudgetDao = db.tripBudgetDao()

    @Provides
    fun providePackingTemplateDao(db: TwoFoldDatabase): PackingTemplateDao = db.packingTemplateDao()

    @Provides
    fun provideOfficePatternDao(db: TwoFoldDatabase): OfficePatternDao = db.officePatternDao()

    @Provides
    fun provideOfficeExceptionDao(db: TwoFoldDatabase): OfficeExceptionDao = db.officeExceptionDao()

    @Provides
    fun provideHolidayDao(db: TwoFoldDatabase): HolidayDao = db.holidayDao()

    @Provides
    fun provideLeaveDao(db: TwoFoldDatabase): LeaveDao = db.leaveDao()

    @Provides
    fun provideOfficeScheduleDao(db: TwoFoldDatabase): com.twofold.app.data.local.OfficeScheduleDao = db.officeScheduleDao()

    @Provides
    @IntoSet
    fun provideOfficeSchedulePendingSource(dao: com.twofold.app.data.local.OfficeScheduleDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    fun provideLeaveAllowanceDao(db: TwoFoldDatabase): com.twofold.app.data.local.LeaveAllowanceDao = db.leaveAllowanceDao()

    @Provides
    @IntoSet
    fun provideLeaveAllowancePendingSource(dao: com.twofold.app.data.local.LeaveAllowanceDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    fun providePlaceDao(db: TwoFoldDatabase): PlaceDao = db.placeDao()

    @Provides
    fun provideWatchItemDao(db: TwoFoldDatabase): WatchItemDao = db.watchItemDao()

    @Provides
    fun provideSubscriptionDao(db: TwoFoldDatabase): SubscriptionDao = db.subscriptionDao()

    @Provides
    fun provideDeleteRequestDao(db: TwoFoldDatabase): DeleteRequestDao = db.deleteRequestDao()

    @Provides
    fun provideLoveNoteDao(db: TwoFoldDatabase): com.twofold.app.data.local.LoveNoteDao = db.loveNoteDao()

    @Provides
    @IntoSet
    fun provideLoveNotePendingSource(dao: com.twofold.app.data.local.LoveNoteDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    fun provideAppVisitDao(db: TwoFoldDatabase): com.twofold.app.data.local.AppVisitDao = db.appVisitDao()

    @Provides
    @IntoSet
    fun provideAppVisitPendingSource(dao: com.twofold.app.data.local.AppVisitDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    fun provideImportantDateDao(db: TwoFoldDatabase): com.twofold.app.data.local.ImportantDateDao = db.importantDateDao()

    @Provides
    @IntoSet
    fun provideImportantDatePendingSource(dao: com.twofold.app.data.local.ImportantDateDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    // Periods and health records (Floralis integration): a DAO and a pending-change counter for each table.
    @Provides
    fun providePeriodDao(db: TwoFoldDatabase): com.twofold.app.data.local.PeriodDao = db.periodDao()

    @Provides
    fun provideCycleSettingsDao(db: TwoFoldDatabase): com.twofold.app.data.local.CycleSettingsDao = db.cycleSettingsDao()

    @Provides
    fun provideWeightDao(db: TwoFoldDatabase): com.twofold.app.data.local.WeightDao = db.weightDao()

    @Provides
    fun provideHeightDao(db: TwoFoldDatabase): com.twofold.app.data.local.HeightDao = db.heightDao()

    @Provides
    fun provideMedicationDao(db: TwoFoldDatabase): com.twofold.app.data.local.MedicationDao = db.medicationDao()

    @Provides
    fun provideMedicationLogDao(db: TwoFoldDatabase): com.twofold.app.data.local.MedicationLogDao = db.medicationLogDao()

    @Provides
    @IntoSet
    fun providePeriodPendingSource(dao: com.twofold.app.data.local.PeriodDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideCycleSettingsPendingSource(dao: com.twofold.app.data.local.CycleSettingsDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideWeightPendingSource(dao: com.twofold.app.data.local.WeightDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideHeightPendingSource(dao: com.twofold.app.data.local.HeightDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideMedicationPendingSource(dao: com.twofold.app.data.local.MedicationDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideMedicationLogPendingSource(dao: com.twofold.app.data.local.MedicationLogDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    // The password vault (encrypted entries and the locked vault key).
    @Provides
    fun provideVaultEntryDao(db: TwoFoldDatabase): com.twofold.app.data.local.VaultEntryDao = db.vaultEntryDao()

    @Provides
    fun provideVaultMetaDao(db: TwoFoldDatabase): com.twofold.app.data.local.VaultMetaDao = db.vaultMetaDao()

    @Provides
    @IntoSet
    fun provideVaultEntryPendingSource(dao: com.twofold.app.data.local.VaultEntryDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideVaultMetaPendingSource(dao: com.twofold.app.data.local.VaultMetaDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideDeleteRequestPendingSource(dao: DeleteRequestDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @Singleton
    fun provideWriteTracker(reporter: SyncReporter, @ApplicationScope scope: CoroutineScope): WriteTracker =
        WriteTracker(reporter, scope)

    // Each module with local data registers how to count its unconfirmed changes (see PendingChangeSource).
    @Provides
    @IntoSet
    fun provideBucketPendingSource(dao: BucketItemDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideExpensePendingSource(dao: ExpenseDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideBudgetPendingSource(dao: TripBudgetDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun providePackingPendingSource(dao: PackingItemDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideTemplatePendingSource(dao: PackingTemplateDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideOfficePatternPendingSource(dao: OfficePatternDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideOfficeExceptionPendingSource(dao: OfficeExceptionDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideHolidayPendingSource(dao: HolidayDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideLeavePendingSource(dao: LeaveDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideItineraryPendingSource(dao: ItineraryItemDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideTripPendingSource(dao: TripDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun providePlacePendingSource(dao: PlaceDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideWatchPendingSource(dao: WatchItemDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideSubscriptionPendingSource(dao: SubscriptionDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }

    @Provides
    @IntoSet
    fun provideReminderPendingSource(dao: ReminderDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }
}
