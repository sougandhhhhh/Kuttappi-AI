package com.daykeeper.voice.parser

import com.daykeeper.domain.model.ReminderPreset
import com.daykeeper.domain.model.RepeatRule
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import java.util.Locale
import java.util.regex.Matcher
import java.util.regex.Pattern

data class ParsedEventFields(
    val title: String?,
    val startDateTime: Instant?,
    val endDateTime: Instant?,
    val location: String?,
    val description: String?,
    val categoryName: String?,
    val repeatRule: RepeatRule?,
    val reminders: List<ReminderPreset>,
    val isAmbiguous: Boolean,
    val clarificationNeeded: List<String>,
    val originalText: String = "",
    val translatedText: String = "",
    val isAlarm: Boolean = false
)

class VoiceParser {
    private val zone = TimeZone.currentSystemDefault()

    // Common Malayalam & Manglish -> English phrase dictionary for translation display & parsing
    private val translationPairs = listOf(
        // Relative dates
        "മറ്റന്നാൾ" to "day after tomorrow",
        "നാളെ" to "tomorrow",
        "ഇന്ന്" to "today",
        "ഇന്നു" to "today",
        "അടുത്ത ആഴ്ച" to "next week",
        "അടുത്ത മാസം" to "next month",
        "mattannal" to "day after tomorrow",
        "naale" to "tomorrow",
        "nale" to "tomorrow",
        "innu" to "today",
        // Days of week
        "തിങ്കളാഴ്ച" to "monday",
        "തിങ്കൾ" to "monday",
        "ചൊവ്വാഴ്ച" to "tuesday",
        "ചൊവ്വ" to "tuesday",
        "ബുധനാഴ്ച" to "wednesday",
        "ബുധൻ" to "wednesday",
        "വ്യാഴാഴ്ച" to "thursday",
        "വ്യാഴം" to "thursday",
        "വെള്ളിയാഴ്ച" to "friday",
        "വെള്ളി" to "friday",
        "ശനിയാഴ്ച" to "saturday",
        "ശനി" to "saturday",
        "ഞായറാഴ്ച" to "sunday",
        "ഞായർ" to "sunday",
        "thinkal" to "monday",
        "thikal" to "monday",
        "chovva" to "tuesday",
        "budhan" to "wednesday",
        "vyazham" to "thursday",
        "velli" to "friday",
        "shani" to "saturday",
        "njayar" to "sunday",
        "adutha" to "next",
        // Time-of-day hints
        "രാവിലെ" to "morning",
        "ഉച്ചയ്ക്ക്" to "afternoon",
        "ഉച്ച" to "afternoon",
        "വൈകുന്നേരം" to "evening",
        "വൈകിട്ട്" to "evening",
        "രാത്രി" to "night",
        "ravile" to "morning",
        "uchaykku" to "afternoon",
        "vaikunneram" to "evening",
        "vaikittu" to "evening",
        "rathri" to "night",
        // Time units
        "മണിക്കൂർ മുമ്പ്" to "hours before",
        "മണിക്കൂർ മുൻപ്" to "hours before",
        "മിനിറ്റ് മുമ്പ്" to "minutes before",
        "മിനിറ്റ് മുൻപ്" to "minutes before",
        "മണിക്ക്" to "o'clock",
        "മണി" to "o'clock",
        "manikku" to "o'clock",
        "mani" to "o'clock",
        "mumbu" to "before",
        "munpu" to "before",
        "divasam" to "day",
        // Actions / Event keywords
        "അലാറം വയ്ക്കുക" to "set alarm",
        "അലാറം വെക്കുക" to "set alarm",
        "അലാറം" to "alarm",
        "ഓർമ്മിപ്പിക്കുക" to "remind me",
        "ഓർമ്മപ്പെടുത്തുക" to "remind me",
        "ഓർമ്മ" to "reminder",
        "ormippikku" to "remind me",
        "ormippikkuka" to "remind me",
        "veykku" to "set",
        "vekkuka" to "set",
        // Common titles & categories
        "ഡോക്ടർ അപ്പോയിന്റ്മെന്റ്" to "doctor appointment",
        "ഡോക്ടർ" to "doctor",
        "ആശുപത്രി" to "hospital",
        "മരുന്ന് കഴിക്കാൻ" to "take medicine",
        "മരുന്ന്" to "medicine",
        "marunnu" to "medicine",
        "മീറ്റിംഗ്" to "meeting",
        "യോഗം" to "meeting",
        "കോളേജ്" to "college",
        "ഓഫീസ്" to "office",
        "സ്കൂൾ" to "school",
        "വിളിക്കുക" to "call",
        "വിളി" to "call",
        "ഭക്ഷണം" to "meal",
        "വ്യായാമം" to "workout",
        "എഴുന്നേൽക്കാൻ" to "wake up",
        "ezhunnelkan" to "wake up",
        "ഉണരാൻ" to "wake up",
        "പോകാൻ" to "go to",
        "എല്ലാ ദിവസവും" to "every day",
        "എല്ലാ ആഴ്ചയും" to "every week",
        "എല്ലാ മാസവും" to "every month"
    )

    private val todayPattern = Pattern.compile("\\b(today)\\b", Pattern.CASE_INSENSITIVE)
    private val tomorrowPattern = Pattern.compile("\\b(tomorrow)\\b", Pattern.CASE_INSENSITIVE)
    private val dayAfterTomorrowPattern = Pattern.compile("\\b(day after tomorrow)\\b", Pattern.CASE_INSENSITIVE)
    private val nextWeekPattern = Pattern.compile("\\b(next week)\\b", Pattern.CASE_INSENSITIVE)
    private val nextMonthPattern = Pattern.compile("\\b(next month)\\b", Pattern.CASE_INSENSITIVE)
    private val nextYearPattern = Pattern.compile("\\b(next year)\\b", Pattern.CASE_INSENSITIVE)
    private val dayOfWeekPattern = Pattern.compile("\\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b", Pattern.CASE_INSENSITIVE)
    private val nextDayOfWeekPattern = Pattern.compile("\\bnext (monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b", Pattern.CASE_INSENSITIVE)
    private val thisDayOfWeekPattern = Pattern.compile("\\bthis (monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b", Pattern.CASE_INSENSITIVE)
    private val inDaysPattern = Pattern.compile("\\bin (\\d+) (day|days)\\b", Pattern.CASE_INSENSITIVE)
    private val inWeeksPattern = Pattern.compile("\\bin (\\d+) (week|weeks)\\b", Pattern.CASE_INSENSITIVE)
    private val inMonthsPattern = Pattern.compile("\\bin (\\d+) (month|months)\\b", Pattern.CASE_INSENSITIVE)
    private val timePattern = Pattern.compile("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.|o'clock)?\\b", Pattern.CASE_INSENSITIVE)
    private val atTimePattern = Pattern.compile("\\bat (\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.|o'clock)?\\b", Pattern.CASE_INSENSITIVE)
    private val reminderPattern = Pattern.compile("\\b(\\d+)\\s*(minute|minutes|hour|hours|day|days|week|weeks)\\s*before\\b", Pattern.CASE_INSENSITIVE)
    private val recurringPattern = Pattern.compile("\\b(every|each) (day|week|month|year|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b", Pattern.CASE_INSENSITIVE)
    private val locationPattern = Pattern.compile("\\bat (?:the )?([a-z][a-z ]+)(?:\\.|,|$)", Pattern.CASE_INSENSITIVE)

    private fun today(): LocalDate = Clock.System.now().toLocalDateTime(zone).date

    fun translateToEnglish(input: String): String {
        var result = input
        // Replace longest Malayalam/Manglish phrases first
        for ((src, dst) in translationPairs.sortedByDescending { it.first.length }) {
            result = result.replace(src, " $dst ", ignoreCase = true)
        }
        return result.replace(Regex("\\s+"), " ").trim()
    }

    fun parse(text: String, language: String = "ml"): ParsedEventFields {
        val cleanedOriginal = text.trim()
        val translated = translateToEnglish(cleanedOriginal)
        val lowerText = translated.lowercase(Locale.getDefault())
        val clarificationNeeded = mutableListOf<String>()

        val isAlarm = lowerText.contains("alarm") || lowerText.contains("wake up")
        val (startDateTime, dateClarifications) = extractDateTime(lowerText)
        clarificationNeeded.addAll(dateClarifications)
        val title = extractTitle(lowerText, isAlarm)
        val location = extractLocation(lowerText)
        val categoryName = extractCategory(lowerText)
        val repeatRule = extractRecurrence(lowerText)
        val reminders = extractReminders(lowerText)

        val isAmbiguous = startDateTime == null || title.isNullOrBlank()

        return ParsedEventFields(
            title = title,
            startDateTime = startDateTime,
            endDateTime = null,
            location = location,
            description = if (cleanedOriginal != translated) "Malayalam: $cleanedOriginal" else null,
            categoryName = categoryName,
            repeatRule = repeatRule,
            reminders = reminders,
            isAmbiguous = isAmbiguous,
            clarificationNeeded = clarificationNeeded,
            originalText = cleanedOriginal,
            translatedText = translated,
            isAlarm = isAlarm
        )
    }

    private fun extractTitle(text: String, isAlarm: Boolean): String? {
        val removeWords = listOf(
            "day after tomorrow", "tomorrow", "today", "next week", "next month", "next year",
            "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
            "morning", "afternoon", "evening", "night", "next", "this",
            "remind me", "reminder", "set alarm", "alarm", "set", "o'clock",
            "hours before", "minutes before", "before", "every day", "every week", "every month"
        )
        var cleaned = text
        cleaned = cleaned.replace(Regex("\\b\\d{1,2}(?::\\d{2})?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?\\b"), " ")
        cleaned = cleaned.replace(Regex("\\bin \\d+ (day|days|week|weeks|month|months)\\b"), " ")
        cleaned = cleaned.replace(Regex("\\b\\d+\\s*(minute|minutes|hour|hours|day|days|week|weeks)\\b"), " ")
        for (w in removeWords) {
            cleaned = Regex("\\b${Pattern.quote(w)}\\b", RegexOption.IGNORE_CASE).replace(cleaned, " ")
        }
        cleaned = cleaned.replace(Regex("\\b(at|on|for|to|me|the)\\b"), " ")
        cleaned = cleaned.replace(Regex("[^a-zA-Z0-9\\u0D00-\\u0D7F\\s'-]"), " ")
        cleaned = cleaned.replace(Regex("\\s+"), " ").trim()

        return when {
            cleaned.length >= 2 -> cleaned.replaceFirstChar { it.uppercase() }
            isAlarm -> "Alarm"
            else -> "Reminder"
        }
    }

    private fun extractDateTime(text: String): Pair<Instant?, List<String>> {
        val clarifications = mutableListOf<String>()
        val today = today()
        var targetDate: LocalDate? = null

        when {
            dayAfterTomorrowPattern.matcher(text).find() -> targetDate = today.plus(2, DateTimeUnit.DAY)
            tomorrowPattern.matcher(text).find() -> targetDate = today.plus(1, DateTimeUnit.DAY)
            todayPattern.matcher(text).find() -> targetDate = today
            nextWeekPattern.matcher(text).find() -> targetDate = today.plus(1, DateTimeUnit.WEEK)
            nextMonthPattern.matcher(text).find() -> targetDate = today.plus(1, DateTimeUnit.MONTH)
            nextYearPattern.matcher(text).find() -> targetDate = today.plus(1, DateTimeUnit.YEAR)
            else -> {
                val nextDayMatch = nextDayOfWeekPattern.matcher(text)
                val thisDayMatch = thisDayOfWeekPattern.matcher(text)
                val dayMatch = dayOfWeekPattern.matcher(text)
                when {
                    nextDayMatch.find() -> targetDate = findNextDayOfWeek(nextDayMatch.group(1)!!.lowercase())
                    thisDayMatch.find() -> targetDate = findThisDayOfWeek(thisDayMatch.group(1)!!.lowercase())
                    dayMatch.find() -> targetDate = findNextDayOfWeek(dayMatch.group(1)!!.lowercase())
                }
                val inDaysMatch = inDaysPattern.matcher(text)
                if (inDaysMatch.find()) {
                    targetDate = today.plus(inDaysMatch.group(1)?.toIntOrNull() ?: 1, DateTimeUnit.DAY)
                }
                val inWeeksMatch = inWeeksPattern.matcher(text)
                if (inWeeksMatch.find()) {
                    targetDate = today.plus(inWeeksMatch.group(1)?.toIntOrNull() ?: 1, DateTimeUnit.WEEK)
                }
                val inMonthsMatch = inMonthsPattern.matcher(text)
                if (inMonthsMatch.find()) {
                    targetDate = today.plus(inMonthsMatch.group(1)?.toIntOrNull() ?: 1, DateTimeUnit.MONTH)
                }
            }
        }

        // Default to today if user gave a time without a date
        val hasMorning = text.contains("morning")
        val hasAfternoon = text.contains("afternoon")
        val hasEvening = text.contains("evening")
        val hasNight = text.contains("night")

        val atTimeMatch = atTimePattern.matcher(text)
        val timeMatch = timePattern.matcher(text)
        var targetTime: LocalTime? = when {
            atTimeMatch.find() -> parseTimeFromMatch(atTimeMatch, hasMorning, hasAfternoon, hasEvening, hasNight)
            timeMatch.find() -> parseTimeFromMatch(timeMatch, hasMorning, hasAfternoon, hasEvening, hasNight)
            else -> null
        }

        if (targetTime == null) {
            targetTime = when {
                hasMorning -> LocalTime(8, 0)
                hasAfternoon -> LocalTime(13, 0)
                hasEvening -> LocalTime(18, 0)
                hasNight -> LocalTime(21, 0)
                else -> null
            }
        }

        if (targetDate == null && targetTime != null) {
            val candidate = today.atTime(targetTime).toInstant(zone)
            targetDate = if (candidate <= Clock.System.now()) today.plus(1, DateTimeUnit.DAY) else today
        }

        if (targetDate == null) {
            clarifications.add("Please mention a date or time (e.g. 'നാളെ രാവിലെ 7 മണിക്ക് അലാറം')")
            return null to clarifications
        }

        val finalTime = targetTime ?: LocalTime(9, 0).also {
            clarifications.add("No exact time heard — defaulted to 9:00 AM")
        }
        return targetDate.atTime(finalTime).toInstant(zone) to clarifications
    }

    private fun findNextDayOfWeek(dayName: String): LocalDate {
        val targetDay = dayNameToInt(dayName)
        val today = today()
        var daysToAdd = targetDay - today.dayOfWeek.value
        if (daysToAdd <= 0) daysToAdd += 7
        return today.plus(daysToAdd, DateTimeUnit.DAY)
    }

    private fun findThisDayOfWeek(dayName: String): LocalDate {
        val targetDay = dayNameToInt(dayName)
        val today = today()
        var daysToAdd = targetDay - today.dayOfWeek.value
        if (daysToAdd < 0) daysToAdd += 7
        return today.plus(daysToAdd, DateTimeUnit.DAY)
    }

    private fun dayNameToInt(dayName: String): Int = when (dayName.lowercase()) {
        "monday" -> 1
        "tuesday" -> 2
        "wednesday" -> 3
        "thursday" -> 4
        "friday" -> 5
        "saturday" -> 6
        "sunday" -> 7
        else -> 1
    }

    private fun parseTimeFromMatch(
        matcher: Matcher,
        hasMorning: Boolean,
        hasAfternoon: Boolean,
        hasEvening: Boolean,
        hasNight: Boolean
    ): LocalTime? {
        val hour = matcher.group(1)?.toIntOrNull() ?: return null
        if (hour > 23) return null
        val minute = matcher.group(2)?.toIntOrNull() ?: 0
        if (minute > 59) return null
        val ampm = matcher.group(3)?.lowercase() ?: ""

        var adjustedHour = hour
        when {
            ampm.startsWith("p") && hour in 1..11 -> adjustedHour += 12
            ampm.startsWith("a") && hour == 12 -> adjustedHour = 0
            ampm.isBlank() || ampm.startsWith("o") -> {
                if ((hasEvening || hasNight) && hour in 1..11) adjustedHour += 12
                else if (hasAfternoon && hour in 1..6) adjustedHour += 12
                else if (hasMorning && hour == 12) adjustedHour = 0
            }
        }
        return runCatching { LocalTime(adjustedHour, minute) }.getOrNull()
    }

    private fun extractLocation(text: String): String? {
        val matcher = locationPattern.matcher(text)
        return if (matcher.find()) matcher.group(1)?.trim()?.takeIf { it.length > 2 } else null
    }

    private fun extractCategory(text: String): String = when {
        listOf("work", "meeting", "office", "college", "school").any { text.contains(it, true) } -> "Work"
        listOf("health", "doctor", "dentist", "medical", "hospital", "medicine").any { text.contains(it, true) } -> "Medical"
        listOf("family", "home", "birthday").any { text.contains(it, true) } -> "Family"
        else -> "Personal"
    }

    private fun extractRecurrence(text: String): RepeatRule? {
        val matcher = recurringPattern.matcher(text)
        if (matcher.find()) {
            val frequency = matcher.group(2)?.lowercase() ?: return null
            return when (frequency) {
                "day" -> RepeatRule.Daily()
                "week" -> RepeatRule.Weekly(interval = 1, daysOfWeek = setOf(today().dayOfWeek.value))
                "month" -> RepeatRule.Monthly()
                "year" -> RepeatRule.Yearly()
                else -> RepeatRule.Weekly(interval = 1, daysOfWeek = setOf(dayNameToInt(frequency)))
            }
        }
        return null
    }

    private fun extractReminders(text: String): List<ReminderPreset> {
        val reminders = mutableListOf<ReminderPreset>()
        val matcher = reminderPattern.matcher(text)
        while (matcher.find()) {
            val amount = matcher.group(1)?.toIntOrNull() ?: 1
            val unit = matcher.group(2)?.lowercase() ?: "hour"
            val minutes = when {
                unit.startsWith("minute") -> amount.toLong()
                unit.startsWith("hour") -> amount * 60L
                unit.startsWith("day") -> amount * 1440L
                unit.startsWith("week") -> amount * 10080L
                else -> 60L
            }
            val preset = ReminderPreset.presets.firstOrNull { it.minutesBefore == minutes }
                ?: ReminderPreset("custom_$minutes", "$amount $unit before", minutes)
            reminders.add(preset)
        }
        if (reminders.isEmpty()) {
            reminders.add(ReminderPreset.presets.first()) // "At event time"
        }
        return reminders
    }
}
