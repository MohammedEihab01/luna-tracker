package com.luna.cycletracker.data

import com.luna.cycletracker.model.FlowIntensity
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.model.Symptom
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/**
 * Pure Kotlin mapper between [PeriodEntry] and Google Calendar API v3 Event JSON.
 *
 * Key design choices:
 * - Google Calendar all-day events treat `end.date` as EXCLUSIVE, so we add 1 day on write
 *   and subtract 1 day on read.
 * - Structural metadata (`luna_type`, `luna_local_id`, `luna_ongoing`) is written to
 *   `extendedProperties.shared` so read-only partners (`role = "reader"`) can read it.
 * - Sensitive details (`luna_flow`, `luna_symptoms`, `luna_notes`) are always written to
 *   `extendedProperties.private` for the owner. When [shareDetailsInEvent] is false, they are
 *   strictly omitted from `description` and `extendedProperties.shared`, so partners cannot see
 *   them even if they open the shared calendar directly inside Google Calendar.
 */
object CalendarEventMapper {
    const val PROP_TYPE = "luna_type"
    const val PROP_TYPE_PERIOD = "period"
    const val PROP_FLOW = "luna_flow"
    const val PROP_SYMPTOMS = "luna_symptoms"
    const val PROP_ONGOING = "luna_ongoing"
    const val PROP_NOTES = "luna_notes"
    const val PROP_LOCAL_ID = "luna_local_id"

    fun toCalendarEventJson(
        entry: PeriodEntry,
        summaryKeyword: String = "Period",
        shareDetailsInEvent: Boolean = true
    ): JSONObject {
        val inclusiveEnd = entry.endDate ?: entry.startDate
        val exclusiveEnd = inclusiveEnd.plusDays(1)
        val cleanKeyword = summaryKeyword.trim().ifBlank { "Period" }

        val title = if (entry.isOngoing) "$cleanKeyword (ongoing)" else cleanKeyword

        val description = if (shareDetailsInEvent) {
            buildList {
                add("Flow: ${entry.flow.label}")
                if (entry.symptoms.isNotEmpty()) {
                    add("Symptoms: ${entry.symptoms.joinToString(", ") { it.label }}")
                }
                if (entry.isOngoing) add("Status: Ongoing")
                if (entry.notes.isNotBlank()) {
                    add("")
                    add(entry.notes.trim())
                }
            }.joinToString("\n")
        } else {
            if (entry.isOngoing) "Status: Ongoing" else ""
        }

        val sharedProps = JSONObject().apply {
            put(PROP_TYPE, PROP_TYPE_PERIOD)
            put(PROP_LOCAL_ID, entry.id)
            put(PROP_ONGOING, entry.isOngoing.toString())
            if (shareDetailsInEvent) {
                put(PROP_FLOW, entry.flow.name)
                put(PROP_SYMPTOMS, entry.symptoms.joinToString(",") { it.name })
                put(PROP_NOTES, entry.notes.trim())
            }
        }

        val privateProps = JSONObject().apply {
            put(PROP_TYPE, PROP_TYPE_PERIOD)
            put(PROP_LOCAL_ID, entry.id)
            put(PROP_FLOW, entry.flow.name)
            put(PROP_SYMPTOMS, entry.symptoms.joinToString(",") { it.name })
            put(PROP_ONGOING, entry.isOngoing.toString())
            put(PROP_NOTES, entry.notes.trim())
        }

        val extProps = JSONObject().apply {
            put("shared", sharedProps)
            put("private", privateProps)
        }

        return JSONObject().apply {
            put("summary", title)
            put("description", description)
            put("start", JSONObject().put("date", entry.startDate.toString()))
            put("end", JSONObject().put("date", exclusiveEnd.toString()))
            put("extendedProperties", extProps)
            put("transparency", "transparent")
        }
    }

    fun fromCalendarEventJson(
        eventJson: JSONObject,
        keyword: String = "Period"
    ): PeriodEntry? {
        if (eventJson.optString("status") == "cancelled") return null

        val eventId = eventJson.optString("id").takeIf { it.isNotBlank() } ?: return null
        val summary = eventJson.optString("summary", "")
        val extProps = eventJson.optJSONObject("extendedProperties")
        val sharedProps = extProps?.optJSONObject("shared")
        val privateProps = extProps?.optJSONObject("private")

        fun getProp(key: String): String? {
            val fromPrivate = privateProps?.takeIf { it.has(key) }?.optString(key)
            if (fromPrivate != null) return fromPrivate
            val fromShared = sharedProps?.takeIf { it.has(key) }?.optString(key)
            return fromShared
        }

        val isLunaEvent = getProp(PROP_TYPE) == PROP_TYPE_PERIOD
        val keywordTrimmed = keyword.trim()
        val matchesKeyword = keywordTrimmed.isNotBlank() &&
            summary.contains(keywordTrimmed, ignoreCase = true)

        if (!isLunaEvent && !matchesKeyword) return null

        val startObj = eventJson.optJSONObject("start") ?: return null
        val startDate = parseEventDate(startObj) ?: return null

        val endObj = eventJson.optJSONObject("end")
        val rawExclusiveEnd = endObj?.let { parseEventDate(it) }
        val inclusiveEnd = if (endObj?.has("date") == true && rawExclusiveEnd != null) {
            rawExclusiveEnd.minusDays(1).let { if (it.isBefore(startDate)) startDate else it }
        } else if (rawExclusiveEnd != null) {
            rawExclusiveEnd.let { if (it.isBefore(startDate)) startDate else it }
        } else {
            startDate
        }

        val isOngoing = getProp(PROP_ONGOING)?.toBooleanStrictOrNull() ?: false
        val flow = getProp(PROP_FLOW)?.let { raw ->
            runCatching { FlowIntensity.valueOf(raw) }.getOrNull()
        } ?: FlowIntensity.MEDIUM

        val symptoms = getProp(PROP_SYMPTOMS)
            ?.split(',')
            ?.mapNotNull { token ->
                val clean = token.trim()
                if (clean.isEmpty()) null else runCatching { Symptom.valueOf(clean) }.getOrNull()
            }
            ?.toSet()
            ?: emptySet()

        val propNotes = getProp(PROP_NOTES)
        val notes = when {
            propNotes != null -> propNotes
            isLunaEvent -> ""
            else -> stripFormattedLines(eventJson.optString("description", ""))
        }

        val localId = getProp(PROP_LOCAL_ID)?.takeIf { it.isNotBlank() } ?: "gcal_$eventId"

        return PeriodEntry(
            id = localId.ifBlank { UUID.randomUUID().toString() },
            calendarEventId = eventId,
            startDate = startDate,
            endDate = if (isOngoing) null else inclusiveEnd,
            flow = flow,
            symptoms = symptoms,
            notes = notes,
            isOngoing = isOngoing
        )
    }

    private fun stripFormattedLines(description: String): String {
        return description
            .lines()
            .filterNot { line ->
                val trimmed = line.trim()
                trimmed.startsWith("Flow:", ignoreCase = true) ||
                    trimmed.startsWith("Symptoms:", ignoreCase = true) ||
                    trimmed.startsWith("Status:", ignoreCase = true)
            }
            .joinToString("\n")
            .trim()
    }

    private fun parseEventDate(obj: JSONObject): LocalDate? {
        val dateStr = obj.optString("date").takeIf { it.isNotBlank() }
        if (dateStr != null) {
            return runCatching { LocalDate.parse(dateStr.take(10)) }.getOrNull()
        }
        val dateTimeStr = obj.optString("dateTime").takeIf { it.isNotBlank() }
        if (dateTimeStr != null && dateTimeStr.length >= 10) {
            return runCatching { LocalDate.parse(dateTimeStr.take(10)) }.getOrNull()
        }
        return null
    }
}
