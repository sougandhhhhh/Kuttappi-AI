package com.daykeeper.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "daykeeper_prefs")

@Singleton
class PreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.dataStore

    // Keys
    private val THEME_KEY = intPreferencesKey("theme")
    private val TEXT_SCALE_KEY = floatPreferencesKey("text_scale")
    private val LANGUAGE_KEY = stringPreferencesKey("language")
    private val NOTIFICATIONS_ENABLED_KEY = booleanPreferencesKey("notifications_enabled")
    private val DEFAULT_REMINDER_MINUTES_KEY = intPreferencesKey("default_reminder_minutes")
    private val AUTO_BACKUP_KEY = booleanPreferencesKey("auto_backup")
    private val BACKUP_FREQUENCY_KEY = stringPreferencesKey("backup_frequency")
    private val LAST_BACKUP_TIME_KEY = longPreferencesKey("last_backup_time")
    private val FIRST_RUN_KEY = booleanPreferencesKey("first_run")

    // Theme: 0=System, 1=Light (default), 2=Dark
    var theme: Int
        get() = runBlocking { dataStore.data.map { it[THEME_KEY] ?: 1 }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[THEME_KEY] = value } }
        }

    var textScale: Float
        get() = runBlocking { dataStore.data.map { it[TEXT_SCALE_KEY] ?: 1.0f }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[TEXT_SCALE_KEY] = value } }
        }

    var language: String
        get() = runBlocking { dataStore.data.map { it[LANGUAGE_KEY] ?: "en" }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[LANGUAGE_KEY] = value } }
        }

    var notificationsEnabled: Boolean
        get() = runBlocking { dataStore.data.map { it[NOTIFICATIONS_ENABLED_KEY] ?: true }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[NOTIFICATIONS_ENABLED_KEY] = value } }
        }

    var defaultReminderMinutes: Int
        get() = runBlocking { dataStore.data.map { it[DEFAULT_REMINDER_MINUTES_KEY] ?: 15 }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[DEFAULT_REMINDER_MINUTES_KEY] = value } }
        }

    var autoBackup: Boolean
        get() = runBlocking { dataStore.data.map { it[AUTO_BACKUP_KEY] ?: false }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[AUTO_BACKUP_KEY] = value } }
        }

    var backupFrequency: String
        get() = runBlocking { dataStore.data.map { it[BACKUP_FREQUENCY_KEY] ?: "daily" }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[BACKUP_FREQUENCY_KEY] = value } }
        }

    var lastBackupTime: Long
        get() = runBlocking { dataStore.data.map { it[LAST_BACKUP_TIME_KEY] ?: 0L }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[LAST_BACKUP_TIME_KEY] = value } }
        }

    var isFirstRun: Boolean
        get() = runBlocking { dataStore.data.map { it[FIRST_RUN_KEY] ?: true }.first() }
        set(value) {
            runBlocking { dataStore.edit { it[FIRST_RUN_KEY] = value } }
        }

    fun observeTheme(): Flow<Int> = dataStore.data.map { it[THEME_KEY] ?: 1 }

    fun observeTextScale(): Flow<Float> = dataStore.data.map { it[TEXT_SCALE_KEY] ?: 1.0f }

    fun observeLanguage(): Flow<String> = dataStore.data.map { it[LANGUAGE_KEY] ?: "en" }

    fun observeNotificationsEnabled(): Flow<Boolean> = dataStore.data.map { it[NOTIFICATIONS_ENABLED_KEY] ?: true }
}
