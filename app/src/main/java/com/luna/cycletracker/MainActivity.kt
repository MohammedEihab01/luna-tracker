package com.luna.cycletracker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.model.ThemeMode
import com.luna.cycletracker.ui.MainViewModel
import com.luna.cycletracker.ui.UiEvent
import com.luna.cycletracker.ui.screens.HistoryScreen
import com.luna.cycletracker.ui.screens.HomeScreen
import com.luna.cycletracker.ui.screens.PeriodEditorSheet
import com.luna.cycletracker.ui.screens.SettingsScreen
import com.luna.cycletracker.ui.theme.LunaTheme
import java.io.File
import java.time.LocalDate

enum class LunaTab(val label: String) {
    TODAY("Today"),
    CALENDAR("Calendar"),
    SETTINGS("Settings")
}

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LunaApp(viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LunaApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(LunaTab.TODAY) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<PeriodEntry?>(null) }
    var defaultEditorStartDate by remember { mutableStateOf(LocalDate.now()) }
    var pendingInstallFile by remember { mutableStateOf<File?>(null) }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onGoogleSignInResult(result.data)
    }

    val calendarAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onCalendarAuthorizationResult(result.data)
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val file = pendingInstallFile
        if (file != null && viewModel.otaManager.canInstallPackages(context)) {
            context.startActivity(viewModel.otaManager.buildInstallIntent(context, file))
            pendingInstallFile = null
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.LaunchIntentSender -> {
                    calendarAuthLauncher.launch(
                        IntentSenderRequest.Builder(event.pendingIntent).build()
                    )
                }
                is UiEvent.LaunchInstallApk -> {
                    if (viewModel.otaManager.canInstallPackages(context)) {
                        context.startActivity(viewModel.otaManager.buildInstallIntent(context, event.apkFile))
                    } else {
                        pendingInstallFile = event.apkFile
                        snackbarHostState.showSnackbar("Allow installing updates from Luna to finish updating.")
                        unknownSourcesLauncher.launch(viewModel.otaManager.buildUnknownSourcesIntent(context))
                    }
                }
            }
        }
    }

    LunaTheme(themeMode = state.themeMode) {
        val isDark = when (state.themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
        }
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (currentTab) {
                                LunaTab.TODAY -> "Luna"
                                LunaTab.CALENDAR -> "Calendar & History"
                                LunaTab.SETTINGS -> "Settings"
                            },
                            style = MaterialTheme.typography.headlineSmall
                        )
                    },
                    actions = {
                        IconButton(onClick = { viewModel.toggleThemeQuick() }) {
                            Icon(
                                imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = "Toggle light/dark mode"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    LunaTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            LunaTab.TODAY -> Icons.Outlined.Today
                            LunaTab.CALENDAR -> Icons.Outlined.CalendarMonth
                            LunaTab.SETTINGS -> Icons.Outlined.Settings
                        }
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            when (currentTab) {
                LunaTab.TODAY -> HomeScreen(
                    state = state,
                    onPeriodStartedToday = { viewModel.logPeriodStartedToday() },
                    onPeriodEndedToday = { viewModel.logPeriodEndedToday() },
                    onOpenAddEntry = {
                        editingEntry = null
                        defaultEditorStartDate = LocalDate.now()
                        showEditorSheet = true
                    },
                    onSyncNow = { viewModel.syncNow() },
                    onDownloadUpdate = { viewModel.downloadAndInstallUpdate() },
                    onDismissUpdate = { viewModel.dismissUpdate() },
                    modifier = Modifier.padding(innerPadding)
                )

                LunaTab.CALENDAR -> HistoryScreen(
                    state = state,
                    onEditEntry = { entry ->
                        editingEntry = entry
                        defaultEditorStartDate = entry.startDate
                        showEditorSheet = true
                    },
                    onAddEntryForDate = { date ->
                        editingEntry = null
                        defaultEditorStartDate = date
                        showEditorSheet = true
                    },
                    modifier = Modifier.padding(innerPadding)
                )

                LunaTab.SETTINGS -> SettingsScreen(
                    state = state,
                    onSignInGoogle = {
                        googleSignInLauncher.launch(viewModel.authManager.getSignInIntent())
                    },
                    onSignOutGoogle = { viewModel.signOutGoogle() },
                    onCreateCalendar = { viewModel.createDedicatedCalendar() },
                    onLinkExistingCalendar = { viewModel.openExistingCalendarPicker() },
                    onSelectExistingCalendar = { cal, kw -> viewModel.linkExistingCalendar(cal, kw) },
                    onDismissCalendarPicker = { viewModel.dismissCalendarPicker() },
                    onSyncNow = { viewModel.syncNow() },
                    onThemeModeChange = { viewModel.setThemeMode(it) },
                    onUpdateOwnerShareDetails = { viewModel.updateOwnerShareDetails(it) },
                    onGeneratePartnerCode = { email, name, showDetails ->
                        viewModel.generatePartnerShareCode(email, name, showDetails)
                    },
                    onRefreshPartnerRules = { viewModel.refreshPartnerRules() },
                    onRevokePartnerAccess = { viewModel.revokePartnerAccess(it) },
                    onShareCodeText = { code ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Join my Luna cycle tracker (View Only) with this code:\n$code")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Partner Code"))
                    },
                    onJoinWithPartnerCode = { code -> viewModel.joinWithPartnerCode(code) },
                    onLeavePartnerMode = { viewModel.leavePartnerMode() },
                    onUpdateGithubRepo = { viewModel.updateGithubRepo(it) },
                    onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                    onDownloadUpdate = { viewModel.downloadAndInstallUpdate() },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }

        if (showEditorSheet) {
            PeriodEditorSheet(
                initialEntry = editingEntry,
                defaultStartDate = defaultEditorStartDate,
                onSave = { viewModel.savePeriod(it) },
                onDelete = { viewModel.deletePeriod(it) },
                onDismiss = { showEditorSheet = false }
            )
        }
    }
}
