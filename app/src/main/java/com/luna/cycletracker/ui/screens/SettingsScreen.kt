package com.luna.cycletracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.luna.cycletracker.BuildConfig
import com.luna.cycletracker.model.AppMode
import com.luna.cycletracker.model.CalendarInfo
import com.luna.cycletracker.model.PartnerAccessRule
import com.luna.cycletracker.model.ThemeMode
import com.luna.cycletracker.ui.MainUiState
import com.luna.cycletracker.ui.theme.PaperCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val syncTimeFormatter = DateTimeFormatter.ofPattern("MMM d, h:mm a")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onCreateCalendar: () -> Unit,
    onLinkExistingCalendar: () -> Unit,
    onSelectExistingCalendar: (CalendarInfo, String) -> Unit,
    onDismissCalendarPicker: () -> Unit,
    onSyncNow: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUpdateOwnerShareDetails: (Boolean) -> Unit,
    onGeneratePartnerCode: (email: String, ownerName: String, showDetails: Boolean) -> Unit,
    onRefreshPartnerRules: () -> Unit,
    onRevokePartnerAccess: (PartnerAccessRule) -> Unit,
    onShareCodeText: (String) -> Unit,
    onJoinWithPartnerCode: (String) -> Unit,
    onLeavePartnerMode: () -> Unit,
    onUpdateGithubRepo: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    val isPartnerMode = state.appMode == AppMode.PARTNER_VIEW_ONLY

    var keywordInput by remember(state.calendarKeyword) { mutableStateOf(state.calendarKeyword) }
    var githubRepoInput by remember(state.githubRepo) { mutableStateOf(state.githubRepo) }
    var partnerEmailInput by remember { mutableStateOf("") }
    var ownerNameInput by remember { mutableStateOf("") }
    var partnerCodeInput by remember { mutableStateOf("") }
    var showJoinPartnerDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Google Calendar Database
        PaperCard(contentPadding = 18.dp) {
            Text("Google Calendar Database", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Your cycle data is stored in a Google Calendar you control — keeping it private and portable.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            if (state.googleEmail.isNullOrBlank()) {
                Button(onClick = onSignInGoogle, modifier = Modifier.fillMaxWidth()) {
                    Text("Sign in with Google")
                }
            } else {
                Text(
                    text = "Signed in as ${state.googleEmail}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (state.linkedCalendarName != null) {
                    Text(
                        text = "Linked calendar: ${state.linkedCalendarName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (state.lastSyncEpochMs > 0L) {
                    val formatted = Instant.ofEpochMilli(state.lastSyncEpochMs)
                        .atZone(ZoneId.systemDefault())
                        .format(syncTimeFormatter)
                    Text(
                        text = "Last synced: $formatted",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(12.dp))

                if (!isPartnerMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCreateCalendar,
                            enabled = !state.isSyncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Create New")
                        }
                        OutlinedButton(
                            onClick = onLinkExistingCalendar,
                            enabled = !state.isSyncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Link Existing")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSyncNow,
                        enabled = !state.isSyncing && state.linkedCalendarId != null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Sync, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isSyncing) "Syncing..." else "Sync Now")
                    }
                    TextButton(onClick = onSignOutGoogle) {
                        Text("Sign Out")
                    }
                }
            }
        }

        // 2. Partner Sharing (View-Only)
        PaperCard(contentPadding = 18.dp) {
            Text("Partner Sharing (View Only)", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))

            if (isPartnerMode) {
                Text(
                    text = "You are currently viewing ${state.partnerOwnerName.ifBlank { "your partner" }}'s cycle in strictly view-only mode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onLeavePartnerMode,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Unlink & Return to My Tracker")
                }
            } else {
                Text(
                    text = "Share a read-only calendar view using a LUNA code. You can revoke access anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = ownerNameInput,
                    onValueChange = { ownerNameInput = it },
                    label = { Text("Your display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = partnerEmailInput,
                    onValueChange = { partnerEmailInput = it },
                    label = { Text("Partner's Google email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Share flow, symptoms & notes", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "When off, details stay strictly private even inside Google Calendar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.ownerShareDetails,
                        onCheckedChange = onUpdateOwnerShareDetails
                    )
                }

                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = {
                        onGeneratePartnerCode(partnerEmailInput, ownerNameInput, state.ownerShareDetails)
                    },
                    enabled = !state.isSyncing && state.linkedCalendarId != null && partnerEmailInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Generate Share Code")
                }

                if (state.linkedCalendarId == null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tip: Create or link a Google Calendar above to enable partner sharing.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                state.lastGeneratedPartnerCode?.let { code ->
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Latest Share Code",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = code,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { clipboardManager.setText(AnnotatedString(code)) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                OutlinedButton(
                                    onClick = { onShareCodeText(code) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                        }
                    }
                }

                if (state.partnerRules.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active Viewers", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = onRefreshPartnerRules) {
                            Text("Refresh")
                        }
                    }
                    state.partnerRules.forEach { rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(rule.email, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onRevokePartnerAccess(rule) }) {
                                Text("Revoke", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showJoinPartnerDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Have a Partner Code? Switch to Partner View")
                }
            }
        }

        // 3. Appearance
        PaperCard(contentPadding = 18.dp) {
            Text("Appearance", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        // 4. OTA Updates (GitHub Releases)
        PaperCard(contentPadding = 18.dp) {
            Text("App Updates (GitHub OTA)", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Current version: v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = githubRepoInput,
                onValueChange = { githubRepoInput = it },
                label = { Text("GitHub repo (owner/repo)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onUpdateGithubRepo(githubRepoInput) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Repo")
                }
                Button(
                    onClick = onCheckForUpdates,
                    enabled = !state.isCheckingUpdate,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (state.isCheckingUpdate) "Checking..." else "Check Now")
                }
            }

            state.availableUpdate?.let { release ->
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "New version ready: ${release.versionName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (state.isDownloadingUpdate) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { state.downloadProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onDownloadUpdate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Download & Install ${release.versionName}")
                    }
                }
            }
        }

        // 5. Prediction Algorithm & Disclaimer
        PaperCard(contentPadding = 18.dp) {
            Text("Prediction Model & Privacy", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Predictions combine Empirical Bayes shrinkage with an Exponentially Weighted Moving Average (λ = 0.85) informed by Bull et al. (2019, npj Digital Medicine, 600k+ cycles), Soumpasis et al. (2020), and conditional late-period forecasting (Li & Urteaga et al., JAMIA 2022). All historical logs contribute while recent shifts carry higher weight.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Luna is for personal informational tracking only and is not a contraceptive or medical diagnostic tool.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))
    }

    // Existing calendar picker dialog
    if (state.showCalendarPicker) {
        AlertDialog(
            onDismissRequest = onDismissCalendarPicker,
            title = { Text("Link Existing Calendar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = keywordInput,
                        onValueChange = { keywordInput = it },
                        label = { Text("Event title keyword") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    state.availableCalendars.forEach { cal ->
                        PaperCard(
                            contentPadding = 12.dp,
                            onClick = { onSelectExistingCalendar(cal, keywordInput) }
                        ) {
                            Text(cal.summary, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (cal.primary) "Primary calendar" else cal.accessRole,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismissCalendarPicker) {
                    Text("Cancel")
                }
            }
        )
    }

    // Join partner code dialog
    if (showJoinPartnerDialog) {
        AlertDialog(
            onDismissRequest = { showJoinPartnerDialog = false },
            title = { Text("Enter Partner Share Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste the LUNA-... code your partner shared with you. You'll get view-only access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = partnerCodeInput,
                        onValueChange = { partnerCodeInput = it },
                        label = { Text("Share code") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showJoinPartnerDialog = false
                        onJoinWithPartnerCode(partnerCodeInput)
                    },
                    enabled = partnerCodeInput.isNotBlank()
                ) {
                    Text("Link View")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinPartnerDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
