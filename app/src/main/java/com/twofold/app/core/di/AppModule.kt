package com.twofold.app.core.di

import android.content.Context
import androidx.room.Room
import com.twofold.app.core.sync.PendingChangeSource
import com.twofold.app.data.local.ReminderDao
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
        Room.databaseBuilder(context, TwoFoldDatabase::class.java, "twofold.db").build()

    @Provides
    fun provideReminderDao(db: TwoFoldDatabase): ReminderDao = db.reminderDao()

    // Each module with local data registers how to count its unconfirmed changes (see PendingChangeSource).
    @Provides
    @IntoSet
    fun provideReminderPendingSource(dao: ReminderDao): PendingChangeSource =
        PendingChangeSource { dao.observePendingCount() }
}
