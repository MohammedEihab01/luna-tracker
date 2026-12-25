package com.luna.cycletracker.data

import com.luna.cycletracker.model.FlowIntensity
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.model.Symptom
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalendarEventMapperTest {

    @Test
    fun exclusiveEndDate_roundTripsProperly() {
        val entry = PeriodEntry(
            id = "local-1",
            startDate = LocalDate.of(2026, 5, 10),
            endDate = LocalDate.of(2026, 5, 14),
            flow = FlowIntensity.HEAVY,
            symptoms = setOf(Symptom.CRAMPS, Symptom.FATIGUE),
            notes = "Rest day",
            isOngoing = false
        )

        val json = CalendarEventMapper.toCalendarEventJson(entry, "Period", shareDetailsInEvent = true)
        assertEquals("2026-05-10", json.getJSONObject("start").getString("date"))
        // Inclusive May 14 -> Exclusive May 15.
        assertEquals("2026-05-15", json.getJSONObject("end").getString("date"))

        json.put("id", "evt-123")
        val parsed = CalendarEventMapper.fromCalendarEventJson(json, "Period")
        assertNotNull(parsed)
        assertEquals(LocalDate.of(2026, 5, 10), parsed!!.startDate)
        assertEquals(LocalDate.of(2026, 5, 14), parsed.endDate)
        assertEquals(FlowIntensity.HEAVY, parsed.flow)
        assertEquals(setOf(Symptom.CRAMPS, Symptom.FATIGUE), parsed.symptoms)
        assertEquals("Rest day", parsed.notes)
    }

    @Test
    fun strictPrivacy_omitsDetailsFromSharedAndDescription() {
        val entry = PeriodEntry(
            id = "local-2",
            startDate = LocalDate.of(2026, 6, 1),
            endDate = LocalDate.of(2026, 6, 5),
            flow = FlowIntensity.HEAVY,
            symptoms = setOf(Symptom.CRAMPS),
            notes = "Private journal note"
        )

        val json = CalendarEventMapper.toCalendarEventJson(entry, "Period", shareDetailsInEvent = false)
        assertEquals("", json.getString("description"))

        val shared = json.getJSONObject("extendedProperties").getJSONObject("shared")
        assertEquals("period", shared.getString(CalendarEventMapper.PROP_TYPE))
        assertFalse(shared.has(CalendarEventMapper.PROP_NOTES))
        assertFalse(shared.has(CalendarEventMapper.PROP_SYMPTOMS))
        assertFalse(shared.has(CalendarEventMapper.PROP_FLOW))

        // Simulate partner reader view (private properties stripped by Google Calendar API).
        json.put("id", "evt-priv")
        json.getJSONObject("extendedProperties").remove("private")
        val partnerParsed = CalendarEventMapper.fromCalendarEventJson(json, "Period")
        assertNotNull(partnerParsed)
        assertEquals("", partnerParsed!!.notes)
        assertTrue(partnerParsed.symptoms.isEmpty())
    }

    @Test
    fun ongoingEvent_preservesNullEndDate() {
        val entry = PeriodEntry(
            id = "local-3",
            startDate = LocalDate.of(2026, 7, 1),
            endDate = null,
            isOngoing = true
        )
        val json = CalendarEventMapper.toCalendarEventJson(entry, "Period", shareDetailsInEvent = false)
        json.put("id", "evt-ongoing")
        json.getJSONObject("extendedProperties").remove("private")

        val parsed = CalendarEventMapper.fromCalendarEventJson(json, "Period")
        assertNotNull(parsed)
        assertTrue(parsed!!.isOngoing)
        assertNull(parsed.endDate)
    }

    @Test
    fun existingNonLunaEvent_matchesKeywordAndParsesDates() {
        val raw = JSONObject().apply {
            put("id", "existing-1")
            put("summary", "My Period")
            put("description", "Flow: Light\nFelt tired")
            put("start", JSONObject().put("date", "2026-04-02"))
            put("end", JSONObject().put("date", "2026-04-07"))
        }
        val parsed = CalendarEventMapper.fromCalendarEventJson(raw, "period")
        assertNotNull(parsed)
        assertEquals(LocalDate.of(2026, 4, 2), parsed!!.startDate)
        assertEquals(LocalDate.of(2026, 4, 6), parsed.endDate)
        assertEquals("Felt tired", parsed.notes)
    }
}
