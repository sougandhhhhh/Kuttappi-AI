package com.daykeeper

import com.daykeeper.domain.model.AlarmRepeat
import com.daykeeper.voice.ai.KuttappiAction
import com.daykeeper.voice.parser.VoiceParser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KuttappiCoreTest {

    private val parser = VoiceParser()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun malayalamTomorrowMorningAlarmParsesCorrectly() {
        val result = parser.parse("നാളെ രാവിലെ 6 മണിക്ക് അലാറം വെക്കുക")
        assertTrue(result.isAlarm)
        assertNotNull(result.startDateTime)
        assertTrue(result.translatedText.contains("tomorrow", ignoreCase = true))
        assertTrue(result.translatedText.contains("morning", ignoreCase = true))
    }

    @Test
    fun manglishEveningReminderParsesCorrectly() {
        val result = parser.parse("naale vaikunneram 5 manikku marunnu")
        assertFalse(result.isAlarm)
        assertNotNull(result.startDateTime)
        assertEquals("Medical", result.categoryName)
    }

    @Test
    fun alarmRepeatWireValuesResolveCleanly() {
        assertEquals(AlarmRepeat.DAILY, AlarmRepeat.fromWire("daily"))
        assertEquals(AlarmRepeat.WEEKDAYS, AlarmRepeat.fromWire("WEEKDAYS"))
        assertEquals(AlarmRepeat.WEEKENDS, AlarmRepeat.fromWire("weekends"))
        assertEquals(AlarmRepeat.WEEKLY, AlarmRepeat.fromWire("weekly"))
        assertEquals(AlarmRepeat.NONE, AlarmRepeat.fromWire("unknown"))
        assertEquals(AlarmRepeat.NONE, AlarmRepeat.fromWire(null))
    }

    @Test
    fun geminiActionJsonSchemaDecodesClarificationAndCreateAlarm() {
        val raw = """
            {
              "action": "create_alarm",
              "title": "Morning alarm",
              "date": "2026-12-25",
              "time": "06:00",
              "repeat": "none",
              "needs_clarification": false,
              "clarification_question": null,
              "spoken_response": "ശരി, അലാറം സെറ്റ് ചെയ്തു!"
            }
        """.trimIndent()
        val action = json.decodeFromString<KuttappiAction>(raw)
        assertEquals("create_alarm", action.action)
        assertEquals("2026-12-25", action.date)
        assertEquals("06:00", action.time)
        assertFalse(action.needs_clarification)
    }

    @Test
    fun geminiActionJsonHandlesAmbiguousTimeClarification() {
        val raw = """
            {
              "action": "create_alarm",
              "needs_clarification": true,
              "clarification_question": "രാവിലെ ആറുമണിക്കാണോ വൈകിട്ട് ആറുമണിക്കാണോ?"
            }
        """.trimIndent()
        val action = json.decodeFromString<KuttappiAction>(raw)
        assertTrue(action.needs_clarification)
        assertNotNull(action.clarification_question)
    }
}
