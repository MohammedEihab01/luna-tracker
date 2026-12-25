package com.luna.cycletracker.data

import com.luna.cycletracker.model.CalendarInfo
import com.luna.cycletracker.model.PartnerAccessRule
import com.luna.cycletracker.model.PeriodEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class GoogleCalendarApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val baseUrl = "https://www.googleapis.com/calendar/v3"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun listCalendars(accessToken: String): List<CalendarInfo> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl/users/me/calendarList?minAccessRole=reader")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val body = executeForBody(request)
        val json = JSONObject(body)
        val items = json.optJSONArray("items") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until items.length()) {
                val obj = items.getJSONObject(i)
                add(
                    CalendarInfo(
                        id = obj.getString("id"),
                        summary = obj.optString("summary", "Calendar"),
                        primary = obj.optBoolean("primary", false),
                        accessRole = obj.optString("accessRole", "reader")
                    )
                )
            }
        }
    }

    suspend fun createCalendar(
        accessToken: String,
        name: String = "Luna Cycle Tracker"
    ): CalendarInfo = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("summary", name)
            put("description", "Private menstrual cycle tracker database managed by Luna.")
        }
        val request = Request.Builder()
            .url("$baseUrl/calendars")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val obj = JSONObject(executeForBody(request))
        CalendarInfo(
            id = obj.getString("id"),
            summary = obj.optString("summary", name),
            primary = false,
            accessRole = "owner"
        )
    }

    suspend fun listPeriodEvents(
        accessToken: String,
        calendarId: String,
        keyword: String = "Period"
    ): List<PeriodEntry> = withContext(Dispatchers.IO) {
        val encodedId = encodePath(calendarId)
        val results = mutableListOf<PeriodEntry>()
        var pageToken: String? = null

        do {
            val urlBuilder = StringBuilder("$baseUrl/calendars/$encodedId/events?singleEvents=true&maxResults=2500&showDeleted=false")
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.append("&pageToken=").append(encodePath(pageToken))
            }
            val request = Request.Builder()
                .url(urlBuilder.toString())
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val json = JSONObject(executeForBody(request))
            val items = json.optJSONArray("items")
            if (items != null) {
                for (i in 0 until items.length()) {
                    val eventObj = items.getJSONObject(i)
                    CalendarEventMapper.fromCalendarEventJson(eventObj, keyword)?.let {
                        results.add(it)
                    }
                }
            }
            pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (pageToken != null)

        results.sortedByDescending { it.startDate }
    }

    suspend fun upsertPeriodEvent(
        accessToken: String,
        calendarId: String,
        entry: PeriodEntry,
        keyword: String = "Period",
        shareDetailsInEvent: Boolean = true
    ): PeriodEntry = withContext(Dispatchers.IO) {
        val encodedCalId = encodePath(calendarId)
        val payload = CalendarEventMapper.toCalendarEventJson(entry, keyword, shareDetailsInEvent).toString()

        val request = if (entry.calendarEventId.isNullOrBlank()) {
            Request.Builder()
                .url("$baseUrl/calendars/$encodedCalId/events")
                .header("Authorization", "Bearer $accessToken")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
        } else {
            val encodedEventId = encodePath(entry.calendarEventId)
            Request.Builder()
                .url("$baseUrl/calendars/$encodedCalId/events/$encodedEventId")
                .header("Authorization", "Bearer $accessToken")
                .patch(payload.toRequestBody(jsonMediaType))
                .build()
        }

        val responseJson = JSONObject(executeForBody(request))
        val returnedId = responseJson.optString("id").takeIf { it.isNotBlank() }
        entry.copy(calendarEventId = returnedId ?: entry.calendarEventId)
    }

    suspend fun deletePeriodEvent(
        accessToken: String,
        calendarId: String,
        eventId: String
    ): Unit = withContext(Dispatchers.IO) {
        val encodedCalId = encodePath(calendarId)
        val encodedEventId = encodePath(eventId)
        val request = Request.Builder()
            .url("$baseUrl/calendars/$encodedCalId/events/$encodedEventId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 404 && response.code != 410) {
                throw IOException("Calendar delete failed (${response.code}): ${response.body?.string().orEmpty()}")
            }
        }
    }

    suspend fun grantPartnerReadAccess(
        accessToken: String,
        calendarId: String,
        partnerEmail: String
    ): PartnerAccessRule = withContext(Dispatchers.IO) {
        val encodedCalId = encodePath(calendarId)
        val payload = JSONObject().apply {
            put("role", "reader")
            put(
                "scope",
                JSONObject().apply {
                    put("type", "user")
                    put("value", partnerEmail.trim())
                }
            )
        }
        val request = Request.Builder()
            .url("$baseUrl/calendars/$encodedCalId/acl")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val obj = JSONObject(executeForBody(request))
        val scope = obj.optJSONObject("scope")
        PartnerAccessRule(
            ruleId = obj.getString("id"),
            email = scope?.optString("value", partnerEmail.trim()) ?: partnerEmail.trim(),
            role = obj.optString("role", "reader")
        )
    }

    suspend fun listPartnerAccessRules(
        accessToken: String,
        calendarId: String
    ): List<PartnerAccessRule> = withContext(Dispatchers.IO) {
        val encodedCalId = encodePath(calendarId)
        val request = Request.Builder()
            .url("$baseUrl/calendars/$encodedCalId/acl")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val json = JSONObject(executeForBody(request))
        val items = json.optJSONArray("items") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until items.length()) {
                val obj = items.getJSONObject(i)
                val role = obj.optString("role", "")
                val scope = obj.optJSONObject("scope")
                val scopeType = scope?.optString("type", "")
                val email = scope?.optString("value", "").orEmpty()
                if (role == "reader" && scopeType == "user" && email.isNotBlank()) {
                    add(
                        PartnerAccessRule(
                            ruleId = obj.getString("id"),
                            email = email,
                            role = role
                        )
                    )
                }
            }
        }
    }

    suspend fun revokePartnerAccess(
        accessToken: String,
        calendarId: String,
        ruleId: String
    ): Unit = withContext(Dispatchers.IO) {
        val encodedCalId = encodePath(calendarId)
        val encodedRuleId = encodePath(ruleId)
        val request = Request.Builder()
            .url("$baseUrl/calendars/$encodedCalId/acl/$encodedRuleId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 404) {
                throw IOException("Failed to revoke partner access (${response.code}): ${response.body?.string().orEmpty()}")
            }
        }
    }

    private fun executeForBody(request: Request): String {
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val hint = when (response.code) {
                    401 -> "Google session expired. Please reconnect your Google account."
                    403 -> "Access denied. Check calendar permissions or Google Cloud Calendar API settings."
                    404 -> "Calendar not found. It may have been deleted or unshared."
                    else -> "Google Calendar request failed (${response.code})."
                }
                throw IOException(hint)
            }
            return body
        }
    }

    private fun encodePath(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
