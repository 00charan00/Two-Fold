package com.twofold.app.core.di

import com.twofold.app.data.auth.FirebaseAuthRepository
import com.twofold.app.data.couple.FirestoreCoupleRepository
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.data.approvals.DeleteApprovals
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.data.approvals.DeleteRequestRemote
import com.twofold.app.data.approvals.DeleteRequestRepositoryImpl
import com.twofold.app.data.approvals.FirestoreDeleteRequestRemote
import com.twofold.app.data.approvals.FirestoreDeleteRequestSync
import com.twofold.app.domain.repository.DeleteRequestRepository
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.SyncStatusRepository
import com.twofold.app.data.bucket.BucketRemote
import com.twofold.app.data.bucket.BucketRepositoryImpl
import com.twofold.app.data.bucket.FirestoreBucketRemote
import com.twofold.app.data.bucket.FirestoreBucketSync
import com.twofold.app.data.expenses.BudgetRemote
import com.twofold.app.data.office.FirestoreHolidaySync
import com.twofold.app.data.office.FirestoreLeaveSync
import com.twofold.app.data.office.FirestoreOfficeExceptionSync
import com.twofold.app.data.office.LegacyOfficePatternCleanup
import com.twofold.app.data.office.OfficeRetentionCleanup
import com.twofold.app.data.office.FirestoreOfficeRemote
import com.twofold.app.data.office.OfficeRemote
import com.twofold.app.data.office.OfficeRepositoryImpl
import com.twofold.app.domain.repository.OfficeRepository
import com.twofold.app.data.expenses.BudgetRepositoryImpl
import com.twofold.app.data.expenses.ExpenseRemote
import com.twofold.app.data.expenses.ExpenseRepositoryImpl
import com.twofold.app.data.expenses.FirestoreBudgetRemote
import com.twofold.app.data.expenses.FirestoreBudgetSync
import com.twofold.app.data.expenses.FirestoreExpenseRemote
import com.twofold.app.data.expenses.FirestoreExpenseSync
import com.twofold.app.data.itinerary.FirestoreItineraryRemote
import com.twofold.app.data.itinerary.FirestoreItinerarySync
import com.twofold.app.data.itinerary.ItineraryRemote
import com.twofold.app.data.itinerary.ItineraryRepositoryImpl
import com.twofold.app.data.packing.FirestorePackingRemote
import com.twofold.app.data.packing.FirestorePackingSync
import com.twofold.app.data.packing.FirestorePackingTemplateRemote
import com.twofold.app.data.packing.FirestorePackingTemplateSync
import com.twofold.app.data.packing.PackingRemote
import com.twofold.app.data.packing.PackingRepositoryImpl
import com.twofold.app.data.packing.PackingTemplateRemote
import com.twofold.app.data.packing.PackingTemplateRepositoryImpl
import com.twofold.app.data.reminders.FirestoreReminderRemote
import com.twofold.app.data.reminders.FirestoreReminderSync
import com.twofold.app.data.reminders.ReminderRemote
import com.twofold.app.data.reminders.ReminderRepositoryImpl
import com.twofold.app.data.session.DefaultSessionRepository
import com.twofold.app.data.places.FirestorePlaceRemote
import com.twofold.app.data.places.FirestorePlaceSync
import com.twofold.app.data.places.PlaceRemote
import com.twofold.app.data.places.PlaceRepositoryImpl
import com.twofold.app.data.subscriptions.FirestoreSubscriptionRemote
import com.twofold.app.data.subscriptions.FirestoreSubscriptionSync
import com.twofold.app.data.subscriptions.SubscriptionRemote
import com.twofold.app.data.subscriptions.SubscriptionRepositoryImpl
import com.twofold.app.data.watch.FirestoreWatchRemote
import com.twofold.app.data.watch.FirestoreWatchSync
import com.twofold.app.data.watch.WatchRemote
import com.twofold.app.data.watch.WatchRepositoryImpl
import com.twofold.app.data.trips.FirestoreTripRemote
import com.twofold.app.data.trips.FirestoreTripSync
import com.twofold.app.data.trips.TripCascade
import com.twofold.app.data.trips.TripRemote
import com.twofold.app.data.trips.TripRepositoryImpl
import com.twofold.app.domain.repository.AuthRepository
import com.twofold.app.domain.repository.BucketRepository
import com.twofold.app.domain.repository.BudgetRepository
import com.twofold.app.domain.repository.CoupleRepository
import com.twofold.app.domain.repository.ExpenseRepository
import com.twofold.app.domain.repository.ItineraryRepository
import com.twofold.app.domain.repository.PackingRepository
import com.twofold.app.domain.repository.PackingTemplateRepository
import com.twofold.app.domain.repository.ReminderRepository
import com.twofold.app.domain.repository.SessionRepository
import com.twofold.app.domain.repository.PlaceRepository
import com.twofold.app.domain.repository.SubscriptionRepository
import com.twofold.app.domain.repository.WatchRepository
import com.twofold.app.domain.repository.TripRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: FirebaseAuthRepository): AuthRepository

    @Binds
    @Singleton
    abstract fun bindCoupleRepository(impl: FirestoreCoupleRepository): CoupleRepository

    @Binds
    @Singleton
    abstract fun bindSessionRepository(impl: DefaultSessionRepository): SessionRepository

    @Binds
    @Singleton
    abstract fun bindReminderRepository(impl: ReminderRepositoryImpl): ReminderRepository

    @Binds
    @Singleton
    abstract fun bindReminderRemote(impl: FirestoreReminderRemote): ReminderRemote

    @Binds
    abstract fun bindSyncReporter(impl: SyncStatusRepository): SyncReporter

    @Binds
    @Singleton
    abstract fun bindDeleteGate(impl: DeleteApprovals): DeleteGate

    @Binds
    @Singleton
    abstract fun bindDeleteRequestRepository(impl: DeleteRequestRepositoryImpl): DeleteRequestRepository

    @Binds
    @Singleton
    abstract fun bindDeleteRequestRemote(impl: FirestoreDeleteRequestRemote): DeleteRequestRemote

    @Binds
    @IntoSet
    abstract fun bindDeleteRequestSync(impl: FirestoreDeleteRequestSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindBucketRepository(impl: BucketRepositoryImpl): BucketRepository

    @Binds
    @Singleton
    abstract fun bindBucketRemote(impl: FirestoreBucketRemote): BucketRemote

    @Binds
    @IntoSet
    abstract fun bindBucketSync(impl: FirestoreBucketSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindTripRepository(impl: TripRepositoryImpl): TripRepository

    @Binds
    @Singleton
    abstract fun bindTripRemote(impl: FirestoreTripRemote): TripRemote

    @Binds
    @IntoSet
    abstract fun bindTripSync(impl: FirestoreTripSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindPlaceRepository(impl: PlaceRepositoryImpl): PlaceRepository

    @Binds
    @Singleton
    abstract fun bindPlaceRemote(impl: FirestorePlaceRemote): PlaceRemote

    @Binds
    @IntoSet
    abstract fun bindPlaceSync(impl: FirestorePlaceSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindLoveNoteRepository(
        impl: com.twofold.app.data.lovenotes.LoveNoteRepositoryImpl,
    ): com.twofold.app.domain.repository.LoveNoteRepository

    @Binds
    @Singleton
    abstract fun bindLoveNoteRemote(
        impl: com.twofold.app.data.lovenotes.FirestoreLoveNoteRemote,
    ): com.twofold.app.data.lovenotes.LoveNoteRemote

    @Binds
    @IntoSet
    abstract fun bindLoveNoteSync(impl: com.twofold.app.data.lovenotes.FirestoreLoveNoteSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindAppVisitRepository(
        impl: com.twofold.app.data.appvisits.AppVisitRepositoryImpl,
    ): com.twofold.app.domain.repository.AppVisitRepository

    @Binds
    @Singleton
    abstract fun bindAppVisitRemote(
        impl: com.twofold.app.data.appvisits.FirestoreAppVisitRemote,
    ): com.twofold.app.data.appvisits.AppVisitRemote

    @Binds
    @IntoSet
    abstract fun bindAppVisitSync(impl: com.twofold.app.data.appvisits.FirestoreAppVisitSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindImportantDateRepository(
        impl: com.twofold.app.data.importantdates.ImportantDateRepositoryImpl,
    ): com.twofold.app.domain.repository.ImportantDateRepository

    @Binds
    @Singleton
    abstract fun bindImportantDateRemote(
        impl: com.twofold.app.data.importantdates.FirestoreImportantDateRemote,
    ): com.twofold.app.data.importantdates.ImportantDateRemote

    @Binds
    @IntoSet
    abstract fun bindImportantDateSync(impl: com.twofold.app.data.importantdates.FirestoreImportantDateSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindSubscriptionRepository(impl: SubscriptionRepositoryImpl): SubscriptionRepository

    @Binds
    @Singleton
    abstract fun bindSubscriptionRemote(impl: FirestoreSubscriptionRemote): SubscriptionRemote

    @Binds
    @IntoSet
    abstract fun bindSubscriptionSync(impl: FirestoreSubscriptionSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindWatchRepository(impl: WatchRepositoryImpl): WatchRepository

    @Binds
    @Singleton
    abstract fun bindWatchRemote(impl: FirestoreWatchRemote): WatchRemote

    @Binds
    @IntoSet
    abstract fun bindWatchSync(impl: FirestoreWatchSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindItineraryRepository(impl: ItineraryRepositoryImpl): ItineraryRepository

    @Binds
    @Singleton
    abstract fun bindItineraryRemote(impl: FirestoreItineraryRemote): ItineraryRemote

    @Binds
    @IntoSet
    abstract fun bindItinerarySync(impl: FirestoreItinerarySync): SyncModule

    @Binds
    @Singleton
    abstract fun bindPackingRepository(impl: PackingRepositoryImpl): PackingRepository

    @Binds
    @Singleton
    abstract fun bindPackingRemote(impl: FirestorePackingRemote): PackingRemote

    @Binds
    @IntoSet
    abstract fun bindPackingSync(impl: FirestorePackingSync): SyncModule

    @Binds
    @Singleton
    abstract fun bindPackingTemplateRepository(impl: PackingTemplateRepositoryImpl): PackingTemplateRepository

    @Binds
    @Singleton
    abstract fun bindPackingTemplateRemote(impl: FirestorePackingTemplateRemote): PackingTemplateRemote

    @Binds
    @IntoSet
    abstract fun bindPackingTemplateSync(impl: FirestorePackingTemplateSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindPackingCascade(impl: PackingRepositoryImpl): TripCascade

    @Binds
    @Singleton
    abstract fun bindExpenseRepository(impl: ExpenseRepositoryImpl): ExpenseRepository

    @Binds
    @Singleton
    abstract fun bindExpenseRemote(impl: FirestoreExpenseRemote): ExpenseRemote

    @Binds
    @IntoSet
    abstract fun bindExpenseSync(impl: FirestoreExpenseSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindExpenseCascade(impl: ExpenseRepositoryImpl): TripCascade

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(impl: BudgetRepositoryImpl): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRemote(impl: FirestoreBudgetRemote): BudgetRemote

    @Binds
    @IntoSet
    abstract fun bindBudgetSync(impl: FirestoreBudgetSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindBudgetCascade(impl: BudgetRepositoryImpl): TripCascade

    @Binds
    @Singleton
    abstract fun bindOfficeRepository(impl: OfficeRepositoryImpl): OfficeRepository

    @Binds
    @Singleton
    abstract fun bindOfficeRemote(impl: FirestoreOfficeRemote): OfficeRemote

    @Binds
    @IntoSet
    abstract fun bindLegacyOfficePatternCleanup(impl: LegacyOfficePatternCleanup): SyncModule

    @Binds
    @IntoSet
    abstract fun bindOfficeRetentionCleanup(impl: OfficeRetentionCleanup): SyncModule

    @Binds
    @IntoSet
    abstract fun bindOfficeExceptionSync(impl: FirestoreOfficeExceptionSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindHolidaySync(impl: FirestoreHolidaySync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindLeaveSync(impl: FirestoreLeaveSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindOfficeScheduleSync(impl: com.twofold.app.data.office.FirestoreOfficeScheduleSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindLeaveAllowanceSync(impl: com.twofold.app.data.office.FirestoreLeaveAllowanceSync): SyncModule

    // Periods and health records (Floralis integration).
    @Binds
    @Singleton
    abstract fun bindPeriodRepository(impl: com.twofold.app.data.cycle.PeriodRepositoryImpl): com.twofold.app.domain.repository.PeriodRepository

    @Binds
    @Singleton
    abstract fun bindHealthRepository(impl: com.twofold.app.data.cycle.HealthRepositoryImpl): com.twofold.app.domain.repository.HealthRepository

    @Binds
    @Singleton
    abstract fun bindCycleDisplaySettings(
        impl: com.twofold.app.data.cycle.SharedPrefsCycleDisplaySettings,
    ): com.twofold.app.domain.repository.CycleDisplaySettings

    @Binds
    @Singleton
    abstract fun bindCycleRemote(impl: com.twofold.app.data.cycle.FirestoreCycleRemote): com.twofold.app.data.cycle.CycleRemote

    @Binds
    @IntoSet
    abstract fun bindPeriodSync(impl: com.twofold.app.data.cycle.FirestorePeriodSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindCycleSettingsSync(impl: com.twofold.app.data.cycle.FirestoreCycleSettingsSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindWeightSync(impl: com.twofold.app.data.cycle.FirestoreWeightSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindHeightSync(impl: com.twofold.app.data.cycle.FirestoreHeightSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindMedicationSync(impl: com.twofold.app.data.cycle.FirestoreMedicationSync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindMedicationLogSync(impl: com.twofold.app.data.cycle.FirestoreMedicationLogSync): SyncModule

    // The password vault.
    @Binds
    @Singleton
    abstract fun bindVaultRepository(impl: com.twofold.app.data.vault.VaultRepositoryImpl): com.twofold.app.domain.vault.VaultRepository

    @Binds
    @Singleton
    abstract fun bindVaultRemote(impl: com.twofold.app.data.vault.FirestoreVaultRemote): com.twofold.app.data.vault.VaultRemote

    @Binds
    @IntoSet
    abstract fun bindVaultEntrySync(impl: com.twofold.app.data.vault.FirestoreVaultEntrySync): SyncModule

    @Binds
    @IntoSet
    abstract fun bindVaultMetaSync(impl: com.twofold.app.data.vault.FirestoreVaultMetaSync): SyncModule

    // Everything a trip owns registers a cascade here so deleting a trip deletes it too.
    @Binds
    @IntoSet
    abstract fun bindItineraryCascade(impl: ItineraryRepositoryImpl): TripCascade

    // Each synchronised collection registers itself here; SyncCoordinator runs every module in this set.
    @Binds
    @IntoSet
    abstract fun bindReminderSync(impl: FirestoreReminderSync): SyncModule
}
