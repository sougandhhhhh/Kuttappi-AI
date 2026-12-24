package com.daykeeper.di

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Use cases use @Inject constructors and are provided automatically by Hilt.
 */
@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule
