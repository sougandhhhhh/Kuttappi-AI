package com.daykeeper

import android.app.Application
import com.daykeeper.domain.usecase.SeedCategoriesUseCase
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DayKeeperApplication : Application() {

    @Inject lateinit var seedCategoriesUseCase: SeedCategoriesUseCase
    @Inject lateinit var appScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            runCatching { seedCategoriesUseCase.execute() }
        }
    }
}
