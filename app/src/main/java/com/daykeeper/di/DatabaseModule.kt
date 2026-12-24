package com.daykeeper.di

import android.content.Context
import com.daykeeper.data.local.DayKeeperDatabase
import com.daykeeper.data.local.dao.AlarmDao
import com.daykeeper.data.local.dao.CategoryDao
import com.daykeeper.data.local.dao.EventDao
import com.daykeeper.data.local.dao.ReminderDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): DayKeeperDatabase {
        return DayKeeperDatabase.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideEventDao(database: DayKeeperDatabase): EventDao = database.eventDao()

    @Provides
    @Singleton
    fun provideCategoryDao(database: DayKeeperDatabase): CategoryDao = database.categoryDao()

    @Provides
    @Singleton
    fun provideReminderDao(database: DayKeeperDatabase): ReminderDao = database.reminderDao()

    @Provides
    @Singleton
    fun provideAlarmDao(database: DayKeeperDatabase): AlarmDao = database.alarmDao()
}
