package com.luna.cycletracker.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.luna.cycletracker.BuildConfig
import com.luna.cycletracker.model.AppMode
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.lunaDataStore: DataStore<Preferences> by preferencesDataStore(name = "luna_prefs")

data class StoredPreferences(
    val periods: List<PeriodEntry> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val appMode: AppMode = AppMode.OWNER,
    val googleAccountEmail: String? = null,
    val linkedCalendarId: String? = null,
    val linkedCalendarName: String? = null,
    val calendarKeyword: String = "Period",
    val ownerShareDetails: Boolean = false,
    val partnerOwnerName: String = "",
    val partnerShowDetails: Boolean = true,
    val lastGeneratedPartnerCode: String? = null,
    val githubRepo: String = BuildConfig.DEFAULT_GITHUB_REPO,
    val skippedOtaVersion: String? = null,
    val lastOtaCheckEpochMs: Long = 0L,
    val lastSyncEpochMs: Long = 0L,
    val pendingDeleteEventIds: Set<String> = emptySet(),
    val dirtyEntryIds: Set<String> = emptySet()
)

class LocalCycleStore(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val PERIODS_JSON = stringPreferencesKey("periods_json")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_MODE = stringPreferencesKey("app_mode")
        val GOOGLE_EMAIL = stringPreferencesKey("google_account_email")
        val LINKED_CALENDAR_ID = stringPreferencesKey("linked_calendar_id")
        val LINKED_CALENDAR_NAME = stringPreferencesKey("linked_calendar_name")
        val CALENDAR_KEYWORD = stringPreferencesKey("calendar_keyword")
        val OWNER_SHARE_DETAILS = booleanPreferencesKey("owner_share_details")
        val PARTNER_OWNER_NAME = stringPreferencesKey("partner_owner_name")
        val PARTNER_SHOW_DETAILS = booleanPreferencesKey("partner_show_details")
        val LAST_PARTNER_CODE = stringPreferencesKey("last_generated_partner_code")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val SKIPPED_OTA_VERSION = stringPreferencesKey("skipped_ota_version")
        val LAST_OTA_CHECK_MS = longPreferencesKey("last_ota_check_epoch_ms")
        val LAST_SYNC_MS = longPreferencesKey("last_sync_epoch_ms")
        val PENDING_DELETE_IDS = stringSetPreferencesKey("pending_delete_event_ids")
        val DIRTY_ENTRY_IDS = stringSetPreferencesKey("dirty_entry_ids")
    }

    val prefsFlow: Flow<StoredPreferences> = context.lunaDataStore.data.map { prefs ->
        val periods = prefs[Keys.PERIODS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<PeriodEntry>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()

        val themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.LIGHT)
        } ?: ThemeMode.LIGHT

        val appMode = prefs[Keys.APP_MODE]?.let { raw ->
            runCatching { AppMode.valueOf(raw) }.getOrDefault(AppMode.OWNER)
        } ?: AppMode.OWNER

        StoredPreferences(
            periods = periods.sortedByDescending { it.startDate },
            themeMode = themeMode,
            appMode = appMode,
            googleAccountEmail = prefs[Keys.GOOGLE_EMAIL],
            linkedCalendarId = prefs[Keys.LINKED_CALENDAR_ID],
            linkedCalendarName = prefs[Keys.LINKED_CALENDAR_NAME],
            calendarKeyword = prefs[Keys.CALENDAR_KEYWORD]?.takeIf { it.isNotBlank() } ?: "Period",
            ownerShareDetails = prefs[Keys.OWNER_SHARE_DETAILS] ?: false,
            partnerOwnerName = prefs[Keys.PARTNER_OWNER_NAME] ?: "",
            partnerShowDetails = prefs[Keys.PARTNER_SHOW_DETAILS] ?: true,
            lastGeneratedPartnerCode = prefs[Keys.LAST_PARTNER_CODE],
            githubRepo = prefs[Keys.GITHUB_REPO] ?: BuildConfig.DEFAULT_GITHUB_REPO,
            skippedOtaVersion = prefs[Keys.SKIPPED_OTA_VERSION],
            lastOtaCheckEpochMs = prefs[Keys.LAST_OTA_CHECK_MS] ?: 0L,
            lastSyncEpochMs = prefs[Keys.LAST_SYNC_MS] ?: 0L,
            pendingDeleteEventIds = prefs[Keys.PENDING_DELETE_IDS] ?: emptySet(),
            dirtyEntryIds = prefs[Keys.DIRTY_ENTRY_IDS] ?: emptySet()
        )
    }

    suspend fun getSnapshot(): StoredPreferences = prefsFlow.first()

    suspend fun savePeriods(periods: List<PeriodEntry>) {
        val sorted = periods.sortedByDescending { it.startDate }
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.PERIODS_JSON] = json.encodeToString(sorted)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.lunaDataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setGoogleAccountEmail(email: String?) {
        context.lunaDataStore.edit { prefs ->
            if (email.isNullOrBlank()) prefs.remove(Keys.GOOGLE_EMAIL)
            else prefs[Keys.GOOGLE_EMAIL] = email
        }
    }

    suspend fun setLinkedCalendar(id: String?, name: String?, keyword: String? = null) {
        context.lunaDataStore.edit { prefs ->
            if (id.isNullOrBlank()) {
                prefs.remove(Keys.LINKED_CALENDAR_ID)
                prefs.remove(Keys.LINKED_CALENDAR_NAME)
            } else {
                prefs[Keys.LINKED_CALENDAR_ID] = id
                prefs[Keys.LINKED_CALENDAR_NAME] = name ?: "Luna Cycle Tracker"
            }
            if (keyword != null && keyword.isNotBlank()) {
                prefs[Keys.CALENDAR_KEYWORD] = keyword.trim()
            }
        }
    }

    suspend fun setCalendarKeyword(keyword: String) {
        val clean = keyword.trim().ifBlank { "Period" }
        context.lunaDataStore.edit { prefs -> prefs[Keys.CALENDAR_KEYWORD] = clean }
    }

    suspend fun setOwnerShareDetails(shareDetails: Boolean) {
        context.lunaDataStore.edit { prefs -> prefs[Keys.OWNER_SHARE_DETAILS] = shareDetails }
    }

    suspend fun setLastSyncEpochMs(epochMs: Long) {
        context.lunaDataStore.edit { prefs -> prefs[Keys.LAST_SYNC_MS] = epochMs }
    }

    suspend fun setLastOtaCheckEpochMs(epochMs: Long) {
        context.lunaDataStore.edit { prefs -> prefs[Keys.LAST_OTA_CHECK_MS] = epochMs }
    }

    suspend fun setGithubRepo(repo: String) {
        context.lunaDataStore.edit { prefs -> prefs[Keys.GITHUB_REPO] = repo.trim() }
    }

    suspend fun setSkippedOtaVersion(version: String?) {
        context.lunaDataStore.edit { prefs ->
            if (version.isNullOrBlank()) prefs.remove(Keys.SKIPPED_OTA_VERSION)
            else prefs[Keys.SKIPPED_OTA_VERSION] = version
        }
    }

    suspend fun setLastGeneratedPartnerCode(code: String?) {
        context.lunaDataStore.edit { prefs ->
            if (code.isNullOrBlank()) prefs.remove(Keys.LAST_PARTNER_CODE)
            else prefs[Keys.LAST_PARTNER_CODE] = code
        }
    }

    suspend fun addPendingDeleteEventId(eventId: String) {
        context.lunaDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETE_IDS] ?: emptySet()
            prefs[Keys.PENDING_DELETE_IDS] = current + eventId
        }
    }

    suspend fun removePendingDeleteEventIds(eventIds: Set<String>) {
        context.lunaDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETE_IDS] ?: emptySet()
            prefs[Keys.PENDING_DELETE_IDS] = current - eventIds
        }
    }

    suspend fun addDirtyEntryId(entryId: String) {
        context.lunaDataStore.edit { prefs ->
            val current = prefs[Keys.DIRTY_ENTRY_IDS] ?: emptySet()
            prefs[Keys.DIRTY_ENTRY_IDS] = current + entryId
        }
    }

    suspend fun removeDirtyEntryId(entryId: String) {
        context.lunaDataStore.edit { prefs ->
            val current = prefs[Keys.DIRTY_ENTRY_IDS] ?: emptySet()
            prefs[Keys.DIRTY_ENTRY_IDS] = current - entryId
        }
    }

    suspend fun clearDirtyEntryIds(entryIds: Set<String>) {
        context.lunaDataStore.edit { prefs ->
            val current = prefs[Keys.DIRTY_ENTRY_IDS] ?: emptySet()
            prefs[Keys.DIRTY_ENTRY_IDS] = current - entryIds
        }
    }

    suspend fun enterPartnerMode(
        calendarId: String,
        ownerName: String,
        keyword: String,
        showDetails: Boolean
    ) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.APP_MODE] = AppMode.PARTNER_VIEW_ONLY.name
            prefs[Keys.LINKED_CALENDAR_ID] = calendarId
            prefs[Keys.LINKED_CALENDAR_NAME] = if (ownerName.isNotBlank()) "$ownerName's Cycle" else "Partner Cycle"
            prefs[Keys.PARTNER_OWNER_NAME] = ownerName
            prefs[Keys.CALENDAR_KEYWORD] = keyword.ifBlank { "Period" }
            prefs[Keys.PARTNER_SHOW_DETAILS] = showDetails
            prefs.remove(Keys.PENDING_DELETE_IDS)
            prefs.remove(Keys.DIRTY_ENTRY_IDS)
        }
    }

    suspend fun leavePartnerMode() {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.APP_MODE] = AppMode.OWNER.name
            prefs.remove(Keys.LINKED_CALENDAR_ID)
            prefs.remove(Keys.LINKED_CALENDAR_NAME)
            prefs.remove(Keys.PARTNER_OWNER_NAME)
            prefs[Keys.PARTNER_SHOW_DETAILS] = true
            prefs[Keys.PERIODS_JSON] = "[]"
            prefs[Keys.LAST_SYNC_MS] = 0L
            prefs.remove(Keys.PENDING_DELETE_IDS)
            prefs.remove(Keys.DIRTY_ENTRY_IDS)
        }
    }
}
