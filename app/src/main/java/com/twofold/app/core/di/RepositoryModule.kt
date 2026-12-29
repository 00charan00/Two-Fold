package com.twofold.app.core.di

import com.twofold.app.data.auth.FirebaseAuthRepository
import com.twofold.app.data.couple.FirestoreCoupleRepository
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.SyncStatusRepository
import com.twofold.app.data.reminders.FirestoreReminderRemote
import com.twofold.app.data.reminders.ReminderRemote
import com.twofold.app.data.reminders.ReminderRepositoryImpl
import com.twofold.app.data.session.DefaultSessionRepository
import com.twofold.app.domain.repository.AuthRepository
import com.twofold.app.domain.repository.CoupleRepository
import com.twofold.app.domain.repository.ReminderRepository
import com.twofold.app.domain.repository.SessionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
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
}
