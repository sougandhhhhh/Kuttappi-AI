package com.daykeeper.reminder.notification

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.reminder.receiver.ReminderActionReceiver
import com.daykeeper.ui.MainActivity
import com.daykeeper.util.TimeUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val compatManager = NotificationManagerCompat.from(context)

    private val CHANNEL_REMINDERS = "reminders"
    private val CHANNEL_OVERDUE = "overdue"
    private val CHANNEL_SNOOZED = "snoozed"

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDERS,
                "Event Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for upcoming events and reminders"
                enableLights(true)
                lightColor = Color.parseColor("#1E3A5F")
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 250, 250)
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }

            val overdueChannel = NotificationChannel(
                CHANNEL_OVERDUE,
                "Overdue Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for overdue events"
                enableLights(true)
                lightColor = Color.parseColor("#C62828")
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500)
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val snoozedChannel = NotificationChannel(
                CHANNEL_SNOOZED,
                "Snoozed Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for snoozed reminders"
                enableLights(true)
                lightColor = Color.parseColor("#E65100")
                enableVibration(false)
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            notificationManager.createNotificationChannels(
                listOf(reminderChannel, overdueChannel, snoozedChannel)
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun showReminderNotification(event: Event, reminder: Reminder) {
        val channelId = if (reminder.isOverdue) CHANNEL_OVERDUE else CHANNEL_REMINDERS
        val notificationId = getNotificationId(reminder.id)

        val contentIntent = createContentIntent(reminder)
        val snoozeIntent = createSnoozeIntent(reminder, 10 * 60 * 1000L)
        val completeIntent = createCompleteIntent(reminder)
        val dismissIntent = createDismissIntent(reminder)

        val remoteView = RemoteViews(context.packageName, com.daykeeper.R.layout.notification_event_compact).apply {
            setTextViewText(com.daykeeper.R.id.notif_title, event.title)
            setTextViewText(com.daykeeper.R.id.notif_time, TimeUtils.formatTime(event.startDateTime))
            setTextViewText(
                com.daykeeper.R.id.notif_location,
                if (event.location.isNotBlank()) event.location else ""
            )
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(com.daykeeper.R.mipmap.ic_launcher)
            .setContentTitle(event.title)
            .setContentText(buildContentText(event))
            .setCustomContentView(remoteView)
            .setCustomBigContentView(remoteView)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setColor(ContextCompat.getColor(context, com.daykeeper.R.color.primary))
            .addAction(android.R.drawable.ic_menu_recent_history, "Snooze 10m", snoozeIntent)
            .addAction(android.R.drawable.ic_menu_save, "Complete", completeIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", dismissIntent)

        if (reminder.type == ReminderType.AtEventTime) {
            builder.setFullScreenIntent(contentIntent, true)
        }

        if (areNotificationsEnabled()) {
            compatManager.notify(notificationId, builder.build())
        }
    }

    @SuppressLint("MissingPermission")
    fun showSnoozedNotification(reminder: Reminder, snoozeUntil: Long) {
        val notificationId = getNotificationId(reminder.id) + 10000
        val contentIntent = createContentIntent(reminder)
        val dismissIntent = createDismissIntent(reminder)

        val builder = NotificationCompat.Builder(context, CHANNEL_SNOOZED)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Reminder Snoozed")
            .setContentText("Will remind again at ${TimeUtils.formatTime(Instant.fromEpochMilliseconds(snoozeUntil))}")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", dismissIntent)

        if (areNotificationsEnabled()) {
            compatManager.notify(notificationId, builder.build())
        }
    }

    fun cancelNotification(reminderId: Long) {
        compatManager.cancel(getNotificationId(reminderId))
        compatManager.cancel(getNotificationId(reminderId) + 10000)
    }

    fun cancelAllNotifications() {
        compatManager.cancelAll()
    }

    private fun buildContentText(event: Event): String {
        val timeText = TimeUtils.formatDateTime(event.startDateTime)
        val locationText = if (event.location.isNotBlank()) " at ${event.location}" else ""
        return "$timeText$locationText"
    }

    private fun buildBigText(event: Event, reminder: Reminder): String {
        val parts = mutableListOf<String>()
        parts.add(event.title)
        if (event.description.isNotBlank()) parts.add(event.description)
        parts.add("Time: ${TimeUtils.formatDateTime(event.startDateTime)}")
        if (event.location.isNotBlank()) parts.add("Location: ${event.location}")
        if (reminder.type == ReminderType.BeforeEvent) {
            val minutesBefore = (event.startDateTime.toEpochMilliseconds() - reminder.triggerAt.toEpochMilliseconds()) / 60_000L
            parts.add("Reminder: $minutesBefore minutes before")
        }
        return parts.joinToString("\n")
    }

    private fun createContentIntent(reminder: Reminder): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("event_id", reminder.eventId)
            putExtra("reminder_id", reminder.id)
            action = "com.daykeeper.OPEN_EVENT_${reminder.id}"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            getNotificationId(reminder.id),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createSnoozeIntent(reminder: Reminder, snoozeMillis: Long): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            putExtra("action", "snooze")
            putExtra("reminder_id", reminder.id)
            putExtra("snooze_millis", snoozeMillis)
            action = "com.daykeeper.SNOOZE_${reminder.id}_$snoozeMillis"
        }
        return PendingIntent.getBroadcast(
            context,
            getNotificationId(reminder.id) + 1000,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createCompleteIntent(reminder: Reminder): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            putExtra("action", "complete")
            putExtra("reminder_id", reminder.id)
            putExtra("event_id", reminder.eventId)
            action = "com.daykeeper.COMPLETE_${reminder.id}"
        }
        return PendingIntent.getBroadcast(
            context,
            getNotificationId(reminder.id) + 2000,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createDismissIntent(reminder: Reminder): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            putExtra("action", "dismiss")
            putExtra("reminder_id", reminder.id)
            action = "com.daykeeper.DISMISS_${reminder.id}"
        }
        return PendingIntent.getBroadcast(
            context,
            getNotificationId(reminder.id) + 3000,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun getNotificationId(reminderId: Long): Int =
        (reminderId xor (reminderId shr 32)).toInt()

    fun areNotificationsEnabled(): Boolean = compatManager.areNotificationsEnabled()

    fun requestNotificationPermission() {
        // Handled by ActivityCompat.requestPermissions in Activity
    }
}
