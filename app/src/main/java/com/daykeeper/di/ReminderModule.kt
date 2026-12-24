package com.daykeeper.di

import com.daykeeper.reminder.scheduler.AlarmScheduler
import com.daykeeper.reminder.scheduler.AlarmSchedulerImpl
import com.daykeeper.voice.tts.AndroidTtsEngine
import com.daykeeper.voice.tts.VoiceOutputEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ReminderModule {
    @Provides
    @Singleton
    fun provideAlarmScheduler(impl: AlarmSchedulerImpl): AlarmScheduler = impl

    @Provides
    @Singleton
    fun provideVoiceOutputEngine(impl: AndroidTtsEngine): VoiceOutputEngine = impl

    @Provides
    @Singleton
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
