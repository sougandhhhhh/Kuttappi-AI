package com.daykeeper.reminder.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.daykeeper.domain.model.Alarm
import com.daykeeper.domain.model.AlarmRepeat
import com.daykeeper.reminder.AlarmRingActivity
import com.daykeeper.reminder.receiver.AlarmReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class AlarmScheduleResult(
    val scheduled: Boolean,
    val exact: Boolean,
    val triggerAtMillis: Long,
    val error: String? = null
)

@Singleton
class KuttappiAlarmController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms() else true

    fun computeTriggerMillis(alarm: Alarm, zone: TimeZone = TimeZone.of("Asia/Kolkata")): Long =
        alarm.date.atTime(alarm.time).toInstant(zone).toEpochMilliseconds()

    fun computeNextOccurrenceMillis(
        alarm: Alarm,
        afterMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.of("Asia/Kolkata")
    ): Long? {
        if (alarm.repeat == AlarmRepeat.NONE) {
            val trigger = computeTriggerMillis(alarm, zone)
            return if (trigger > afterMillis) trigger else null
        }

        val afterDate = Instant.fromEpochMilliseconds(afterMillis).toLocalDateTime(zone).date
        var candidateDate = if (alarm.date > afterDate) alarm.date else afterDate
        for (offset in 0..14) {
            val d = candidateDate.plus(offset, DateTimeUnit.DAY)
            val millis = d.atTime(alarm.time).toInstant(zone).toEpochMilliseconds()
            if (millis <= afterMillis) continue
            val matches = when (alarm.repeat) {
                AlarmRepeat.DAILY -> true
                AlarmRepeat.WEEKDAYS -> d.dayOfWeek !in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
                AlarmRepeat.WEEKENDS -> d.dayOfWeek in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
                AlarmRepeat.WEEKLY -> d.dayOfWeek == alarm.date.dayOfWeek
                AlarmRepeat.NONE -> true
            }
            if (matches) return millis
        }
        return null
    }

    fun scheduleAlarm(alarm: Alarm): AlarmScheduleResult {
        if (!alarm.isEnabled) {
            cancelAlarm(alarm.id)
            return AlarmScheduleResult(scheduled = false, exact = false, triggerAtMillis = 0L, error = "Alarm is disabled")
        }

        val triggerMillis = computeNextOccurrenceMillis(alarm)
            ?: return AlarmScheduleResult(
                scheduled = false,
                exact = false,
                triggerAtMillis = 0L,
                error = "Alarm time is in the past"
            )

        val pendingIntent = buildPendingIntent(alarm)
        val showIntent = PendingIntent.getActivity(
            context,
            requestCodeFor(alarm.id) + 50_000,
            Intent(context, AlarmRingActivity::class.java).apply {
                putExtra("alarm_id", alarm.id)
                putExtra("alarm_title", alarm.title)
                putExtra("sound_enabled", alarm.soundEnabled)
                putExtra("vibrate_enabled", alarm.vibrateEnabled)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return try {
            if (canScheduleExactAlarms()) {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerMillis, showIntent),
                    pendingIntent
                )
                AlarmScheduleResult(scheduled = true, exact = true, triggerAtMillis = triggerMillis)
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
                AlarmScheduleResult(
                    scheduled = true,
                    exact = false,
                    triggerAtMillis = triggerMillis,
                    error = "Exact alarm permission is off; scheduled as approximate alarm"
                )
            }
        } catch (e: SecurityException) {
            AlarmScheduleResult(
                scheduled = false,
                exact = false,
                triggerAtMillis = triggerMillis,
                error = "Permission denied to schedule alarm"
            )
        } catch (e: Exception) {
            AlarmScheduleResult(
                scheduled = false,
                exact = false,
                triggerAtMillis = triggerMillis,
                error = "Failed to schedule alarm: ${e.message}"
            )
        }
    }

    fun cancelAlarm(alarmId: Long) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.daykeeper.ALARM_$alarmId"
            putExtra("alarm_id", alarmId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCodeFor(alarmId),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildPendingIntent(alarm: Alarm): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.daykeeper.ALARM_${alarm.id}"
            putExtra("alarm_id", alarm.id)
            putExtra("alarm_title", alarm.title)
            putExtra("sound_enabled", alarm.soundEnabled)
            putExtra("vibrate_enabled", alarm.vibrateEnabled)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(alarm.id),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun requestCodeFor(alarmId: Long): Int =
        100_000 + ((alarmId xor (alarmId shr 32)).toInt() and 0x0FFF_FFFF)
}
