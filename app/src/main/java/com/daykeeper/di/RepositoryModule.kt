package com.daykeeper.di

import com.daykeeper.data.repository.AlarmRepositoryImpl
import com.daykeeper.data.repository.CategoryRepositoryImpl
import com.daykeeper.data.repository.EventRepositoryImpl
import com.daykeeper.data.repository.ReminderRepositoryImpl
import com.daykeeper.domain.repository.AlarmRepository
import com.daykeeper.domain.repository.CategoryRepository
import com.daykeeper.domain.repository.EventRepository
import com.daykeeper.domain.repository.ReminderRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    @Provides
    @Singleton
    fun provideEventRepository(impl: EventRepositoryImpl): EventRepository = impl

    @Provides
    @Singleton
    fun provideCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository = impl

    @Provides
    @Singleton
    fun provideReminderRepository(impl: ReminderRepositoryImpl): ReminderRepository = impl

    @Provides
    @Singleton
    fun provideAlarmRepository(impl: AlarmRepositoryImpl): AlarmRepository = impl
}