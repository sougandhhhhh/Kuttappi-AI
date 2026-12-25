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
import com.daykeeper.sync.CloudSyncManager
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

data class ActionExecutionResult(
    val success: Boolean,
    val spokenResponse: String,
    val expectsFollowUp: Boolean = false,
    val resetContext: Boolean = true,
    val isErrorReaction: Boolean = false,
    val isSavedConfirmation: Boolean = false
)

/**
 * Holds partially filled event/alarm/reminder details across voice turns
 * until every required slot is filled AND the user confirms saving.
 */
data class PendingEventDraft(
    val action: String = "create_event",
    val targetId: Long? = null,
    val targetIds: List<Long> = emptyList(),
    val targetTitles: List<String> = emptyList(),
    val targetDates: List<String> = emptyList(),
    val deleteScope: String? = null,
    val title: String? = null,
    val description: String? = null,
    val location: String? = null,
    val date: String? = null,
    val time: String? = null,
    val endTime: String? = null,
    val repeat: String = "none",
    val alarmEnabled: Boolean? = null,
    val alarmMinutesBefore: Int? = null,
    val notificationEnabled: Boolean? = null,
    val reminderMinutesBefore: Int = 0,
    val askedForAlerts: Boolean = false,
    val awaitingConfirmation: Boolean = false
) {
    fun hasAllRequired(): Boolean =
        !title.isNullOrBlank() && !date.isNullOrBlank() && !time.isNullOrBlank() &&
            (action != "create_event" || !location.isNullOrBlank())

    fun merge(incoming: KuttappiAction): PendingEventDraft {
        val nextAction = when (incoming.action.lowercase().trim()) {
            "create_alarm", "create_reminder", "create_event", "edit_event", "delete_event", "edit_reminder", "delete_reminder" ->
                incoming.action.lowercase().trim()
            else -> action
        }
        val incomingIds = incoming.ids?.takeIf { it.isNotEmpty() } ?: targetIds
        val incomingTitles = incoming.titles?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: targetTitles
        val incomingDates = incoming.dates?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: targetDates
        return copy(
            action = nextAction,
            targetId = incoming.id ?: targetId,
            targetIds = incomingIds,
            targetTitles = incomingTitles,
            targetDates = incomingDates,
            deleteScope = incoming.delete_scope?.lowercase()?.trim()?.takeIf { it.isNotBlank() } ?: deleteScope,
            title = incoming.title?.takeIf { it.isNotBlank() } ?: title,
            description = incoming.description?.takeIf { it.isNotBlank() } ?: description,
            location = incoming.location?.takeIf { it.isNotBlank() } ?: location,
            date = incoming.date?.takeIf { it.isNotBlank() } ?: date,
            time = incoming.time?.takeIf { it.isNotBlank() } ?: time,
            endTime = incoming.end_time?.takeIf { it.isNotBlank() } ?: endTime,
            repeat = incoming.repeat?.takeIf { it.isNotBlank() } ?: repeat,
            alarmEnabled = incoming.alarm_enabled ?: alarmEnabled,
            alarmMinutesBefore = incoming.alarm_minutes_before ?: alarmMinutesBefore,
            notificationEnabled = incoming.notification_enabled ?: notificationEnabled,
            reminderMinutesBefore = incoming.reminder_minutes_before?.takeIf { it > 0 } ?: reminderMinutesBefore
        )
    }

    fun toPromptSummary(): String = buildString {
        appendLine("action=$action")
        if (targetId != null) appendLine("id=$targetId")
        if (targetIds.isNotEmpty()) appendLine("ids=${targetIds.joinToString(",")}")
        if (targetTitles.isNotEmpty()) appendLine("titles=${targetTitles.joinToString(",")}")
        if (targetDates.isNotEmpty()) appendLine("dates=${targetDates.joinToString(",")}")
        if (!deleteScope.isNullOrBlank()) appendLine("delete_scope=$deleteScope")
        appendLine("title=${title ?: "MISSING"}")
        appendLine("date=${date ?: "MISSING"}")
        appendLine("time=${time ?: "MISSING"}")
        appendLine("location=${location ?: "not specified"}")
        appendLine("repeat=$repeat")
        appendLine("alarm_enabled=${alarmEnabled ?: "not specified"}")
        appendLine("alarm_minutes_before=${alarmMinutesBefore ?: 0}")
        appendLine("notification_enabled=${notificationEnabled ?: "not specified"}")
        appendLine("reminder_minutes_before=$reminderMinutesBefore")
        appendLine("asked_for_alerts=$askedForAlerts")
        appendLine("awaiting_confirmation=$awaitingConfirmation")
    }.trim()

    fun toAction(): KuttappiAction = KuttappiAction(
        action = action,
        id = targetId,
        ids = targetIds.takeIf { it.isNotEmpty() },
        title = title,
        titles = targetTitles.takeIf { it.isNotEmpty() },
        description = description,
        location = location,
        date = date,
        dates = targetDates.takeIf { it.isNotEmpty() },
        time = time,
        end_time = endTime,
        repeat = repeat,
        delete_scope = deleteScope,
        alarm_enabled = alarmEnabled,
        alarm_minutes_before = alarmMinutesBefore,
        notification_enabled = notificationEnabled,
        reminder_minutes_before = reminderMinutesBefore,
        confirmed = true
    )
}

@Singleton
class KuttappiActionExecutor @Inject constructor(
    private val alarmRepository: AlarmRepository,
    private val eventRepository: EventRepository,
    private val createEventUseCase: CreateEventUseCase,
    private val updateEventUseCase: UpdateEventUseCase,
    private val deleteEventUseCase: DeleteEventUseCase,
    private val alarmController: KuttappiAlarmController,
    private val cloudSyncManager: CloudSyncManager
) {
    private val zone = TimeZone.of("Asia/Kolkata")

    fun isUnclear(action: KuttappiAction): Boolean =
        action.action.equals("unclear", ignoreCase = true)

    suspend fun buildScheduleSummary(): String {
        val alarms = runCatching { alarmRepository.getAllAlarms() }.getOrDefault(emptyList())
        val events = runCatching { eventRepository.getAllEvents() }
            .getOrDefault(emptyList())
            .sortedBy { it.startDateTime }
        val sb = StringBuilder()
        alarms.take(25).forEach {
            val period = when {
                it.time.hour < 12 -> "morning"
                it.time.hour < 16 -> "afternoon"
                it.time.hour < 20 -> "evening"
                else -> "night"
            }
            sb.appendLine("ALARM id=${it.id} title=${it.title} date=${it.date} day=${it.date.dayOfWeek.name} time=${"%02d:%02d".format(it.time.hour, it.time.minute)} period=$period enabled=${it.isEnabled}")
        }
        events.take(50).forEach {
            val dt = it.startDateTime.toLocalDateTime(zone)
            val period = when {
                dt.hour < 12 -> "morning"
                dt.hour < 16 -> "afternoon"
                dt.hour < 20 -> "evening"
                else -> "night"
            }
            val loc = it.location.ifBlank { "not specified" }
            val extra = it.description.takeIf { d -> d.isNotBlank() }?.let { d -> " notes=\"$d\"" }.orEmpty()
            sb.appendLine("EVENT id=${it.id} title=${it.title} date=${dt.date} day=${dt.date.dayOfWeek.name} time=${"%02d:%02d".format(dt.hour, dt.minute)} period=$period location=\"$loc\"$extra")
        }
        if (events.isEmpty() && alarms.isEmpty()) {
            return "NONE (There are currently NO events or alarms saved. Do not mention any event from earlier turns.)"
        }
        return sb.toString().trim()
    }

    /**
     * Handles the multi-turn slot-filling + confirmation workflow.
     * Never saves a create_* item until all required fields are filled AND user confirms.
     */
    suspend fun executeWithDraft(
        action: KuttappiAction,
        currentDraft: PendingEventDraft?,
        isMalayalam: Boolean,
        userConfirmedHint: Boolean
    ): Pair<ActionExecutionResult, PendingEventDraft?> {
        val kind = action.action.lowercase().trim()

        // Greetings, "how are you", "what is your name" -> reply naturally without asking for event fields
        if (kind == "conversation") {
            return ActionExecutionResult(
                success = true,
                spokenResponse = action.spoken_response?.takeIf { it.isNotBlank() }
                    ?: if (isMalayalam) "ഹലോ! ഞാൻ കുട്ടാപ്പി AI ആണ്. എന്ത് സഹായമാണ് വേണ്ടത്?"
                    else "Hi! I am Kuttappi AI. How can I help you?",
                expectsFollowUp = false,
                resetContext = false,
                isErrorReaction = false,
                isSavedConfirmation = false
            ) to currentDraft
        }

        // Didn't understand -> show ERROR apology reaction and ask to repeat
        if (kind == "unclear") {
            return ActionExecutionResult(
                success = false,
                spokenResponse = if (isMalayalam) "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?"
                else "Didn't understand, can you repeat please?",
                expectsFollowUp = true,
                resetContext = false,
                isErrorReaction = true
            ) to currentDraft
        }

        // Cancellation always clears the draft
        if (kind == "cancel") {
            return ActionExecutionResult(
                success = true,
                spokenResponse = action.spoken_response
                    ?: if (isMalayalam) "ശരി, റദ്ദാക്കി." else "Okay, cancelled.",
                expectsFollowUp = false,
                resetContext = true
            ) to null
        }

        // Immediate non-mutating queries
        if (currentDraft == null && kind in setOf(
                "get_calendar_events", "get_upcoming_events", "get_current_date_time",
                "edit_alarm", "delete_alarm"
            )
        ) {
            return execute(action, isMalayalam) to null
        }

        // Confirmation flow for DELETE EVENT / DELETE REMINDER (single, multiple, or timeline)
        val isDeleteFlow = (currentDraft?.action in setOf("delete_event", "delete_reminder")) ||
            kind in setOf("delete_event", "delete_reminder")
        if (isDeleteFlow) {
            val baseDraft = currentDraft?.takeIf { it.action in setOf("delete_event", "delete_reminder") }
                ?: PendingEventDraft(
                    action = "delete_event",
                    targetId = action.id,
                    targetIds = action.ids.orEmpty(),
                    targetTitles = action.titles.orEmpty(),
                    targetDates = action.dates.orEmpty(),
                    deleteScope = action.delete_scope?.lowercase()?.trim()
                )
            val merged = baseDraft.merge(action)
            val effectiveScope = merged.deleteScope ?: when {
                merged.targetIds.size >= 2 || merged.targetTitles.size >= 2 -> "multiple"
                merged.targetDates.size >= 2 -> "date"
                else -> "single"
            }

            // Timeline delete scopes: summarize ONLY the timeline, no individual event dump
            val isTimelineScope = effectiveScope in setOf(
                "today_remaining", "today", "tomorrow", "today_and_tomorrow", "date"
            )
            if (isTimelineScope) {
                val matchedEvents = if (baseDraft.awaitingConfirmation && baseDraft.targetIds.isNotEmpty()) {
                    val all = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
                    all.filter { it.id in baseDraft.targetIds }
                } else {
                    findEventsForTimeline(effectiveScope, merged)
                }
                if (matchedEvents.isEmpty()) {
                    val emptyMsg = when (effectiveScope) {
                        "today_remaining" -> if (isMalayalam) "ഇന്ന് ഇനി പരിപാടികൾ ഒന്നും ഇല്ല." else "There are no events left today."
                        "today" -> if (isMalayalam) "ഇന്ന് പരിപാടികൾ ഒന്നും ഇല്ല." else "There are no events today."
                        "tomorrow" -> if (isMalayalam) "നാളെ പരിപാടികൾ ഒന്നും ഇല്ല." else "There are no events tomorrow."
                        "today_and_tomorrow" -> if (isMalayalam) "ഇന്നും നാളെയും പരിപാടികൾ ഒന്നും ഇല്ല." else "There are no events for today and tomorrow."
                        else -> if (isMalayalam) "ആ സമയപരിധിയിൽ പരിപാടികൾ ഒന്നും ഇല്ല." else "There are no events in that timeline."
                    }
                    return ActionExecutionResult(
                        success = true,
                        spokenResponse = emptyMsg,
                        expectsFollowUp = false,
                        resetContext = true
                    ) to null
                }

                val resolvedDraft = merged.copy(
                    deleteScope = effectiveScope,
                    targetIds = matchedEvents.map { it.id },
                    targetTitles = matchedEvents.map { it.title }
                )

                if (baseDraft.awaitingConfirmation && (action.confirmed || userConfirmedHint)) {
                    return deleteMultipleEvents(resolvedDraft.targetIds, effectiveScope, isMalayalam) to null
                }

                val confirmMsg = buildTimelineDeleteConfirmationPrompt(effectiveScope, resolvedDraft, isMalayalam)
                return ActionExecutionResult(
                    success = true,
                    spokenResponse = confirmMsg,
                    expectsFollowUp = true,
                    resetContext = false
                ) to resolvedDraft.copy(awaitingConfirmation = true)
            }

            // Multiple specific events (2+): summarize ONLY the event names
            if (effectiveScope == "multiple" || merged.targetIds.size >= 2 || merged.targetTitles.size >= 2) {
                val matchedEvents = if (baseDraft.awaitingConfirmation && baseDraft.targetIds.isNotEmpty()) {
                    val all = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
                    all.filter { it.id in baseDraft.targetIds }
                } else {
                    findMatchingEvents(merged)
                }
                if (matchedEvents.isEmpty()) {
                    return ActionExecutionResult(
                        success = false,
                        spokenResponse = if (isMalayalam) "ഏത് പരിപാടികളാണ് ഡിലീറ്റ് ചെയ്യേണ്ടത് എന്ന് വ്യക്തമല്ല. പേരുകൾ പറയാമോ?"
                        else "I couldn't find those events. Could you say their names?",
                        expectsFollowUp = true,
                        resetContext = false,
                        isErrorReaction = true
                    ) to null
                }
                if (matchedEvents.size == 1) {
                    val single = matchedEvents.first()
                    val dt = single.startDateTime.toLocalDateTime(zone)
                    val resolvedDraft = merged.copy(
                        deleteScope = "single",
                        targetId = single.id,
                        targetIds = listOf(single.id),
                        title = single.title,
                        date = dt.date.toString(),
                        time = "%02d:%02d".format(dt.hour, dt.minute),
                        location = single.location
                    )
                    if (baseDraft.awaitingConfirmation && (action.confirmed || userConfirmedHint)) {
                        return deleteEvent(resolvedDraft.toAction(), isMalayalam) to null
                    }
                    return ActionExecutionResult(
                        success = true,
                        spokenResponse = buildDeleteConfirmationPrompt(resolvedDraft, isMalayalam),
                        expectsFollowUp = true,
                        resetContext = false
                    ) to resolvedDraft.copy(awaitingConfirmation = true)
                }

                val resolvedDraft = merged.copy(
                    deleteScope = "multiple",
                    targetIds = matchedEvents.map { it.id },
                    targetTitles = matchedEvents.map { it.title }
                )
                if (baseDraft.awaitingConfirmation && (action.confirmed || userConfirmedHint)) {
                    return deleteMultipleEvents(resolvedDraft.targetIds, "multiple", isMalayalam) to null
                }
                val confirmMsg = buildMultipleDeleteConfirmationPrompt(resolvedDraft.targetTitles, isMalayalam)
                return ActionExecutionResult(
                    success = true,
                    spokenResponse = confirmMsg,
                    expectsFollowUp = true,
                    resetContext = false
                ) to resolvedDraft.copy(awaitingConfirmation = true)
            }

            // Single event: summarize ONLY the time and event name
            val matched = findMatchingEvent(merged)
            if (matched == null) {
                return ActionExecutionResult(
                    success = false,
                    spokenResponse = if (isMalayalam) "ഏത് പരിപാടിയാണ് ഡിലീറ്റ് ചെയ്യേണ്ടത് എന്ന് വ്യക്തമല്ല. പേരും തീയതിയും പറയാമോ?"
                    else "I couldn't tell which event to delete. Could you say its name and date?",
                    expectsFollowUp = true,
                    resetContext = false,
                    isErrorReaction = true
                ) to null
            }

            val dt = matched.startDateTime.toLocalDateTime(zone)
            val resolvedDraft = merged.copy(
                deleteScope = "single",
                targetId = matched.id,
                targetIds = listOf(matched.id),
                title = matched.title,
                date = dt.date.toString(),
                time = "%02d:%02d".format(dt.hour, dt.minute),
                location = matched.location
            )

            if (baseDraft.awaitingConfirmation && (action.confirmed || userConfirmedHint)) {
                val res = deleteEvent(resolvedDraft.toAction(), isMalayalam)
                return res to null
            }

            val confirmMsg = buildDeleteConfirmationPrompt(resolvedDraft, isMalayalam)
            return ActionExecutionResult(
                success = true,
                spokenResponse = confirmMsg,
                expectsFollowUp = true,
                resetContext = false
            ) to resolvedDraft.copy(awaitingConfirmation = true)
        }

        // Confirmation flow for EDIT EVENT / EDIT REMINDER
        val isEditFlow = (currentDraft?.action in setOf("edit_event", "edit_reminder")) ||
            kind in setOf("edit_event", "edit_reminder")
        if (isEditFlow) {
            val baseDraft = currentDraft?.takeIf { it.action in setOf("edit_event", "edit_reminder") }
                ?: PendingEventDraft(action = "edit_event", targetId = action.id)
            val merged = baseDraft.merge(action)
            val matched = findMatchingEvent(merged)
            if (matched == null) {
                return ActionExecutionResult(
                    success = false,
                    spokenResponse = if (isMalayalam) "ഏത് പരിപാടിയാണ് മാറ്റേണ്ടത്? പേരും തീയതിയും പറയാമോ?"
                    else "Which event should I update? Please say its name and date.",
                    expectsFollowUp = true,
                    resetContext = false,
                    isErrorReaction = true
                ) to null
            }

            val dt = matched.startDateTime.toLocalDateTime(zone)
            val resolvedDraft = merged.copy(
                targetId = matched.id,
                title = merged.title ?: matched.title,
                date = merged.date ?: dt.date.toString(),
                time = merged.time ?: "%02d:%02d".format(dt.hour, dt.minute),
                location = merged.location ?: matched.location
            )

            if (baseDraft.awaitingConfirmation && (action.confirmed || userConfirmedHint)) {
                val res = editEvent(resolvedDraft.toAction(), isMalayalam)
                return res to null
            }

            val confirmMsg = buildEditConfirmationPrompt(resolvedDraft, isMalayalam)
            return ActionExecutionResult(
                success = true,
                spokenResponse = confirmMsg,
                expectsFollowUp = true,
                resetContext = false
            ) to resolvedDraft.copy(awaitingConfirmation = true)
        }

        // Slot-filling for create_event / create_alarm / create_reminder (or continuing an active draft)
        val isCreateFlow = currentDraft != null || kind in setOf("create_event", "create_alarm", "create_reminder", "clarify")
        if (isCreateFlow) {
            val baseDraft = currentDraft ?: PendingEventDraft(
                action = if (kind in setOf("create_alarm", "create_reminder", "create_event")) kind else "create_event"
            )
            val updated = baseDraft.merge(action)

            // Check if the user is confirming an already-repeated draft
            val isConfirming = baseDraft.awaitingConfirmation && (action.confirmed || userConfirmedHint)
            if (isConfirming && updated.hasAllRequired()) {
                // Save now!
                val saveResult = execute(updated.toAction(), isMalayalam)
                return if (saveResult.success) {
                    saveResult to null
                } else {
                    // e.g. time is in the past -> ask again with draft preserved
                    saveResult to updated.copy(awaitingConfirmation = false, time = null)
                }
            }

            // If still missing required details, ask specifically for what's missing
            val missingPrompt = when {
                updated.title.isNullOrBlank() ->
                    action.clarification_question?.takeIf { it.isNotBlank() }
                        ?: if (isMalayalam) "പരിപാടിയുടെ പേര് എന്താണ്?" else "What is the event name?"
                updated.date.isNullOrBlank() ->
                    action.clarification_question?.takeIf { it.isNotBlank() }
                        ?: if (isMalayalam) "ഏത് ദിവസമാണ് ${updated.title}?" else "Which date is ${updated.title}?"
                updated.time.isNullOrBlank() ->
                    action.clarification_question?.takeIf { it.isNotBlank() }
                        ?: if (isMalayalam) "എത്ര മണിക്കാണ് ${updated.title}?" else "What time is ${updated.title}?"
                updated.action == "create_event" && updated.location.isNullOrBlank() ->
                    action.clarification_question?.takeIf { it.isNotBlank() }
                        ?: if (isMalayalam) "സ്ഥലം എവിടെയാണ്?" else "Where is the location?"
                action.needs_clarification && !action.clarification_question.isNullOrBlank() ->
                    action.clarification_question
                else -> null
            }

            if (missingPrompt != null) {
                return ActionExecutionResult(
                    success = true,
                    spokenResponse = missingPrompt,
                    expectsFollowUp = true,
                    resetContext = false
                ) to updated.copy(awaitingConfirmation = false)
            }

            // For events where user hasn't mentioned alarm/notification yet, ask ONCE before confirming
            val alertsUnspecified = updated.action == "create_event" &&
                updated.alarmEnabled == null &&
                updated.notificationEnabled == null &&
                !baseDraft.askedForAlerts
            if (alertsUnspecified) {
                return ActionExecutionResult(
                    success = true,
                    spokenResponse = if (isMalayalam) {
                        "അലാറവും നോട്ടിഫിക്കേഷനും വേണോ? വേണമെങ്കിൽ എത്ര മിനിറ്റ് മുമ്പ് വേണമെന്ന് പറയാമോ?"
                    } else {
                        "Would you like to turn on an alarm or notification? If yes, how many minutes before?"
                    },
                    expectsFollowUp = true,
                    resetContext = false
                ) to updated.copy(askedForAlerts = true, awaitingConfirmation = false)
            }

            // All details are ready -> REPEAT everything (including exact alert summary) and ask for confirmation!
            val summary = buildConfirmationPrompt(updated, isMalayalam)
            return ActionExecutionResult(
                success = true,
                spokenResponse = summary,
                expectsFollowUp = true,
                resetContext = false
            ) to updated.copy(askedForAlerts = true, awaitingConfirmation = true)
        }

        return execute(action, isMalayalam) to null
    }

    private suspend fun findMatchingEvent(draft: PendingEventDraft): Event? {
        val all = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
        draft.targetId?.let { tid ->
            all.firstOrNull { it.id == tid }?.let { return it }
        }
        val queryTitle = draft.title?.trim()?.lowercase().orEmpty()
        val queryDate = draft.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (queryTitle.isNotBlank()) {
            val byTitleAndDate = all.filter { ev ->
                val matchesTitle = ev.title.lowercase().contains(queryTitle) || queryTitle.contains(ev.title.lowercase())
                val matchesDate = queryDate == null || ev.startDateTime.toLocalDateTime(zone).date == queryDate
                matchesTitle && matchesDate
            }
            if (byTitleAndDate.size == 1) return byTitleAndDate.first()
            if (byTitleAndDate.isNotEmpty()) return byTitleAndDate.firstOrNull { it.startDateTime >= Clock.System.now() } ?: byTitleAndDate.first()
        }
        if (queryDate != null) {
            val byDate = all.filter { it.startDateTime.toLocalDateTime(zone).date == queryDate }
            if (byDate.size == 1) return byDate.first()
        }
        return null
    }

    private suspend fun findMatchingEvents(draft: PendingEventDraft): List<Event> {
        val all = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
        if (draft.targetIds.isNotEmpty()) {
            val byIds = all.filter { it.id in draft.targetIds }
            if (byIds.isNotEmpty()) return byIds
        }
        if (draft.targetTitles.isNotEmpty()) {
            val lowered = draft.targetTitles.map { it.trim().lowercase() }.filter { it.isNotBlank() }
            return all.filter { ev ->
                val evTitle = ev.title.lowercase()
                lowered.any { q -> evTitle.contains(q) || q.contains(evTitle) }
            }
        }
        return emptyList()
    }

    private suspend fun findEventsForTimeline(scope: String, draft: PendingEventDraft): List<Event> {
        val now = Clock.System.now()
        val today = now.toLocalDateTime(zone).date
        val tomorrow = today.plus(DatePeriod(days = 1))
        val all = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
        return when (scope) {
            "today_remaining" -> all.filter {
                it.startDateTime.toLocalDateTime(zone).date == today && it.startDateTime >= now
            }
            "today" -> all.filter { it.startDateTime.toLocalDateTime(zone).date == today }
            "tomorrow" -> all.filter { it.startDateTime.toLocalDateTime(zone).date == tomorrow }
            "today_and_tomorrow" -> all.filter {
                val d = it.startDateTime.toLocalDateTime(zone).date
                d == today || d == tomorrow
            }
            "date" -> {
                val requestedDates = buildSet {
                    draft.date?.let { runCatching { LocalDate.parse(it) }.getOrNull()?.let(::add) }
                    draft.targetDates.forEach { dStr ->
                        runCatching { LocalDate.parse(dStr) }.getOrNull()?.let(::add)
                    }
                }
                if (requestedDates.isEmpty()) emptyList()
                else all.filter { it.startDateTime.toLocalDateTime(zone).date in requestedDates }
            }
            else -> emptyList()
        }
    }

    private fun buildDeleteConfirmationPrompt(draft: PendingEventDraft, isMalayalam: Boolean): String {
        val timeText = draft.time?.let {
            runCatching {
                val t = LocalTime.parse(it)
                if (isMalayalam) formatSpokenTimeMalayalam(t) else "%d:%02d %s".format(
                    when { t.hour == 0 -> 12; t.hour > 12 -> t.hour - 12; else -> t.hour },
                    t.minute,
                    if (t.hour >= 12) "PM" else "AM"
                )
            }.getOrDefault(it)
        }.orEmpty()
        val cleanTitle = cleanDisplayText(draft.title.orEmpty())
        // Single delete: ONLY time and event name, no other details
        return if (isMalayalam) {
            "ശരി, $timeText, $cleanTitle.\nഇത് ഡിലീറ്റ് ചെയ്യട്ടെ?"
        } else {
            "$timeText, $cleanTitle.\nShould I delete this?"
        }
    }

    private fun buildMultipleDeleteConfirmationPrompt(titles: List<String>, isMalayalam: Boolean): String {
        val joined = titles.map { cleanDisplayText(it) }.filter { it.isNotBlank() }.joinToString(", ")
        // Two or more specific events: ONLY the event names
        return if (isMalayalam) {
            "$joined എന്നിവ.\nഈ പരിപാടികൾ ഡിലീറ്റ് ചെയ്യട്ടെ?"
        } else {
            "$joined.\nShould I delete these events?"
        }
    }

    private fun buildTimelineDeleteConfirmationPrompt(
        scope: String,
        draft: PendingEventDraft,
        isMalayalam: Boolean
    ): String = when (scope) {
        "today_remaining" -> if (isMalayalam) {
            "ഇന്ന് ബാക്കിയുള്ള എല്ലാ പരിപാടികളും ഡിലീറ്റ് ചെയ്യട്ടെ?"
        } else {
            "Should I delete everything left today?"
        }
        "today" -> if (isMalayalam) {
            "ഇന്നത്തെ എല്ലാ പരിപാടികളും ഡിലീറ്റ് ചെയ്യട്ടെ?"
        } else {
            "Should I delete all events for today?"
        }
        "tomorrow" -> if (isMalayalam) {
            "നാളത്തെ എല്ലാ പരിപാടികളും ഡിലീറ്റ് ചെയ്യട്ടെ?"
        } else {
            "Should I delete all events for tomorrow?"
        }
        "today_and_tomorrow" -> if (isMalayalam) {
            "ഇന്നും നാളെയുമുള്ള എല്ലാ പരിപാടികളും ഡിലീറ്റ് ചെയ്യട്ടെ?"
        } else {
            "Should I delete all events for today and tomorrow?"
        }
        else -> {
            val dateLabels = buildList {
                if (draft.targetDates.isNotEmpty()) {
                    draft.targetDates.forEach { dStr -> add(formatFullDate(dStr, isMalayalam)) }
                } else if (!draft.date.isNullOrBlank()) {
                    add(formatFullDate(draft.date, isMalayalam))
                }
            }.joinToString(", ")
            if (isMalayalam) {
                "$dateLabels-ലെ എല്ലാ പരിപാടികളും ഡിലീറ്റ് ചെയ്യട്ടെ?"
            } else {
                "Should I delete all events for $dateLabels?"
            }
        }
    }

    private fun formatFullDate(dateStr: String, isMalayalam: Boolean): String =
        runCatching {
            val d = LocalDate.parse(dateStr)
            val fullMonth = if (isMalayalam) malayalamMonthName(d.monthNumber) else englishMonthName(d.monthNumber)
            "${d.dayOfMonth} $fullMonth"
        }.getOrDefault(dateStr)

    private suspend fun deleteMultipleEvents(
        ids: List<Long>,
        scope: String,
        isMalayalam: Boolean
    ): ActionExecutionResult {
        val allAlarms = runCatching { alarmRepository.getAllAlarms() }.getOrDefault(emptyList())
        var deletedCount = 0
        for (id in ids.distinct()) {
            val existing = eventRepository.getEvent(id) ?: continue
            val deleted = deleteEventUseCase.execute(id)
            if (deleted > 0) {
                deletedCount++
                val dt = existing.startDateTime.toLocalDateTime(zone)
                allAlarms
                    .filter { it.date == dt.date && it.title.equals(existing.title, ignoreCase = true) }
                    .forEach { a ->
                        alarmController.cancelAlarm(a.id)
                        alarmRepository.deleteAlarm(a.id)
                    }
                cloudSyncManager.pushDelete(existing.title, existing.startDateTime.toEpochMilliseconds())
            }
        }
        return if (deletedCount > 0) {
            val msg = when (scope) {
                "today_remaining" -> if (isMalayalam) "ഇന്ന് ബാക്കിയുള്ള പരിപാടികളെല്ലാം ഡിലീറ്റ് ചെയ്തു!" else "Deleted everything left today!"
                "today" -> if (isMalayalam) "ഇന്നത്തെ പരിപാടികളെല്ലാം ഡിലീറ്റ് ചെയ്തു!" else "Deleted all events for today!"
                "tomorrow" -> if (isMalayalam) "നാളത്തെ പരിപാടികളെല്ലാം ഡിലീറ്റ് ചെയ്തു!" else "Deleted all events for tomorrow!"
                "today_and_tomorrow" -> if (isMalayalam) "ഇന്നും നാളെയുമുള്ള പരിപാടികളെല്ലാം ഡിലീറ്റ് ചെയ്തു!" else "Deleted all events for today and tomorrow!"
                else -> if (isMalayalam) "$deletedCount പരിപാടികൾ വിജയകരമായി ഡിലീറ്റ് ചെയ്തു!" else "Deleted $deletedCount events!"
            }
            ActionExecutionResult(
                success = true,
                spokenResponse = msg,
                resetContext = true,
                isSavedConfirmation = true
            )
        } else {
            ActionExecutionResult(
                success = false,
                spokenResponse = if (isMalayalam) "ആ പരിപാടികൾ കണ്ടെത്താനായില്ല." else "Couldn't find those events.",
                resetContext = true,
                isErrorReaction = true
            )
        }
    }

    private fun buildEditConfirmationPrompt(draft: PendingEventDraft, isMalayalam: Boolean): String {
        val dateText = draft.date?.let {
            runCatching {
                val d = LocalDate.parse(it)
                val fullMonth = if (isMalayalam) malayalamMonthName(d.monthNumber) else englishMonthName(d.monthNumber)
                "${d.dayOfMonth} $fullMonth ${d.year}"
            }.getOrDefault(it)
        }.orEmpty()
        val timeText = draft.time?.let {
            runCatching {
                val t = LocalTime.parse(it)
                if (isMalayalam) formatSpokenTimeMalayalam(t) else "%d:%02d %s".format(
                    when { t.hour == 0 -> 12; t.hour > 12 -> t.hour - 12; else -> t.hour },
                    t.minute,
                    if (t.hour >= 12) "PM" else "AM"
                )
            }.getOrDefault(it)
        }.orEmpty()
        val locPart = draft.location?.takeIf { it.isNotBlank() }?.let {
            if (isMalayalam) ", സ്ഥലം ${cleanDisplayText(it)}" else ", at ${cleanDisplayText(it)}"
        }.orEmpty()
        val cleanTitle = cleanDisplayText(draft.title.orEmpty())
        return if (isMalayalam) {
            "ശരി, ഞാൻ ആവർത്തിക്കാം: $dateText, $cleanTitle, സമയം $timeText$locPart.\nഇത് അപ്‌ഡേറ്റ് ചെയ്യട്ടെ?"
        } else {
            "Let me repeat the update: $dateText, $cleanTitle, at $timeText$locPart.\nShould I update this?"
        }
    }

    private fun formatLeadTime(mins: Int, isMalayalam: Boolean): String = when {
        mins <= 0 -> if (isMalayalam) "പരിപാടി സമയത്ത്" else "at event time"
        mins % 60 == 0 -> {
            val hrs = mins / 60
            if (isMalayalam) "$hrs മണിക്കൂർ മുമ്പ്" else "$hrs hour${if (hrs > 1) "s" else ""} before"
        }
        else -> if (isMalayalam) "$mins മിനിറ്റ് മുമ്പ്" else "$mins minutes before"
    }

    private fun malayalamMonthName(monthNumber: Int): String = when (monthNumber) {
        1 -> "ജനുവരി"
        2 -> "ഫെബ്രുവരി"
        3 -> "മാർച്ച്"
        4 -> "ഏപ്രിൽ"
        5 -> "മെയ്"
        6 -> "ജൂൺ"
        7 -> "ജൂലൈ"
        8 -> "ഓഗസ്റ്റ്"
        9 -> "സെപ്റ്റംബർ"
        10 -> "ഒക്ടോബർ"
        11 -> "നവംബർ"
        12 -> "ഡിസംബർ"
        else -> ""
    }

    private fun englishMonthName(monthNumber: Int): String = when (monthNumber) {
        1 -> "January"
        2 -> "February"
        3 -> "March"
        4 -> "April"
        5 -> "May"
        6 -> "June"
        7 -> "July"
        8 -> "August"
        9 -> "September"
        10 -> "October"
        11 -> "November"
        12 -> "December"
        else -> ""
    }

    private fun formatSpokenDateLabel(date: LocalDate, isMalayalam: Boolean): String {
        val today = Clock.System.now().toLocalDateTime(zone).date
        val tomorrow = today.plus(DatePeriod(days = 1))
        return when (date) {
            today -> if (isMalayalam) "ഇന്ന്" else "today"
            tomorrow -> if (isMalayalam) "നാളെ" else "tomorrow"
            else -> {
                val fullMonth = if (isMalayalam) malayalamMonthName(date.monthNumber) else englishMonthName(date.monthNumber)
                "${date.dayOfMonth} $fullMonth"
            }
        }
    }

    private fun formatSpokenTimeMalayalam(time: LocalTime, withAtSuffix: Boolean = true): String {
        val period = when {
            time.hour < 12 -> "രാവിലെ"
            time.hour < 16 -> "ഉച്ചയ്ക്ക്"
            time.hour < 20 -> "വൈകിട്ട്"
            else -> "രാത്രി"
        }
        val h12 = when {
            time.hour == 0 -> 12
            time.hour > 12 -> time.hour - 12
            else -> time.hour
        }
        // Natural Malayalam speech: 1 o'clock is "ഒരു മണി" (oru mani), NOT "ഒന്ന് മണി"
        val timePhrase = when {
            h12 == 1 && time.minute == 0 -> if (withAtSuffix) "ഒരു മണിക്ക്" else "ഒരു മണി"
            h12 == 1 && time.minute == 30 -> if (withAtSuffix) "ഒന്നരയ്ക്ക്" else "ഒന്നര"
            h12 == 1 && time.minute == 15 -> if (withAtSuffix) "ഒന്നേ കാലിന്" else "ഒന്നേ കാൽ"
            h12 == 1 && time.minute == 45 -> if (withAtSuffix) "ഒന്നേ മുക്കാലിന്" else "ഒന്നേ മുക്കാൽ"
            time.minute == 0 -> if (withAtSuffix) "$h12 മണിക്ക്" else "$h12 മണി"
            time.minute == 30 -> if (withAtSuffix) "$h12 അരയ്ക്ക്" else "$h12 അര"
            time.minute == 15 -> if (withAtSuffix) "$h12 കാലിന്" else "$h12 കാൽ"
            time.minute == 45 -> if (withAtSuffix) "$h12 മുക്കാലിന്" else "$h12 മുക്കാൽ"
            else -> if (withAtSuffix) "$h12:%02d-ന്".format(time.minute) else "$h12:%02d".format(time.minute)
        }
        return "$period $timePhrase"
    }

    private fun formatSpokenEventSentence(
        time: LocalTime,
        title: String,
        location: String,
        isMalayalam: Boolean
    ): String {
        val cleanTitle = cleanDisplayText(title)
        val cleanLoc = cleanDisplayText(location)
        val timeText = if (isMalayalam) {
            formatSpokenTimeMalayalam(time, withAtSuffix = true)
        } else {
            val h12 = when { time.hour == 0 -> 12; time.hour > 12 -> time.hour - 12; else -> time.hour }
            val ampm = if (time.hour >= 12) "PM" else "AM"
            "%d:%02d %s".format(h12, time.minute, ampm)
        }
        return if (isMalayalam) {
            if (cleanLoc.isNotBlank()) "$timeText $cleanTitle ഉണ്ട്, സ്ഥലം $cleanLoc."
            else "$timeText $cleanTitle ഉണ്ട്."
        } else {
            if (cleanLoc.isNotBlank()) "At $timeText, $cleanTitle at $cleanLoc."
            else "At $timeText, $cleanTitle."
        }
    }

    private fun buildConfirmationPrompt(draft: PendingEventDraft, isMalayalam: Boolean): String {
        val dateText = draft.date?.let {
            runCatching { formatSpokenDateLabel(LocalDate.parse(it), isMalayalam) }.getOrDefault(it)
        }.orEmpty()

        val timeText = draft.time?.let {
            runCatching {
                val t = LocalTime.parse(it)
                if (isMalayalam) {
                    formatSpokenTimeMalayalam(t, withAtSuffix = true)
                } else {
                    val h12 = when {
                        t.hour == 0 -> 12
                        t.hour > 12 -> t.hour - 12
                        else -> t.hour
                    }
                    val ampm = if (t.hour >= 12) "PM" else "AM"
                    "%d:%02d %s".format(h12, t.minute, ampm)
                }
            }.getOrDefault(it)
        }.orEmpty()

        val locPart = draft.location?.takeIf { it.isNotBlank() }?.let {
            if (isMalayalam) ", സ്ഥലം ${cleanDisplayText(it)}" else ", at ${cleanDisplayText(it)}"
        }.orEmpty()

        val hasAlarm = draft.action == "create_alarm" || draft.alarmEnabled == true
        val hasNotif = draft.action == "create_reminder" || draft.notificationEnabled == true
        val alarmMins = draft.alarmMinutesBefore ?: draft.reminderMinutesBefore
        val notifMins = draft.reminderMinutesBefore

        val alertSummary = when {
            hasAlarm && hasNotif -> if (isMalayalam) {
                ", അലാറം ${formatLeadTime(alarmMins, true)}, നോട്ടിഫിക്കേഷൻ ${formatLeadTime(notifMins, true)}"
            } else {
                ", alarm ${formatLeadTime(alarmMins, false)} and notification ${formatLeadTime(notifMins, false)}"
            }
            hasAlarm -> if (isMalayalam) {
                ", അലാറം ${formatLeadTime(alarmMins, true)}"
            } else {
                ", alarm ${formatLeadTime(alarmMins, false)}"
            }
            hasNotif -> if (isMalayalam) {
                ", നോട്ടിഫിക്കേഷൻ ${formatLeadTime(notifMins, true)}"
            } else {
                ", notification ${formatLeadTime(notifMins, false)}"
            }
            else -> if (isMalayalam) ", അലർട്ട് ഒന്നും നൽകിയിട്ടില്ല" else ", no alert details given"
        }

        val cleanTitle = cleanDisplayText(draft.title.orEmpty())
        // Natural Malayalam order: Date (ഇന്ന്/നാളെ/date) -> Time (മണിക്ക്) -> Event Name -> Place -> Alerts
        return if (isMalayalam) {
            "ശരി, ഞാൻ ആവർത്തിക്കാം: $dateText $timeText $cleanTitle ഉണ്ട്$locPart$alertSummary.\nഇത് സേവ് ചെയ്യട്ടെ?"
        } else {
            "Got it. Let me repeat: $dateText at $timeText, $cleanTitle$locPart$alertSummary.\nShould I save this?"
        }
    }

    private fun cleanDisplayText(text: String): String {
        val trimmed = text.trim().replace(Regex("\\s+"), " ")
        if (trimmed.isEmpty()) return trimmed
        // Apply nice Title Case only to ASCII/English segments while keeping short acronyms (e.g. BJP) uppercase
        return trimmed.split(" ").joinToString(" ") { word ->
            val allAscii = word.all { it.code < 128 }
            when {
                !allAscii -> word
                word.length in 2..4 && word == word.uppercase() && word.all { it.isLetter() } -> word
                else -> word.lowercase().replaceFirstChar { it.uppercase() }
            }
        }
    }

    suspend fun execute(action: KuttappiAction, isMalayalam: Boolean = false): ActionExecutionResult {
        if (action.needs_clarification && !action.clarification_question.isNullOrBlank()) {
            return ActionExecutionResult(
                success = true,
                spokenResponse = action.clarification_question,
                expectsFollowUp = true,
                resetContext = false
            )
        }

        return when (action.action.lowercase().trim()) {
            "create_alarm" -> createAlarm(action, isMalayalam)
            "edit_alarm" -> editAlarm(action, isMalayalam)
            "delete_alarm" -> deleteAlarm(action, isMalayalam)
            "create_reminder" -> createEventOrReminder(action, isReminder = true, isMalayalam = isMalayalam)
            "create_event" -> createEventOrReminder(action, isReminder = false, isMalayalam = isMalayalam)
            "edit_reminder", "edit_event" -> editEvent(action, isMalayalam)
            "delete_reminder", "delete_event" -> deleteEvent(action, isMalayalam)
            "get_calendar_events" -> getCalendarEvents(action, isMalayalam)
            "get_upcoming_events" -> getUpcomingEvents(isMalayalam)
            "get_current_date_time" -> getCurrentDateTime(isMalayalam)
            "cancel" -> ActionExecutionResult(
                success = true,
                spokenResponse = action.spoken_response
                    ?: if (isMalayalam) "ശരി, റദ്ദാക്കി." else "Okay, cancelled.",
                expectsFollowUp = false,
                resetContext = true
            )
            else -> ActionExecutionResult(
                success = false,
                spokenResponse = action.clarification_question
                    ?: action.spoken_response
                    ?: if (isMalayalam) "എനിക്ക് മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?" else "I didn't catch that. Could you repeat?",
                expectsFollowUp = true,
                resetContext = false
            )
        }
    }

    private suspend fun createAlarm(action: KuttappiAction, isMalayalam: Boolean): ActionExecutionResult {
        val dateStr = action.date ?: return ActionExecutionResult(
            success = false,
            spokenResponse = if (isMalayalam) "ഏത് ദിവസമാണ് അലാറം വെക്കേണ്ടത്?" else "Which date should I set the alarm?",
            expectsFollowUp = true,
            resetContext = false
        )
        val timeStr = action.time ?: return ActionExecutionResult(
            success = false,
            spokenResponse = if (isMalayalam) "എത്ര മണിക്കാണ് അലാറം വെക്കേണ്ടത്?" else "What time should I set the alarm?",
            expectsFollowUp = true,
            resetContext = false
        )

        val date = runCatching { LocalDate.parse(dateStr) }.getOrNull()
            ?: return ActionExecutionResult(
                false,
                if (isMalayalam) "തീയതി ശരിയല്ല, ഒന്നുകൂടി പറയാമോ?" else "Invalid date, please say it again.",
                expectsFollowUp = true,
                resetContext = false
            )
        val time = runCatching { LocalTime.parse(timeStr) }.getOrNull()
            ?: return ActionExecutionResult(
                false,
                if (isMalayalam) "സമയം ശരിയല്ല, ഒന്നുകൂടി പറയാമോ?" else "Invalid time, please say it again.",
                expectsFollowUp = true,
                resetContext = false
            )

        val repeat = AlarmRepeat.fromWire(action.repeat)
        val triggerMillis = date.atTime(time).toInstant(zone).toEpochMilliseconds()
        if (repeat == AlarmRepeat.NONE && triggerMillis <= System.currentTimeMillis()) {
            return ActionExecutionResult(
                success = false,
                spokenResponse = if (isMalayalam) "ആ സമയം കഴിഞ്ഞുപോയി. മറ്റൊരു സമയം പറയാമോ?" else "That time has already passed. Please give a future time.",
                expectsFollowUp = true,
                resetContext = false
            )
        }

        val title = action.title?.takeIf { it.isNotBlank() } ?: if (isMalayalam) "അലാറം" else "Alarm"
        val alarm = Alarm(
            title = title,
            date = date,
            time = time,
            triggerAtMillis = triggerMillis,
            repeat = repeat,
            isEnabled = true
        )

        val id = runCatching { alarmRepository.insertAlarm(alarm) }.getOrElse {
            return ActionExecutionResult(
                false,
                if (isMalayalam) "അലാറം സേവ് ചെയ്യാൻ കഴിഞ്ഞില്ല." else "Could not save the alarm.",
                resetContext = true
            )
        }

        val scheduleResult = alarmController.scheduleAlarm(alarm.withId(id))
        if (!scheduleResult.scheduled) {
            alarmRepository.deleteAlarm(id)
            return ActionExecutionResult(
                success = false,
                spokenResponse = if (isMalayalam) "അലാറം സെറ്റ് ചെയ്യാൻ കഴിഞ്ഞില്ല. അലാറം പെർമിഷൻ പരിശോധിക്കുക."
                else "Could not schedule the alarm. Please check alarm permission.",
                resetContext = true
            )
        }

        return ActionExecutionResult(
            success = true,
            spokenResponse = if (isMalayalam) "ശരി, $title അലാറം സെറ്റ് ചെയ്തു!" else "Done! Your alarm for $title is saved.",
            expectsFollowUp = false,
            resetContext = true,
            isSavedConfirmation = true
        )
    }

    private suspend fun editAlarm(action: KuttappiAction, isMalayalam: Boolean): ActionExecutionResult {
        val id = action.id ?: return ActionExecutionResult(
            false,
            if (isMalayalam) "ഏത് അലാറമാണ് മാറ്റേണ്ടത്?" else "Which alarm would you like to change?",
            expectsFollowUp = true,
            resetContext = false
        )
        val existing = alarmRepository.getAlarm(id)
            ?: return ActionExecutionResult(
                false,
                if (isMalayalam) "ആ അലാറം കണ്ടെത്താനായില്ല." else "I couldn't find that alarm.",
                resetContext = true
            )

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
            ActionExecutionResult(
                true,
                action.spoken_response ?: if (isMalayalam) "ശരി, അലാറം മാറ്റി." else "Done, alarm updated.",
                resetContext = true
            )
        } else {
            ActionExecutionResult(
                false,
                if (isMalayalam) "അലാറം മാറ്റാൻ കഴിഞ്ഞില്ല." else "Could not update the alarm.",
                resetContext = true
            )
        }
    }

    private suspend fun deleteAlarm(action: KuttappiAction, isMalayalam: Boolean): ActionExecutionResult {
        val id = action.id ?: return ActionExecutionResult(
            false,
            if (isMalayalam) "ഏത് അലാറമാണ് ഡിലീറ്റ് ചെയ്യേണ്ടത്?" else "Which alarm should I delete?",
            expectsFollowUp = true,
            resetContext = false
        )
        alarmController.cancelAlarm(id)
        val deleted = alarmRepository.deleteAlarm(id)
        return if (deleted > 0) {
            ActionExecutionResult(
                true,
                action.spoken_response ?: if (isMalayalam) "ശരി, അലാറം ഡിലീറ്റ് ചെയ്തു." else "Done, alarm deleted.",
                resetContext = true
            )
        } else {
            ActionExecutionResult(
                false,
                if (isMalayalam) "ആ അലാറം കണ്ടെത്താനായില്ല." else "Alarm not found.",
                resetContext = true
            )
        }
    }

    private suspend fun createEventOrReminder(
        action: KuttappiAction,
        isReminder: Boolean,
        isMalayalam: Boolean
    ): ActionExecutionResult {
        val dateStr = action.date ?: return ActionExecutionResult(
            false,
            if (isMalayalam) "ഏത് ദിവസമാണ്?" else "Which date is it?",
            expectsFollowUp = true,
            resetContext = false
        )
        val timeStr = action.time ?: return ActionExecutionResult(
            false,
            if (isMalayalam) "എത്ര മണിക്കാണ്?" else "What time is it?",
            expectsFollowUp = true,
            resetContext = false
        )

        val date = runCatching { LocalDate.parse(dateStr) }.getOrNull()
            ?: return ActionExecutionResult(
                false,
                if (isMalayalam) "തീയതി ശരിയല്ല, വീണ്ടും പറയൂ." else "Invalid date, please say it again.",
                expectsFollowUp = true,
                resetContext = false
            )
        val time = runCatching { LocalTime.parse(timeStr) }.getOrNull()
            ?: return ActionExecutionResult(
                false,
                if (isMalayalam) "സമയം ശരിയല്ല, വീണ്ടും പറയൂ." else "Invalid time, please say it again.",
                expectsFollowUp = true,
                resetContext = false
            )

        val startInstant = date.atTime(time).toInstant(zone)
        if (startInstant <= Clock.System.now()) {
            return ActionExecutionResult(
                false,
                if (isMalayalam) "ആ സമയം കഴിഞ്ഞുപോയി. മറ്റൊരു സമയം പറയാമോ?" else "That time has already passed. Please give a future time.",
                expectsFollowUp = true,
                resetContext = false
            )
        }

        val endInstant = action.end_time?.let {
            runCatching { date.atTime(LocalTime.parse(it)).toInstant(zone) }.getOrNull()
        }
        val title = cleanDisplayText(
            action.title?.takeIf { it.isNotBlank() }
                ?: if (isMalayalam) (if (isReminder) "ഓർമ്മപ്പെടുത്തൽ" else "പരിപാടി")
                else (if (isReminder) "Reminder" else "Event")
        )

        val repeatRule = when (action.repeat?.lowercase()) {
            "daily" -> RepeatRule.Daily()
            "weekly" -> RepeatRule.Weekly(daysOfWeek = setOf(date.dayOfWeek.value))
            "monthly" -> RepeatRule.Monthly()
            "yearly" -> RepeatRule.Yearly()
            else -> RepeatRule.None
        }

        val minsBefore = (action.reminder_minutes_before ?: 0).coerceAtLeast(0).toLong()
        val alarmMinsBefore = (action.alarm_minutes_before ?: action.reminder_minutes_before ?: 0).coerceAtLeast(0).toLong()
        val includeNotif = isReminder || action.notification_enabled != false
        val reminders = if (includeNotif) {
            val reminderTrigger = Instant.fromEpochMilliseconds(startInstant.toEpochMilliseconds() - minsBefore * 60_000L)
            listOf(
                Reminder(
                    eventId = 0,
                    triggerAt = if (reminderTrigger > Clock.System.now()) reminderTrigger else startInstant,
                    type = if (minsBefore == 0L) ReminderType.AtEventTime else ReminderType.BeforeEvent,
                    isEnabled = true
                )
            )
        } else {
            emptyList()
        }

        val descParts = mutableListOf<String>()
        if (!action.description.isNullOrBlank()) descParts.add(action.description)
        if (action.alarm_enabled == true) {
            descParts.add(if (alarmMinsBefore > 0) "Alarm: $alarmMinsBefore min before" else "Alarm: At event time")
        }
        if (includeNotif && (action.notification_enabled == true || minsBefore > 0)) {
            descParts.add(if (minsBefore > 0) "Notification: $minsBefore min before" else "Notification: At event time")
        }

        val event = Event(
            title = title,
            description = descParts.joinToString(" • "),
            startDateTime = startInstant,
            endDateTime = endInstant,
            location = cleanDisplayText(action.location.orEmpty()),
            categoryId = if (isReminder) 2L else 1L,
            repeatRule = repeatRule
        )

        return try {
            createEventUseCase.execute(event, reminders)
            // If user also requested an alarm for the event, schedule an Alarm entry at the requested lead time
            if (action.alarm_enabled == true) {
                val alarmTriggerMillis = (startInstant.toEpochMilliseconds() - alarmMinsBefore * 60_000L)
                    .coerceAtLeast(System.currentTimeMillis() + 5_000L)
                val alarmDt = Instant.fromEpochMilliseconds(alarmTriggerMillis).toLocalDateTime(zone)
                val alarm = Alarm(
                    title = title,
                    date = alarmDt.date,
                    time = alarmDt.time,
                    triggerAtMillis = alarmTriggerMillis,
                    repeat = AlarmRepeat.fromWire(action.repeat),
                    isEnabled = true
                )
                val alarmId = runCatching { alarmRepository.insertAlarm(alarm) }.getOrNull()
                if (alarmId != null) {
                    alarmController.scheduleAlarm(alarm.withId(alarmId))
                }
            }
            // Push immediately to Neon Postgres for live 4-device sync
            cloudSyncManager.pushEvent(
                event = event,
                alarmEnabled = action.alarm_enabled == true,
                alarmMinutesBefore = alarmMinsBefore.toInt(),
                notificationEnabled = includeNotif,
                notificationMinutesBefore = minsBefore.toInt()
            )
            val msg = if (isMalayalam) "പരിപാടി വിജയകരമായി സേവ് ചെയ്തു!"
            else "Successfully added to events!"
            ActionExecutionResult(true, msg, resetContext = true, isSavedConfirmation = true)
        } catch (e: Exception) {
            ActionExecutionResult(
                false,
                if (isMalayalam) "സേവ് ചെയ്യാൻ കഴിഞ്ഞില്ല." else "Could not save the event.",
                resetContext = true
            )
        }
    }

    private suspend fun editEvent(action: KuttappiAction, isMalayalam: Boolean): ActionExecutionResult {
        val id = action.id ?: return ActionExecutionResult(
            false,
            if (isMalayalam) "ഏത് പരിപാടിയാണ് മാറ്റേണ്ടത്?" else "Which event would you like to change?",
            expectsFollowUp = true,
            resetContext = false
        )
        val existing = eventRepository.getEvent(id)
            ?: return ActionExecutionResult(
                false,
                if (isMalayalam) "ആ പരിപാടി കണ്ടെത്താനായില്ല." else "Event not found.",
                resetContext = true,
                isErrorReaction = true
            )
        val previousSyncId = cloudSyncManager.syncIdFor(existing.title, existing.startDateTime.toEpochMilliseconds())
        val existingDt = existing.startDateTime.toLocalDateTime(zone)
        val newDate = action.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: existingDt.date
        val newTime = action.time?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: existingDt.time
        val newStart = newDate.atTime(newTime).toInstant(zone)
        val updated = existing.copy(
            title = cleanDisplayText(action.title?.takeIf { it.isNotBlank() } ?: existing.title),
            description = action.description ?: existing.description,
            location = cleanDisplayText(action.location ?: existing.location),
            startDateTime = newStart
        )
        val reminder = Reminder(eventId = id, triggerAt = newStart, type = ReminderType.AtEventTime, isEnabled = true)
        updateEventUseCase.execute(updated, listOf(reminder))
        cloudSyncManager.pushEvent(
            event = updated,
            alarmEnabled = updated.description.contains("Alarm", ignoreCase = true) || updated.description.contains("അലാറം"),
            notificationEnabled = true,
            previousSyncId = previousSyncId
        )
        return ActionExecutionResult(
            success = true,
            spokenResponse = if (isMalayalam) "പരിപാടി വിജയകരമായി അപ്‌ഡേറ്റ് ചെയ്തു!" else "Successfully updated!",
            resetContext = true,
            isSavedConfirmation = true
        )
    }

    private suspend fun deleteEvent(action: KuttappiAction, isMalayalam: Boolean): ActionExecutionResult {
        val id = action.id ?: return ActionExecutionResult(
            false,
            if (isMalayalam) "ഏത് പരിപാടിയാണ് ഡിലീറ്റ് ചെയ്യേണ്ടത്?" else "Which event should I delete?",
            expectsFollowUp = true,
            resetContext = false
        )
        val existing = eventRepository.getEvent(id)
            ?: return ActionExecutionResult(
                false,
                if (isMalayalam) "ആ പരിപാടി കണ്ടെത്താനായില്ല." else "Event not found.",
                resetContext = true
            )
        val deleted = deleteEventUseCase.execute(id)
        return if (deleted > 0) {
            val dt = existing.startDateTime.toLocalDateTime(zone)
            val matchingAlarms = runCatching { alarmRepository.getAllAlarms() }
                .getOrDefault(emptyList())
                .filter { it.date == dt.date && it.title.equals(existing.title, ignoreCase = true) }
            matchingAlarms.forEach { a ->
                alarmController.cancelAlarm(a.id)
                alarmRepository.deleteAlarm(a.id)
            }
            cloudSyncManager.pushDelete(existing.title, existing.startDateTime.toEpochMilliseconds())
            ActionExecutionResult(
                success = true,
                spokenResponse = if (isMalayalam) "പരിപാടി വിജയകരമായി ഡിലീറ്റ് ചെയ്തു!" else "Successfully deleted!",
                resetContext = true,
                isSavedConfirmation = true
            )
        } else {
            ActionExecutionResult(
                false,
                if (isMalayalam) "ആ പരിപാടി കണ്ടെത്താനായില്ല." else "Event not found.",
                resetContext = true,
                isErrorReaction = true
            )
        }
    }

    private suspend fun getCalendarEvents(action: KuttappiAction, isMalayalam: Boolean): ActionExecutionResult {
        val targetDate = action.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: Clock.System.now().toLocalDateTime(zone).date
        val dateLabel = formatSpokenDateLabel(targetDate, isMalayalam)
        val events = eventRepository.getAllEvents()
            .filter { it.startDateTime.toLocalDateTime(zone).date == targetDate }
            .sortedBy { it.startDateTime }

        if (events.isEmpty()) {
            val empty = if (isMalayalam) "$dateLabel പരിപാടികൾ ഒന്നും ഇല്ല." else "No events scheduled for $dateLabel."
            return ActionExecutionResult(true, empty, resetContext = true)
        }

        val msg = buildString {
            if (events.size == 1) {
                val ev = events.first()
                val t = ev.startDateTime.toLocalDateTime(zone).time
                append("$dateLabel ")
                append(formatSpokenEventSentence(t, ev.title, ev.location, isMalayalam))
            } else {
                append(
                    if (isMalayalam) "$dateLabel ${events.size} പരിപാടികൾ ഉണ്ട്. "
                    else "There are ${events.size} events $dateLabel. "
                )
                events.forEachIndexed { idx, ev ->
                    val t = ev.startDateTime.toLocalDateTime(zone).time
                    if (idx > 0) {
                        append(if (isMalayalam) " അടുത്ത പരിപാടി, " else " Next event, ")
                    }
                    append(formatSpokenEventSentence(t, ev.title, ev.location, isMalayalam))
                }
            }
        }.trim()
        return ActionExecutionResult(true, msg, resetContext = true)
    }

    private suspend fun getUpcomingEvents(isMalayalam: Boolean): ActionExecutionResult {
        val now = Clock.System.now()
        val events = eventRepository.getAllEvents()
            .filter { it.startDateTime >= now }
            .sortedBy { it.startDateTime }
            .take(10)
        if (events.isEmpty()) {
            return ActionExecutionResult(
                true,
                if (isMalayalam) "വരാനിരിക്കുന്ന പരിപാടികൾ ഒന്നും ഇല്ല." else "No upcoming events.",
                resetContext = true
            )
        }
        val msg = buildString {
            events.forEachIndexed { idx, ev ->
                val dt = ev.startDateTime.toLocalDateTime(zone)
                val dateLabel = formatSpokenDateLabel(dt.date, isMalayalam)
                if (idx > 0) {
                    append(if (isMalayalam) " അടുത്ത പരിപാടി, " else " Next event, ")
                }
                append("$dateLabel ")
                append(formatSpokenEventSentence(dt.time, ev.title, ev.location, isMalayalam))
            }
        }.trim()
        return ActionExecutionResult(true, msg, resetContext = true)
    }

    private fun getCurrentDateTime(isMalayalam: Boolean): ActionExecutionResult {
        val now = Clock.System.now().toLocalDateTime(zone)
        val msg = if (isMalayalam) {
            "ഇപ്പോൾ സമയം ${"%02d:%02d".format(now.hour, now.minute)}, തീയതി ${now.date}."
        } else {
            "It is ${"%02d:%02d".format(now.hour, now.minute)} on ${now.date}."
        }
        return ActionExecutionResult(true, msg, resetContext = true)
    }
}
