package com.daykeeper.voice.ai

import com.daykeeper.domain.model.Alarm
import com.daykeeper.domain.model.AlarmRepeat
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.domain.model.RepeatRule
import com.daykeeper.domain.repository.AlarmRepository
import com.daykeeper.domain.repository.EventRepository
import com.daykeeper.domain.usecase.CreateEventUseCase
import com.daykeeper.domain.usecase.DeleteEventUseCase
import com.daykeeper.domain.usecase.UpdateEventUseCase
import com.daykeeper.reminder.scheduler.KuttappiAlarmController
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

data class ActionExecutionResult(
    val success: Boolean,
    val spokenResponseMl: String,
    val expectsFollowUp: Boolean = false,
    val resetContext: Boolean = true
)

@Singleton
class KuttappiActionExecutor @Inject constructor(
    private val alarmRepository: AlarmRepository,
    private val eventRepository: EventRepository,
    private val createEventUseCase: CreateEventUseCase,
    private val updateEventUseCase: UpdateEventUseCase,
    private val deleteEventUseCase: DeleteEventUseCase,
    private val alarmController: KuttappiAlarmController
) {
    private val zone = TimeZone.of("Asia/Kolkata")

    suspend fun buildScheduleSummary(): String {
        val alarms = runCatching { alarmRepository.getAllAlarms() }.getOrDefault(emptyList())
        val events = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
        val sb = StringBuilder()
        alarms.take(15).forEach {
            sb.appendLine("ALARM id=${it.id} title=${it.title} date=${it.date} time=${"%02d:%02d".format(it.time.hour, it.time.minute)} enabled=${it.isEnabled}")
        }
        events.take(15).forEach {
            val dt = it.startDateTime.toLocalDateTime(zone)
            sb.appendLine("EVENT id=${it.id} title=${it.title} date=${dt.date} time=${"%02d:%02d".format(dt.hour, dt.minute)}")
        }
        return sb.toString().trim()
    }

    suspend fun execute(action: KuttappiAction): ActionExecutionResult {
        if (action.needs_clarification && !action.clarification_question.isNullOrBlank()) {
            return ActionExecutionResult(
                success = true,
                spokenResponseMl = action.clarification_question,
                expectsFollowUp = true,
                resetContext = false
            )
        }

        return when (action.action.lowercase().trim()) {
            "create_alarm" -> createAlarm(action)
            "edit_alarm" -> editAlarm(action)
            "delete_alarm" -> deleteAlarm(action)
            "create_reminder" -> createEventOrReminder(action, isReminder = true)
            "create_event" -> createEventOrReminder(action, isReminder = false)
            "edit_reminder", "edit_event" -> editEvent(action)
            "delete_reminder", "delete_event" -> deleteEvent(action)
            "get_calendar_events" -> getCalendarEvents(action)
            "get_upcoming_events" -> getUpcomingEvents()
            "get_current_date_time" -> getCurrentDateTime()
            "cancel" -> ActionExecutionResult(
                success = true,
                spokenResponseMl = action.spoken_response ?: "ശരി, റദ്ദാക്കി.",
                expectsFollowUp = false,
                resetContext = true
            )
            else -> ActionExecutionResult(
                success = false,
                spokenResponseMl = action.clarification_question
                    ?: action.spoken_response
                    ?: "എനിക്ക് മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?",
                expectsFollowUp = true,
                resetContext = false
            )
        }
    }

    private suspend fun createAlarm(action: KuttappiAction): ActionExecutionResult {
        val dateStr = action.date ?: return ActionExecutionResult(
            success = false,
            spokenResponseMl = "ഏത് ദിവസമാണ് അലാറം വെക്കേണ്ടത്?",
            expectsFollowUp = true,
            resetContext = false
        )
        val timeStr = action.time ?: return ActionExecutionResult(
            success = false,
            spokenResponseMl = "എത്ര മണിക്കാണ് അലാറം വെക്കേണ്ടത്?",
            expectsFollowUp = true,
            resetContext = false
        )

        val date = runCatching { LocalDate.parse(dateStr) }.getOrNull()
            ?: return ActionExecutionResult(false, "തീയതി ശരിയല്ല, ഒന്നുകൂടി പറയാമോ?", expectsFollowUp = true, resetContext = false)
        val time = runCatching { LocalTime.parse(timeStr) }.getOrNull()
            ?: return ActionExecutionResult(false, "സമയം ശരിയല്ല, ഒന്നുകൂടി പറയാമോ?", expectsFollowUp = true, resetContext = false)

        val repeat = AlarmRepeat.fromWire(action.repeat)
        val triggerMillis = date.atTime(time).toInstant(zone).toEpochMilliseconds()
        if (repeat == AlarmRepeat.NONE && triggerMillis <= System.currentTimeMillis()) {
            return ActionExecutionResult(
                success = false,
                spokenResponseMl = "ആ സമയം കഴിഞ്ഞുപോയി. മറ്റൊരു സമയം പറയാമോ?",
                expectsFollowUp = true,
                resetContext = false
            )
        }

        val title = action.title?.takeIf { it.isNotBlank() } ?: "അലാറം"
        val alarm = Alarm(
            title = title,
            date = date,
            time = time,
            triggerAtMillis = triggerMillis,
            repeat = repeat,
            isEnabled = true
        )

        val id = runCatching { alarmRepository.insertAlarm(alarm) }.getOrElse {
            return ActionExecutionResult(false, "അലാറം സേവ് ചെയ്യാൻ കഴിഞ്ഞില്ല.", resetContext = true)
        }

        val scheduleResult = alarmController.scheduleAlarm(alarm.withId(id))
        if (!scheduleResult.scheduled) {
            alarmRepository.deleteAlarm(id)
            return ActionExecutionResult(
                success = false,
                spokenResponseMl = "അലാറം സെറ്റ് ചെയ്യാൻ കഴിഞ്ഞില്ല. ദയവായി അലാറം പെർമിഷൻ പരിശോധിക്കുക.",
                resetContext = true
            )
        }

        val exactNote = if (!scheduleResult.exact) " കൃത്യ സമയത്തിനായി exact alarm permission ഓൺ ചെയ്യുക." else ""
        return ActionExecutionResult(
            success = true,
            spokenResponseMl = (action.spoken_response ?: "ശരി, അലാറം സെറ്റ് ചെയ്തു!") + exactNote,
            expectsFollowUp = false,
            resetContext = true
        )
    }

    private suspend fun editAlarm(action: KuttappiAction): ActionExecutionResult {
        val id = action.id ?: return ActionExecutionResult(
            false,
            "ഏത് അലാറമാണ് മാറ്റേണ്ടത്?",
            expectsFollowUp = true,
            resetContext = false
        )
        val existing = alarmRepository.getAlarm(id)
            ?: return ActionExecutionResult(false, "ആ അലാറം കണ്ടെത്താനായില്ല.", resetContext = true)

        val newDate = action.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: existing.date
        val newTime = action.time?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: existing.time
        val newRepeat = action.repeat?.let { AlarmRepeat.fromWire(it) } ?: existing.repeat
        val updated = existing.copy(
            title = action.title?.takeIf { it.isNotBlank() } ?: existing.title,
            date = newDate,
            time = newTime,
            triggerAtMillis = newDate.atTime(newTime).toInstant(zone).toEpochMilliseconds(),
            repeat = newRepeat,
            updatedAtMillis = System.currentTimeMillis()
        )
        alarmRepository.updateAlarm(updated)
        val res = alarmController.scheduleAlarm(updated)
        return if (res.scheduled) {
            ActionExecutionResult(true, action.spoken_response ?: "ശരി, അലാറം മാറ്റി.", resetContext = true)
        } else {
            ActionExecutionResult(false, "അലാറം മാറ്റാൻ കഴിഞ്ഞില്ല. സമയം പരിശോധിക്കുക.", resetContext = true)
        }
    }

    private suspend fun deleteAlarm(action: KuttappiAction): ActionExecutionResult {
        val id = action.id ?: return ActionExecutionResult(
            false,
            "ഏത് അലാറമാണ് ഡിലീറ്റ് ചെയ്യേണ്ടത്?",
            expectsFollowUp = true,
            resetContext = false
        )
        alarmController.cancelAlarm(id)
        val deleted = alarmRepository.deleteAlarm(id)
        return if (deleted > 0) {
            ActionExecutionResult(true, action.spoken_response ?: "ശരി, അലാറം ഡിലീറ്റ് ചെയ്തു.", resetContext = true)
        } else {
            ActionExecutionResult(false, "ആ അലാറം കണ്ടെത്താനായില്ല.", resetContext = true)
        }
    }

    private suspend fun createEventOrReminder(action: KuttappiAction, isReminder: Boolean): ActionExecutionResult {
        val dateStr = action.date ?: return ActionExecutionResult(
            false,
            if (isReminder) "ഏത് ദിവസമാണ് ഓർമ്മിപ്പിക്കേണ്ടത്?" else "ഏത് ദിവസമാണ് പരിപാടി?",
            expectsFollowUp = true,
            resetContext = false
        )
        val timeStr = action.time ?: return ActionExecutionResult(
            false,
            "എത്ര മണിക്കാണ്?",
            expectsFollowUp = true,
            resetContext = false
        )

        val date = runCatching { LocalDate.parse(dateStr) }.getOrNull()
            ?: return ActionExecutionResult(false, "തീയതി ശരിയല്ല, വീണ്ടും പറയൂ.", expectsFollowUp = true, resetContext = false)
        val time = runCatching { LocalTime.parse(timeStr) }.getOrNull()
            ?: return ActionExecutionResult(false, "സമയം ശരിയല്ല, വീണ്ടും പറയൂ.", expectsFollowUp = true, resetContext = false)

        val startInstant = date.atTime(time).toInstant(zone)
        if (startInstant <= Clock.System.now()) {
            return ActionExecutionResult(
                false,
                "ആ സമയം കഴിഞ്ഞുപോയി. മറ്റൊരു സമയം പറയാമോ?",
                expectsFollowUp = true,
                resetContext = false
            )
        }

        val endInstant = action.end_time?.let {
            runCatching { date.atTime(LocalTime.parse(it)).toInstant(zone) }.getOrNull()
        }
        val title = action.title?.takeIf { it.isNotBlank() } ?: if (isReminder) "ഓർമ്മപ്പെടുത്തൽ" else "പരിപാടി"
        val repeatRule = when (action.repeat?.lowercase()) {
            "daily" -> RepeatRule.Daily()
            "weekly" -> RepeatRule.Weekly(daysOfWeek = setOf(date.dayOfWeek.value))
            "monthly" -> RepeatRule.Monthly()
            "yearly" -> RepeatRule.Yearly()
            else -> RepeatRule.None
        }

        val minsBefore = (action.reminder_minutes_before ?: 0).coerceAtLeast(0).toLong()
        val reminderTrigger = Instant.fromEpochMilliseconds(startInstant.toEpochMilliseconds() - minsBefore * 60_000L)
        val reminder = Reminder(
            eventId = 0,
            triggerAt = if (reminderTrigger > Clock.System.now()) reminderTrigger else startInstant,
            type = if (minsBefore == 0L) ReminderType.AtEventTime else ReminderType.BeforeEvent,
            isEnabled = true
        )

        val event = Event(
            title = title,
            description = action.description.orEmpty(),
            startDateTime = startInstant,
            endDateTime = endInstant,
            location = action.location.orEmpty(),
            categoryId = if (isReminder) 2L else 1L,
            repeatRule = repeatRule
        )

        return try {
            createEventUseCase.execute(event, listOf(reminder))
            val fallback = if (isReminder) "ശരി, ഓർമ്മപ്പെടുത്തൽ സെറ്റ് ചെയ്തു!" else "ശരി, പരിപാടി സേവ് ചെയ്തു!"
            ActionExecutionResult(true, action.spoken_response ?: fallback, resetContext = true)
        } catch (e: Exception) {
            ActionExecutionResult(false, "സേവ് ചെയ്യാൻ കഴിഞ്ഞില്ല.", resetContext = true)
        }
    }

    private suspend fun editEvent(action: KuttappiAction): ActionExecutionResult {
        val id = action.id ?: return ActionExecutionResult(false, "ഏത് പരിപാടിയാണ് മാറ്റേണ്ടത്?", expectsFollowUp = true, resetContext = false)
        val existing = eventRepository.getEvent(id)
            ?: return ActionExecutionResult(false, "ആ പരിപാടി കണ്ടെത്താനായില്ല.", resetContext = true)
        val existingDt = existing.startDateTime.toLocalDateTime(zone)
        val newDate = action.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: existingDt.date
        val newTime = action.time?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: existingDt.time
        val newStart = newDate.atTime(newTime).toInstant(zone)
        val updated = existing.copy(
            title = action.title?.takeIf { it.isNotBlank() } ?: existing.title,
            description = action.description ?: existing.description,
            location = action.location ?: existing.location,
            startDateTime = newStart
        )
        val reminder = Reminder(eventId = id, triggerAt = newStart, type = ReminderType.AtEventTime, isEnabled = true)
        updateEventUseCase.execute(updated, listOf(reminder))
        return ActionExecutionResult(true, action.spoken_response ?: "ശരി, മാറ്റി.", resetContext = true)
    }

    private suspend fun deleteEvent(action: KuttappiAction): ActionExecutionResult {
        val id = action.id ?: return ActionExecutionResult(false, "ഏത് പരിപാടിയാണ് ഡിലീറ്റ് ചെയ്യേണ്ടത്?", expectsFollowUp = true, resetContext = false)
        val deleted = deleteEventUseCase.execute(id)
        return if (deleted > 0) {
            ActionExecutionResult(true, action.spoken_response ?: "ശരി, ഡിലീറ്റ് ചെയ്തു.", resetContext = true)
        } else {
            ActionExecutionResult(false, "ആ പരിപാടി കണ്ടെത്താനായില്ല.", resetContext = true)
        }
    }

    private suspend fun getCalendarEvents(action: KuttappiAction): ActionExecutionResult {
        val targetDate = action.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: Clock.System.now().toLocalDateTime(zone).date
        val alarms = alarmRepository.getAlarmsByDateRange(targetDate.toString(), targetDate.toString())
        val events = eventRepository.getAllEvents().filter { it.startDateTime.toLocalDateTime(zone).date == targetDate }

        val parts = mutableListOf<String>()
        alarms.forEach { parts.add("${it.title} അലാറം ${it.time}") }
        events.forEach {
            val t = it.startDateTime.toLocalDateTime(zone).time
            parts.add("${it.title} ${"%02d:%02d".format(t.hour, t.minute)}")
        }
        val msg = if (parts.isEmpty()) "ആ ദിവസം പരിപാടികൾ ഒന്നും ഇല്ല."
        else parts.joinToString(", ")
        return ActionExecutionResult(true, msg, resetContext = true)
    }

    private suspend fun getUpcomingEvents(): ActionExecutionResult {
        val now = Clock.System.now()
        val events = eventRepository.getUpcomingEvents(3)
        val alarms = alarmRepository.getEnabledAlarms().filter { it.triggerAtMillis > now.toEpochMilliseconds() }.take(3)
        val parts = mutableListOf<String>()
        alarms.forEach { parts.add("${it.title} അലാറം") }
        events.forEach { parts.add(it.title) }
        val msg = if (parts.isEmpty()) "വരാനിരിക്കുന്ന പരിപാടികൾ ഒന്നും ഇല്ല."
        else parts.joinToString(", ")
        return ActionExecutionResult(true, msg, resetContext = true)
    }

    private fun getCurrentDateTime(): ActionExecutionResult {
        val now = Clock.System.now().toLocalDateTime(zone)
        return ActionExecutionResult(
            true,
            "ഇപ്പോൾ സമയം ${"%02d:%02d".format(now.hour, now.minute)}, തീയതി ${now.date}.",
            resetContext = true
        )
    }
}
