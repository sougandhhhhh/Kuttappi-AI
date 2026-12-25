package com.daykeeper.reminder.receiver

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daykeeper.domain.model.AlarmRepeat
import com.daykeeper.domain.repository.AlarmRepository
import com.daykeeper.domain.repository.EventRepository
import com.daykeeper.reminder.AlarmRingActivity
import com.daykeeper.reminder.scheduler.KuttappiAlarmController
import com.daykeeper.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var alarmRepository: AlarmRepository
    @Inject lateinit var eventRepository: EventRepository
    @Inject lateinit var alarmController: KuttappiAlarmController
    @Inject lateinit var coroutineScope: CoroutineScope

    companion object {
        const val CHANNEL_ALARMS = "kuttappi_alarms"
        const val CHANNEL_ALARMS_SILENT = "kuttappi_alarms_silent"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra("alarm_id", -1L)
        val title = intent.getStringExtra("alarm_title") ?: "Kuttappi Alarm"
        val soundEnabled = intent.getBooleanExtra("sound_enabled", true)
        val vibrateEnabled = intent.getBooleanExtra("vibrate_enabled", true)

        // Wake the CPU & screen immediately when firing from screen-off or another app
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        @Suppress("DEPRECATION")
        val wakeLock = pm?.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "kuttappi:alarm_wake"
        )
        runCatching { wakeLock?.acquire(20_000L) }

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isNormalRinger = (audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL) == AudioManager.RINGER_MODE_NORMAL
        val effectiveSound = soundEnabled && isNormalRinger
        val effectiveVibrate = vibrateEnabled && audioManager?.ringerMode != AudioManager.RINGER_MODE_SILENT

        val canDrawOverlays = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.provider.Settings.canDrawOverlays(context)
        } else {
            true
        }

        // Look up the matching event to display its exact event name, place, and time
        // on the full-screen alarm popup (without requiring a Room schema migration).
        val pendingResult = goAsync()
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val alarm = if (alarmId != -1L) alarmRepository.getAlarm(alarmId) else null
                val zone = TimeZone.of("Asia/Kolkata")
                val matchedEvent = runCatching { eventRepository.getAllEvents() }
                    .getOrDefault(emptyList())
                    .firstOrNull { ev ->
                        val dt = ev.startDateTime.toLocalDateTime(zone)
                        val titleMatch = ev.title.equals(title, ignoreCase = true)
                        val dateMatch = alarm == null || dt.date == alarm.date
                        titleMatch && dateMatch
                    }
                val eventLocation = matchedEvent?.location?.trim().orEmpty()
                val eventTimeText = matchedEvent?.let { ev ->
                    val t = ev.startDateTime.toLocalDateTime(zone).time
                    val h12 = when { t.hour == 0 -> 12; t.hour > 12 -> t.hour - 12; else -> t.hour }
                    val ampm = if (t.hour >= 12) "PM" else "AM"
                    "%d:%02d %s".format(h12, t.minute, ampm)
                }.orEmpty()

                val launchedDirectly = runCatching {
                    val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
                        putExtra("alarm_id", alarmId)
                        putExtra("alarm_title", matchedEvent?.title ?: title)
                        putExtra("alarm_location", eventLocation)
                        putExtra("alarm_event_time", eventTimeText)
                        putExtra("sound_enabled", soundEnabled)
                        putExtra("vibrate_enabled", vibrateEnabled)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    if (Build.VERSION.SDK_INT >= 34) {
                        val opts = android.app.ActivityOptions.makeBasic()
                            .setPendingIntentBackgroundActivityStartMode(
                                android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                            )
                        context.startActivity(ringIntent, opts.toBundle())
                    } else {
                        context.startActivity(ringIntent)
                    }
                    true
                }.getOrDefault(false)

                if (!canDrawOverlays || !launchedDirectly) {
                    showAlarmNotification(context, alarmId, matchedEvent?.title ?: title, effectiveSound, effectiveVibrate)
                }

                if (alarm != null) {
                    if (alarm.repeat != AlarmRepeat.NONE && alarm.isEnabled) {
                        val nextMillis = alarmController.computeNextOccurrenceMillis(alarm)
                        if (nextMillis != null) {
                            val updated = alarm.copy(triggerAtMillis = nextMillis, updatedAtMillis = System.currentTimeMillis())
                            alarmRepository.updateAlarm(updated)
                            alarmController.scheduleAlarm(updated)
                        }
                    } else {
                        alarmRepository.setAlarmEnabled(alarmId, false)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showAlarmNotification(
        context: Context,
        alarmId: Long,
        title: String,
        soundEnabled: Boolean,
        vibrateEnabled: Boolean
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val targetChannel = if (soundEnabled) CHANNEL_ALARMS else CHANNEL_ALARMS_SILENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val soundChannel = NotificationChannel(
                CHANNEL_ALARMS,
                "Kuttappi Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alarms set by Kuttappi AI or manually"
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                setSound(
                    soundUri,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
            val silentChannel = NotificationChannel(
                CHANNEL_ALARMS_SILENT,
                "Kuttappi Alarms (Silent)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen alarm popup without sound when phone is on silent"
                enableVibration(vibrateEnabled)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            manager.createNotificationChannels(listOf(soundChannel, silentChannel))
        }

        val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
            putExtra("alarm_id", alarmId)
            putExtra("alarm_title", title)
            putExtra("sound_enabled", soundEnabled)
            putExtra("vibrate_enabled", vibrateEnabled)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            alarmId.toInt(),
            ringIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val dismissIntent = Intent(context, AlarmRingActivity::class.java).apply {
            putExtra("alarm_id", alarmId)
            putExtra("alarm_title", title)
            putExtra("dismiss_only", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val dismissPi = PendingIntent.getActivity(
            context,
            alarmId.toInt() + 50_000,
            dismissIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, targetChannel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Kuttappi Alarm")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", dismissPi)

        if (!soundEnabled) {
            builder.setSilent(true)
        } else {
            builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        }
        if (vibrateEnabled) builder.setVibrate(longArrayOf(0, 600, 300, 600, 300, 600))

        val notification = builder.build().apply {
            // Keep ringing/vibrating like a real alarm clock until the user taps/dismisses it
            if (soundEnabled) flags = flags or Notification.FLAG_INSISTENT
        }

        val compat = NotificationManagerCompat.from(context)
        if (compat.areNotificationsEnabled()) {
            compat.notify(200_000 + alarmId.toInt(), notification)
        }
    }
}
