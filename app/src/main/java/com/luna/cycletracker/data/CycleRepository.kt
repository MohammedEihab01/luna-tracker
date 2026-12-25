package com.luna.cycletracker.data

import com.luna.cycletracker.domain.PartnerCodeCodec
import com.luna.cycletracker.model.AppMode
import com.luna.cycletracker.model.CalendarInfo
import com.luna.cycletracker.model.PartnerAccessRule
import com.luna.cycletracker.model.PartnerSharePayload
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.model.ThemeMode
import kotlinx.coroutines.flow.Flow

class CycleRepository(
    private val store: LocalCycleStore,
    private val calendarApi: GoogleCalendarApi = GoogleCalendarApi()
) {
    val prefsFlow: Flow<StoredPreferences> = store.prefsFlow

    suspend fun getSnapshot(): StoredPreferences = store.getSnapshot()

    suspend fun setThemeMode(mode: ThemeMode) = store.setThemeMode(mode)

    suspend fun setGoogleAccountEmail(email: String?) = store.setGoogleAccountEmail(email)

    suspend fun setGithubRepo(repo: String) = store.setGithubRepo(repo)

    suspend fun setSkippedOtaVersion(version: String?) = store.setSkippedOtaVersion(version)

    suspend fun setLastOtaCheckEpochMs(epochMs: Long) = store.setLastOtaCheckEpochMs(epochMs)

    suspend fun setCalendarKeyword(keyword: String) = store.setCalendarKeyword(keyword)

    suspend fun setOwnerShareDetails(shareDetails: Boolean) = store.setOwnerShareDetails(shareDetails)

    suspend fun savePeriod(entry: PeriodEntry, accessToken: String?): Result<PeriodEntry> = runCatching {
        val snap = store.getSnapshot()
        check(snap.appMode == AppMode.OWNER) {
            "Partner View-Only mode cannot add or edit entries."
        }

        var saved = entry
        val current = snap.periods.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == entry.id }
        if (existingIdx >= 0) current[existingIdx] = saved else current.add(saved)
        store.savePeriods(current)
        store.addDirtyEntryId(saved.id)

        val calId = snap.linkedCalendarId
        if (!accessToken.isNullOrBlank() && !calId.isNullOrBlank()) {
            val synced = calendarApi.upsertPeriodEvent(
                accessToken = accessToken,
                calendarId = calId,
                entry = saved,
                keyword = snap.calendarKeyword,
                shareDetailsInEvent = snap.ownerShareDetails
            )
            saved = synced
            val updatedList = store.getSnapshot().periods.map { if (it.id == saved.id) saved else it }
            store.savePeriods(updatedList)
            store.removeDirtyEntryId(saved.id)
            store.setLastSyncEpochMs(System.currentTimeMillis())
        }
        saved
    }

    suspend fun deletePeriod(entry: PeriodEntry, accessToken: String?): Result<Unit> = runCatching {
        val snap = store.getSnapshot()
        check(snap.appMode == AppMode.OWNER) {
            "Partner View-Only mode cannot delete entries."
        }

        val remaining = snap.periods.filterNot { it.id == entry.id }
        store.savePeriods(remaining)
        store.removeDirtyEntryId(entry.id)

        val eventId = entry.calendarEventId
        val calId = snap.linkedCalendarId
        if (!eventId.isNullOrBlank()) {
            if (!accessToken.isNullOrBlank() && !calId.isNullOrBlank()) {
                runCatching {
                    calendarApi.deletePeriodEvent(accessToken, calId, eventId)
                }.onFailure {
                    store.addPendingDeleteEventId(eventId)
                }.onSuccess {
                    store.setLastSyncEpochMs(System.currentTimeMillis())
                }
            } else {
                store.addPendingDeleteEventId(eventId)
            }
        }
    }

    suspend fun listCalendars(accessToken: String): Result<List<CalendarInfo>> = runCatching {
        calendarApi.listCalendars(accessToken)
    }

    suspend fun createAndLinkCalendar(
        accessToken: String,
        name: String = "Luna Cycle Tracker"
    ): Result<CalendarInfo> = runCatching {
        val snap = store.getSnapshot()
        check(snap.appMode == AppMode.OWNER) {
            "Leave Partner View-Only mode before creating a personal calendar."
        }
        val created = calendarApi.createCalendar(accessToken, name)
        store.setLinkedCalendar(created.id, created.summary, snap.calendarKeyword)

        val syncedPeriods = snap.periods.map { entry ->
            calendarApi.upsertPeriodEvent(
                accessToken = accessToken,
                calendarId = created.id,
                entry = entry,
                keyword = snap.calendarKeyword,
                shareDetailsInEvent = snap.ownerShareDetails
            )
        }
        store.savePeriods(syncedPeriods)
        store.clearDirtyEntryIds(snap.periods.map { it.id }.toSet())
        store.setLastSyncEpochMs(System.currentTimeMillis())
        created
    }

    suspend fun linkExistingCalendar(
        accessToken: String,
        calendar: CalendarInfo,
        keyword: String
    ): Result<Int> = runCatching {
        val cleanKeyword = keyword.trim().ifBlank { "Period" }
        store.setLinkedCalendar(calendar.id, calendar.summary, cleanKeyword)
        val remote = calendarApi.listPeriodEvents(accessToken, calendar.id, cleanKeyword)
        store.savePeriods(remote)
        store.setLastSyncEpochMs(System.currentTimeMillis())
        remote.size
    }

    suspend fun syncFromCalendar(accessToken: String): Result<Int> = runCatching {
        val snap = store.getSnapshot()
        val calId = snap.linkedCalendarId
            ?: throw IllegalStateException("No Google Calendar linked yet.")

        if (snap.appMode == AppMode.PARTNER_VIEW_ONLY) {
            val remote = calendarApi.listPeriodEvents(accessToken, calId, snap.calendarKeyword)
            store.savePeriods(remote)
            store.setLastSyncEpochMs(System.currentTimeMillis())
            return@runCatching remote.size
        }

        // 1. Flush pending deletions before fetching remote events.
        if (snap.pendingDeleteEventIds.isNotEmpty()) {
            val flushedDeletes = mutableSetOf<String>()
            for (eventId in snap.pendingDeleteEventIds) {
                runCatching {
                    calendarApi.deletePeriodEvent(accessToken, calId, eventId)
                }.onSuccess { flushedDeletes.add(eventId) }
            }
            if (flushedDeletes.isNotEmpty()) {
                store.removePendingDeleteEventIds(flushedDeletes)
            }
        }

        // 2. Push dirty/offline-created or offline-edited entries first.
        val currentSnap = store.getSnapshot()
        val toPush = currentSnap.periods.filter {
            it.calendarEventId == null || it.id in currentSnap.dirtyEntryIds
        }
        val pushedIds = mutableSetOf<String>()
        val pushedByKey = mutableMapOf<String, PeriodEntry>()
        for (entry in toPush) {
            val synced = calendarApi.upsertPeriodEvent(
                accessToken = accessToken,
                calendarId = calId,
                entry = entry,
                keyword = currentSnap.calendarKeyword,
                shareDetailsInEvent = currentSnap.ownerShareDetails
            )
            pushedIds.add(entry.id)
            pushedByKey[synced.calendarEventId ?: synced.id] = synced
        }
        if (pushedIds.isNotEmpty()) {
            store.clearDirtyEntryIds(pushedIds)
        }

        // 3. Pull remote events and merge with flushed items.
        val pendingDeletesAfter = store.getSnapshot().pendingDeleteEventIds
        val remote = calendarApi.listPeriodEvents(accessToken, calId, currentSnap.calendarKeyword)
            .filterNot { it.calendarEventId != null && it.calendarEventId in pendingDeletesAfter }

        val mergedMap = LinkedHashMap<String, PeriodEntry>()
        for (r in remote) {
            mergedMap[r.calendarEventId ?: r.id] = r
        }
        for ((k, v) in pushedByKey) {
            mergedMap[k] = v
        }
        val merged = mergedMap.values.sortedByDescending { it.startDate }

        store.savePeriods(merged)
        store.setLastSyncEpochMs(System.currentTimeMillis())
        merged.size
    }

    suspend fun resyncPrivacyForAllEvents(accessToken: String, shareDetails: Boolean): Result<Int> = runCatching {
        val snap = store.getSnapshot()
        check(snap.appMode == AppMode.OWNER) { "Only the owner can update calendar privacy settings." }
        store.setOwnerShareDetails(shareDetails)
        val calId = snap.linkedCalendarId ?: return@runCatching 0
        val updated = snap.periods.map { entry ->
            calendarApi.upsertPeriodEvent(
                accessToken = accessToken,
                calendarId = calId,
                entry = entry,
                keyword = snap.calendarKeyword,
                shareDetailsInEvent = shareDetails
            )
        }
        store.savePeriods(updated)
        store.setLastSyncEpochMs(System.currentTimeMillis())
        updated.size
    }

    suspend fun generatePartnerShare(
        accessToken: String,
        partnerEmail: String,
        ownerName: String,
        showDetails: Boolean
    ): Result<Pair<String, PartnerAccessRule>> = runCatching {
        val snap = store.getSnapshot()
        check(snap.appMode == AppMode.OWNER) {
            "Only the cycle owner can generate a partner share code."
        }
        val calId = snap.linkedCalendarId
            ?: throw IllegalStateException("Link or create a Google Calendar first before sharing.")
        require(partnerEmail.contains("@") && partnerEmail.contains(".")) {
            "Please enter a valid Google email address for your partner."
        }

        // Update owner sharing preference & sync existing events strictly for privacy.
        store.setOwnerShareDetails(showDetails)
        val updatedEvents = snap.periods.map { entry ->
            calendarApi.upsertPeriodEvent(
                accessToken = accessToken,
                calendarId = calId,
                entry = entry,
                keyword = snap.calendarKeyword,
                shareDetailsInEvent = showDetails
            )
        }
        store.savePeriods(updatedEvents)

        val rule = calendarApi.grantPartnerReadAccess(accessToken, calId, partnerEmail.trim())
        val payload = PartnerSharePayload(
            version = 1,
            calendarId = calId,
            ownerName = ownerName.trim().ifBlank { "Partner" },
            keyword = snap.calendarKeyword,
            showDetails = showDetails
        )
        val code = PartnerCodeCodec.encode(payload)
        store.setLastGeneratedPartnerCode(code)
        code to rule
    }

    suspend fun listPartnerAccessRules(accessToken: String): Result<List<PartnerAccessRule>> = runCatching {
        val snap = store.getSnapshot()
        val calId = snap.linkedCalendarId ?: return@runCatching emptyList()
        if (snap.appMode != AppMode.OWNER) return@runCatching emptyList()
        calendarApi.listPartnerAccessRules(accessToken, calId)
    }

    suspend fun revokePartnerAccess(accessToken: String, ruleId: String): Result<Unit> = runCatching {
        val snap = store.getSnapshot()
        val calId = snap.linkedCalendarId
            ?: throw IllegalStateException("No linked calendar.")
        check(snap.appMode == AppMode.OWNER) {
            "Only the cycle owner can revoke partner access."
        }
        calendarApi.revokePartnerAccess(accessToken, calId, ruleId)
    }

    suspend fun joinAsPartner(accessToken: String, shareCode: String): Result<PartnerSharePayload> = runCatching {
        val payload = PartnerCodeCodec.decode(shareCode).getOrThrow()
        val events = calendarApi.listPeriodEvents(accessToken, payload.calendarId, payload.keyword)
        store.enterPartnerMode(
            calendarId = payload.calendarId,
            ownerName = payload.ownerName,
            keyword = payload.keyword,
            showDetails = payload.showDetails
        )
        store.savePeriods(events)
        store.setLastSyncEpochMs(System.currentTimeMillis())
        payload
    }

    suspend fun leavePartnerMode() {
        store.leavePartnerMode()
    }
}
