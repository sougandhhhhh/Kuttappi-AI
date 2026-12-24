package com.daykeeper.ui.settings

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daykeeper.reminder.scheduler.AlarmScheduler
import com.daykeeper.util.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesManager: PreferencesManager,
    private val alarmScheduler: AlarmScheduler,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState

    init {
        loadSettings()
        checkPermissions()
    }

    private fun loadSettings() {
        _uiState.update {
            it.copy(
                theme = preferencesManager.theme,
                textScale = preferencesManager.textScale,
                language = preferencesManager.language,
                notificationEnabled = preferencesManager.notificationsEnabled,
                defaultReminderMinutes = preferencesManager.defaultReminderMinutes,
                autoBackup = preferencesManager.autoBackup,
                backupFrequency = preferencesManager.backupFrequency,
                lastBackupTime = preferencesManager.lastBackupTime
            )
        }
    }

    private fun checkPermissions() {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val hasNotificationPermission = notificationManager.areNotificationsEnabled()
        val hasExactAlarmPermission = alarmScheduler.checkExactAlarmPermission()
        val hasRecordPermission =
            context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        _uiState.update {
            it.copy(
                hasNotificationPermission = hasNotificationPermission,
                hasExactAlarmPermission = hasExactAlarmPermission,
                hasRecordPermission = hasRecordPermission
            )
        }
    }

    fun onThemeChange(theme: Int) {
        preferencesManager.theme = theme
        _uiState.update { it.copy(theme = theme) }
    }

    fun onTextScaleChange(scale: Float) {
        preferencesManager.textScale = scale
        _uiState.update { it.copy(textScale = scale) }
    }

    fun onLanguageChange(language: String) {
        preferencesManager.language = language
        _uiState.update { it.copy(language = language) }
    }

    fun onNotificationEnabledChange(enabled: Boolean) {
        preferencesManager.notificationsEnabled = enabled
        _uiState.update { it.copy(notificationEnabled = enabled) }
    }

    fun onDefaultReminderChange(minutes: Int) {
        preferencesManager.defaultReminderMinutes = minutes
        _uiState.update { it.copy(defaultReminderMinutes = minutes) }
    }

    fun onAutoBackupChange(enabled: Boolean) {
        preferencesManager.autoBackup = enabled
        _uiState.update { it.copy(autoBackup = enabled) }
    }

    fun onBackupFrequencyChange(frequency: String) {
        preferencesManager.backupFrequency = frequency
        _uiState.update { it.copy(backupFrequency = frequency) }
    }

    fun requestNotificationPermission() {}

    fun requestExactAlarmPermission() = alarmScheduler.requestExactAlarmPermission()

    fun requestRecordPermission() {}

    fun onBackupNow() {
        _uiState.update { it.copy(isBackingUp = true) }
        viewModelScope.launch {
            val now = Clock.System.now().toEpochMilliseconds()
            preferencesManager.lastBackupTime = now
            _uiState.update { it.copy(isBackingUp = false, lastBackupTime = now) }
        }
    }

    fun onRestore() {
        _uiState.update { it.copy(isRestoring = true) }
        viewModelScope.launch {
            _uiState.update { it.copy(isRestoring = false) }
        }
    }

    fun onClearData() {}

    fun onRunDiagnostics() {
        _uiState.update { it.copy(isRunningDiagnostics = true) }
        viewModelScope.launch {
            val exactAlarm = alarmScheduler.checkExactAlarmPermission()
            val notificationMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notifications = notificationMgr.areNotificationsEnabled()
            val batteryOptimization = isIgnoringBatteryOptimizations()
            _uiState.update {
                it.copy(
                    isRunningDiagnostics = false,
                    diagnostics = DiagnosticsResult(
                        exactAlarmPermission = exactAlarm,
                        notificationPermission = notifications,
                        batteryOptimizationDisabled = batteryOptimization,
                        timestamp = Clock.System.now().toEpochMilliseconds()
                    )
                )
            }
        }
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

data class SettingsUiState(
    val theme: Int = 0,
    val textScale: Float = 1.0f,
    val language: String = "en",
    val notificationEnabled: Boolean = true,
    val defaultReminderMinutes: Int = 15,
    val autoBackup: Boolean = false,
    val backupFrequency: String = "daily",
    val hasNotificationPermission: Boolean = false,
    val hasExactAlarmPermission: Boolean = false,
    val hasRecordPermission: Boolean = false,
    val isBackingUp: Boolean = false,
    val isRestoring: Boolean = false,
    val isRunningDiagnostics: Boolean = false,
    val lastBackupTime: Long = 0,
    val diagnostics: DiagnosticsResult? = null,
    val error: String? = null
)

data class DiagnosticsResult(
    val exactAlarmPermission: Boolean,
    val notificationPermission: Boolean,
    val batteryOptimizationDisabled: Boolean,
    val timestamp: Long
)
