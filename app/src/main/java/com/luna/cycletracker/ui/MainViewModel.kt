package com.luna.cycletracker.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.luna.cycletracker.data.CalendarAuthOutcome
import com.luna.cycletracker.data.CycleRepository
import com.luna.cycletracker.data.GoogleAuthManager
import com.luna.cycletracker.data.LocalCycleStore
import com.luna.cycletracker.data.OtaUpdateManager
import com.luna.cycletracker.domain.CyclePredictor
import com.luna.cycletracker.model.AppMode
import com.luna.cycletracker.model.CalendarInfo
import com.luna.cycletracker.model.CyclePrediction
import com.luna.cycletracker.model.CycleStats
import com.luna.cycletracker.model.OtaReleaseInfo
import com.luna.cycletracker.model.PartnerAccessRule
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.model.ThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.util.UUID

sealed class UiEvent {
    data class Snackbar(val message: String) : UiEvent()
    data class LaunchIntentSender(val pendingIntent: android.app.PendingIntent) : UiEvent()
    data class LaunchInstallApk(val apkFile: File) : UiEvent()
}

data class MainUiState(
    val periods: List<PeriodEntry> = emptyList(),
    val prediction: CyclePrediction = CyclePredictor.predict(emptyList()),
    val stats: CycleStats = CyclePredictor.computeStats(emptyList()),
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val appMode: AppMode = AppMode.OWNER,
    val googleEmail: String? = null,
    val linkedCalendarId: String? = null,
    val linkedCalendarName: String? = null,
    val calendarKeyword: String = "Period",
    val ownerShareDetails: Boolean = false,
    val partnerOwnerName: String = "",
    val partnerShowDetails: Boolean = true,
    val lastGeneratedPartnerCode: String? = null,
    val partnerRules: List<PartnerAccessRule> = emptyList(),
    val availableCalendars: List<CalendarInfo> = emptyList(),
    val showCalendarPicker: Boolean = false,
    val githubRepo: String = "",
    val lastSyncEpochMs: Long = 0L,
    val isSyncing: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: OtaReleaseInfo? = null,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedApkFile: File? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LocalCycleStore(application)
    val repository = CycleRepository(store)
    val authManager = GoogleAuthManager(application)
    val otaManager = OtaUpdateManager()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    // Action to resume after Google Calendar OAuth consent dialog succeeds.
    private var pendingAuthAction: (suspend (String) -> Unit)? = null

    init {
        otaManager.cleanupCachedUpdates(application)

        viewModelScope.launch {
            repository.prefsFlow.collect { prefs ->
                val today = LocalDate.now()
                val pred = CyclePredictor.predict(prefs.periods, today)
                val stats = CyclePredictor.computeStats(prefs.periods)
                _uiState.update { state ->
                    state.copy(
                        periods = prefs.periods,
                        prediction = pred,
                        stats = stats,
                        themeMode = prefs.themeMode,
                        appMode = prefs.appMode,
                        googleEmail = prefs.googleAccountEmail ?: authManager.getSignedInEmail(),
                        linkedCalendarId = prefs.linkedCalendarId,
                        linkedCalendarName = prefs.linkedCalendarName,
                        calendarKeyword = prefs.calendarKeyword,
                        ownerShareDetails = prefs.ownerShareDetails,
                        partnerOwnerName = prefs.partnerOwnerName,
                        partnerShowDetails = prefs.partnerShowDetails,
                        lastGeneratedPartnerCode = prefs.lastGeneratedPartnerCode,
                        githubRepo = prefs.githubRepo,
                        lastSyncEpochMs = prefs.lastSyncEpochMs
                    )
                }
            }
        }

        // Background startup tasks (throttled OTA check + silent calendar sync).
        viewModelScope.launch {
            val snap = repository.getSnapshot()
            val now = System.currentTimeMillis()
            val sixHoursMs = 6 * 60 * 60 * 1000L
            if (snap.githubRepo.isNotBlank() && (now - snap.lastOtaCheckEpochMs) > sixHoursMs) {
                checkForUpdates(manual = false)
            }
            if (snap.linkedCalendarId != null && authManager.getSignedInEmail() != null) {
                val readOnly = snap.appMode == AppMode.PARTNER_VIEW_ONLY
                when (val outcome = authManager.authorizeCalendar(readOnly = readOnly)) {
                    is CalendarAuthOutcome.Authorized -> {
                        syncWithToken(outcome.accessToken, silent = true)
                        if (!readOnly) {
                            repository.listPartnerAccessRules(outcome.accessToken)
                                .onSuccess { rules -> _uiState.update { it.copy(partnerRules = rules) } }
                        }
                    }
                    else -> Unit // Don't interrupt app start with consent dialogs.
                }
            }
        }
    }

    fun toggleThemeQuick() {
        val next = when (_uiState.value.themeMode) {
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.SYSTEM -> ThemeMode.DARK
        }
        setThemeMode(next)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun onGoogleSignInResult(data: Intent?) {
        viewModelScope.launch {
            authManager.extractEmailFromResult(data)
                .onSuccess { email ->
                    repository.setGoogleAccountEmail(email)
                    _events.emit(UiEvent.Snackbar("Signed in as $email"))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.message ?: "Google Sign-In failed."))
                }
        }
    }

    fun onCalendarAuthorizationResult(data: Intent?) {
        val token = authManager.getTokenFromAuthorizationResult(data)
        val action = pendingAuthAction
        pendingAuthAction = null
        if (token.isNullOrBlank()) {
            viewModelScope.launch { _events.emit(UiEvent.Snackbar("Calendar permission was not granted.")) }
            return
        }
        if (action != null) {
            viewModelScope.launch { action(token) }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            authManager.signOut()
            repository.setGoogleAccountEmail(null)
            _uiState.update { it.copy(googleEmail = null, partnerRules = emptyList()) }
            _events.emit(UiEvent.Snackbar("Signed out of Google."))
        }
    }

    private fun runWithCalendarAuth(
        readOnly: Boolean = false,
        action: suspend (String) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = authManager.authorizeCalendar(readOnly = readOnly)) {
                is CalendarAuthOutcome.Authorized -> action(outcome.accessToken)
                is CalendarAuthOutcome.NeedsResolution -> {
                    pendingAuthAction = action
                    _events.emit(UiEvent.LaunchIntentSender(outcome.pendingIntent))
                }
                is CalendarAuthOutcome.Error -> {
                    _events.emit(UiEvent.Snackbar(outcome.message))
                }
            }
        }
    }

    fun logPeriodStartedToday() {
        if (_uiState.value.appMode == AppMode.PARTNER_VIEW_ONLY) return
        val today = LocalDate.now()
        val entry = PeriodEntry(
            id = UUID.randomUUID().toString(),
            startDate = today,
            endDate = null,
            isOngoing = true
        )
        savePeriod(entry)
    }

    fun logPeriodEndedToday() {
        if (_uiState.value.appMode == AppMode.PARTNER_VIEW_ONLY) return
        val ongoing = _uiState.value.periods.firstOrNull { it.isOngoing } ?: return
        val today = LocalDate.now()
        val end = if (today.isBefore(ongoing.startDate)) ongoing.startDate else today
        savePeriod(ongoing.copy(endDate = end, isOngoing = false))
    }

    fun savePeriod(entry: PeriodEntry) {
        viewModelScope.launch {
            val snap = repository.getSnapshot()
            val token = if (snap.linkedCalendarId != null && authManager.getSignedInEmail() != null) {
                (authManager.authorizeCalendar(readOnly = false) as? CalendarAuthOutcome.Authorized)?.accessToken
            } else null

            repository.savePeriod(entry, token)
                .onSuccess {
                    val msg = if (token != null) "Saved & synced to Google Calendar" else "Saved locally"
                    _events.emit(UiEvent.Snackbar(msg))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.message ?: "Could not save period."))
                }
        }
    }

    fun deletePeriod(entry: PeriodEntry) {
        viewModelScope.launch {
            val snap = repository.getSnapshot()
            val token = if (snap.linkedCalendarId != null && authManager.getSignedInEmail() != null) {
                (authManager.authorizeCalendar(readOnly = false) as? CalendarAuthOutcome.Authorized)?.accessToken
            } else null

            repository.deletePeriod(entry, token)
                .onSuccess { _events.emit(UiEvent.Snackbar("Period entry deleted")) }
                .onFailure { err -> _events.emit(UiEvent.Snackbar(err.message ?: "Could not delete entry.")) }
        }
    }

    fun createDedicatedCalendar() {
        runWithCalendarAuth(readOnly = false) { token ->
            _uiState.update { it.copy(isSyncing = true) }
            repository.createAndLinkCalendar(token)
                .onSuccess { cal ->
                    _events.emit(UiEvent.Snackbar("Created & linked '${cal.summary}'"))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.message ?: "Failed to create calendar."))
                }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun openExistingCalendarPicker() {
        runWithCalendarAuth(readOnly = false) { token ->
            _uiState.update { it.copy(isSyncing = true) }
            repository.listCalendars(token)
                .onSuccess { list ->
                    _uiState.update { it.copy(availableCalendars = list, showCalendarPicker = true) }
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.message ?: "Could not load calendars."))
                }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun dismissCalendarPicker() {
        _uiState.update { it.copy(showCalendarPicker = false) }
    }

    fun linkExistingCalendar(calendar: CalendarInfo, keyword: String) {
        _uiState.update { it.copy(showCalendarPicker = false) }
        runWithCalendarAuth(readOnly = false) { token ->
            _uiState.update { it.copy(isSyncing = true) }
            repository.linkExistingCalendar(token, calendar, keyword)
                .onSuccess { count ->
                    _events.emit(UiEvent.Snackbar("Linked '${calendar.summary}' ($count events found)"))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.message ?: "Failed to link calendar."))
                }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun syncNow() {
        val readOnly = _uiState.value.appMode == AppMode.PARTNER_VIEW_ONLY
        runWithCalendarAuth(readOnly = readOnly) { token ->
            syncWithToken(token, silent = false)
            if (!readOnly) {
                repository.listPartnerAccessRules(token)
                    .onSuccess { rules -> _uiState.update { it.copy(partnerRules = rules) } }
            }
        }
    }

    private suspend fun syncWithToken(token: String, silent: Boolean) {
        _uiState.update { it.copy(isSyncing = true) }
        repository.syncFromCalendar(token)
            .onSuccess { count ->
                if (!silent) _events.emit(UiEvent.Snackbar("Synced $count period entries"))
            }
            .onFailure { err ->
                if (!silent) _events.emit(UiEvent.Snackbar(err.message ?: "Sync failed."))
            }
        _uiState.update { it.copy(isSyncing = false) }
    }

    fun updateOwnerShareDetails(shareDetails: Boolean) {
        viewModelScope.launch {
            repository.setOwnerShareDetails(shareDetails)
            if (_uiState.value.linkedCalendarId != null && authManager.getSignedInEmail() != null) {
                runWithCalendarAuth(readOnly = false) { token ->
                    _uiState.update { it.copy(isSyncing = true) }
                    repository.resyncPrivacyForAllEvents(token, shareDetails)
                        .onSuccess {
                            val label = if (shareDetails) {
                                "Calendar events updated to include flow, symptoms & notes."
                            } else {
                                "Calendar events updated to strictly private (dates only)."
                            }
                            _events.emit(UiEvent.Snackbar(label))
                        }
                        .onFailure { err ->
                            _events.emit(UiEvent.Snackbar(err.message ?: "Privacy update failed."))
                        }
                    _uiState.update { it.copy(isSyncing = false) }
                }
            }
        }
    }

    fun generatePartnerShareCode(partnerEmail: String, ownerName: String, showDetails: Boolean) {
        runWithCalendarAuth(readOnly = false) { token ->
            _uiState.update { it.copy(isSyncing = true) }
            repository.generatePartnerShare(token, partnerEmail, ownerName, showDetails)
                .onSuccess { (_, rule) ->
                    _uiState.update { state ->
                        val updatedRules = (state.partnerRules + rule).distinctBy { it.ruleId }
                        state.copy(partnerRules = updatedRules)
                    }
                    _events.emit(UiEvent.Snackbar("Partner share code created for ${rule.email}"))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.message ?: "Could not create partner share code."))
                }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun refreshPartnerRules() {
        runWithCalendarAuth(readOnly = false) { token ->
            repository.listPartnerAccessRules(token)
                .onSuccess { rules -> _uiState.update { it.copy(partnerRules = rules) } }
                .onFailure { err -> _events.emit(UiEvent.Snackbar(err.message ?: "Could not load partner list.")) }
        }
    }

    fun revokePartnerAccess(rule: PartnerAccessRule) {
        runWithCalendarAuth(readOnly = false) { token ->
            repository.revokePartnerAccess(token, rule.ruleId)
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(partnerRules = state.partnerRules.filterNot { it.ruleId == rule.ruleId })
                    }
                    _events.emit(UiEvent.Snackbar("Revoked view access for ${rule.email}"))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.message ?: "Could not revoke access."))
                }
        }
    }

    fun joinWithPartnerCode(code: String) {
        runWithCalendarAuth(readOnly = true) { token ->
            _uiState.update { it.copy(isSyncing = true) }
            repository.joinAsPartner(token, code)
                .onSuccess { payload ->
                    _events.emit(UiEvent.Snackbar("Linked to ${payload.ownerName}'s cycle (View Only)"))
                }
                .onFailure { err ->
                    _events.emit(UiEvent.Snackbar(err.message ?: "Could not link partner code."))
                }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun leavePartnerMode() {
        viewModelScope.launch {
            repository.leavePartnerMode()
            _events.emit(UiEvent.Snackbar("Returned to your personal tracker"))
        }
    }

    fun updateGithubRepo(repo: String) {
        viewModelScope.launch {
            repository.setGithubRepo(repo)
            _events.emit(UiEvent.Snackbar("Saved GitHub update repository"))
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        viewModelScope.launch {
            val repo = repository.getSnapshot().githubRepo
            if (repo.isBlank()) {
                if (manual) _events.emit(UiEvent.Snackbar("Set your GitHub repo (owner/repo) in Settings first."))
                return@launch
            }
            _uiState.update { it.copy(isCheckingUpdate = true) }
            repository.setLastOtaCheckEpochMs(System.currentTimeMillis())
            otaManager.checkForUpdate(repo)
                .onSuccess { release ->
                    if (release != null) {
                        val skipped = repository.getSnapshot().skippedOtaVersion
                        if (manual || release.versionName != skipped) {
                            _uiState.update { it.copy(availableUpdate = release) }
                        }
                    } else if (manual) {
                        _events.emit(UiEvent.Snackbar("You're on the latest version."))
                    }
                }
                .onFailure { err ->
                    if (manual) _events.emit(UiEvent.Snackbar(err.message ?: "Update check failed."))
                }
            _uiState.update { it.copy(isCheckingUpdate = false) }
        }
    }

    fun dismissUpdate() {
        val version = _uiState.value.availableUpdate?.versionName
        _uiState.update { it.copy(availableUpdate = null) }
        if (version != null) {
            viewModelScope.launch { repository.setSkippedOtaVersion(version) }
        }
    }

    fun downloadAndInstallUpdate() {
        val release = _uiState.value.availableUpdate ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingUpdate = true, downloadProgress = 0f) }
            otaManager.downloadApk(
                context = getApplication(),
                downloadUrl = release.apkDownloadUrl,
                onProgress = { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }
                }
            ).onSuccess { apkFile ->
                _uiState.update { it.copy(isDownloadingUpdate = false, downloadedApkFile = apkFile) }
                _events.emit(UiEvent.LaunchInstallApk(apkFile))
            }.onFailure { err ->
                _uiState.update { it.copy(isDownloadingUpdate = false) }
                _events.emit(UiEvent.Snackbar(err.message ?: "APK download failed."))
            }
        }
    }
}
