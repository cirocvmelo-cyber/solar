package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.export.ReportExporter
import com.example.data.firebase.configureAppCheck
import com.example.data.model.ThemePreference
import com.example.domain.CycleSummary
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.screens.CycleAuditDetailDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ImportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WhatsAppScreen
import com.example.ui.theme.SolarControlTheme
import com.example.ui.theme.SolarTheme
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.ImportViewModel
import com.example.ui.viewmodel.SolarUiState
import com.example.ui.viewmodel.SolarViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before Compose UI or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            if (currentUser == null) {
                SolarControlTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
                    }
                }
            } else {
                val uid = currentUser!!.uid
                val email = currentUser!!.email.orEmpty()
                key(uid) {
                    SolarControlApp(
                        userId = uid,
                        userEmail = email
                    )
                }
            }
        }
    }
}

private data class NavItemSpec(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavItemSpec(AppTab.DASHBOARD, R.string.nav_dashboard, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    NavItemSpec(AppTab.IMPORT, R.string.nav_import, Icons.Rounded.UploadFile, Icons.Outlined.UploadFile, "nav_import"),
    NavItemSpec(AppTab.HISTORY, R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
    NavItemSpec(AppTab.WHATSAPP, R.string.nav_whatsapp, Icons.Rounded.Chat, Icons.Outlined.Chat, "nav_whatsapp"),
    NavItemSpec(AppTab.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SolarControlApp(
    userId: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val solarVm: SolarViewModel = viewModel(
        key = "solar_$userId",
        factory = SolarViewModel.provideFactory(context)
    )
    val importVm: ImportViewModel = viewModel(key = "import_$userId")

    val uiState by solarVm.uiState.collectAsStateWithLifecycle()
    val activeTab by solarVm.activeTab.collectAsStateWithLifecycle()
    val themePref by solarVm.themePreference.collectAsStateWithLifecycle()
    val importState by importVm.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var auditDetailSummary by remember { mutableStateOf<CycleSummary?>(null) }

    LaunchedEffect(Unit) {
        solarVm.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back handler returns from secondary tabs to Dashboard
    if (activeTab != AppTab.DASHBOARD) {
        BackHandler { solarVm.selectTab(AppTab.DASHBOARD) }
    }

    val systemDark = isSystemInDarkTheme()
    val useDark = when (themePref) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    SolarControlTheme(darkTheme = useDark) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WbSunny,
                                    contentDescription = null,
                                    tint = SolarTheme.colors.solarAmber,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Gestão de Geração & Rateio",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { solarVm.cycleTheme() },
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (useDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = stringResource(R.string.cd_toggle_theme)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            navItems.forEach { item ->
                                val selected = activeTab == item.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { solarVm.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(item.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            navItems.forEach { item ->
                                val selected = activeTab == item.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { solarVm.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        when (val state = uiState) {
                            SolarUiState.Loading -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = stringResource(R.string.loading_workspace),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            is SolarUiState.Error -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Button(onClick = { solarVm.bootstrap() }) {
                                        Text(stringResource(R.string.error_retry))
                                    }
                                }
                            }

                            is SolarUiState.Ready -> {
                                Box(modifier = Modifier.widthIn(max = 920.dp).fillMaxSize()) {
                                    when (activeTab) {
                                        AppTab.DASHBOARD -> DashboardScreen(
                                            state = state,
                                            onSelectCycle = { solarVm.selectCycle(it) },
                                            onTogglePaid = { solarVm.toggleTransferPaid(it.cycle) },
                                            onOpenUnitDetail = { auditDetailSummary = it },
                                            onGoToImport = { solarVm.selectTab(AppTab.IMPORT) },
                                            onGoToWhatsApp = { solarVm.selectTab(AppTab.WHATSAPP) },
                                            onGoToSettings = { solarVm.selectTab(AppTab.SETTINGS) },
                                            onLoadDemo = { solarVm.loadDemoScenario() }
                                        )

                                        AppTab.IMPORT -> ImportScreen(
                                            solarState = state,
                                            importState = importState,
                                            onAddPdfs = { inputs ->
                                                val skipped = importVm.addPdfs(inputs)
                                                if (skipped > 0) {
                                                    solarVm.notifyMessage("$skipped PDF(s) idêntico(s) já estava(m) na fila e foi(ram) ignorado(s).")
                                                }
                                            },
                                            onRemovePdf = { importVm.removePdf(it) },
                                            onProcessWithAi = {
                                                importVm.processPdfsWithAi(
                                                    units = state.workspace.units,
                                                    existingCycles = state.cycles
                                                )
                                            },
                                            onStartManual = {
                                                importVm.startManualDraft(
                                                    referenceCycle = state.summariesDesc.firstOrNull()?.cycle,
                                                    units = state.workspace.units
                                                )
                                            },
                                            onSelectEditorUnit = { importVm.selectEditorUnit(it) },
                                            onToggleSyncUnits = { importVm.toggleSyncUnitsOnSave(it) },
                                            onUpdateHeader = { ref, st, inj, paid, note ->
                                                importVm.updateCycleHeader(ref, st, inj, paid, note)
                                            },
                                            onUpdateBill = { key, transform ->
                                                importVm.updateBill(key, transform)
                                            },
                                            onSaveCycle = { cycle, updatedUnits ->
                                                solarVm.saveCycle(cycle, updatedUnits = updatedUnits) {
                                                    importVm.resetToIdle()
                                                    solarVm.selectTab(AppTab.DASHBOARD)
                                                }
                                            },
                                            onReset = { importVm.resetToIdle() },
                                            onNotify = { solarVm.notifyMessage(it) }
                                        )

                                        AppTab.HISTORY -> HistoryScreen(
                                            state = state,
                                            onExportCsv = {
                                                ReportExporter.exportAndShareCsv(context, state.summariesDesc, state.workspace)
                                            },
                                            onExportPdf = { s ->
                                                ReportExporter.exportAndSharePdf(context, s, state.summariesDesc, state.workspace, state.amortization)
                                            },
                                            onOpenDetail = { auditDetailSummary = it },
                                            onTogglePaid = { solarVm.toggleTransferPaid(it) }
                                        )

                                        AppTab.WHATSAPP -> WhatsAppScreen(
                                            state = state,
                                            onSelectCycle = { solarVm.selectCycle(it) },
                                            onNotify = { solarVm.notifyMessage(it) }
                                        )

                                        AppTab.SETTINGS -> SettingsScreen(
                                            state = state,
                                            userEmail = userEmail,
                                            themePreference = themePref,
                                            onSetTheme = { solarVm.setTheme(it) },
                                            onSaveSettings = { ciro, joao, inv, sc, quota, units ->
                                                solarVm.updateSettings(ciro, joao, inv, sc, quota, units)
                                            },
                                            onAddPartnerEmail = { solarVm.addAllowedPartnerEmail(it) },
                                            onRemovePartnerEmail = { solarVm.removeAllowedPartnerEmail(it) },
                                            onImportBackupJson = { solarVm.importBackupJson(it) },
                                            onRestoreSeed = { solarVm.restoreSeedDec2026() },
                                            onSignOut = {
                                                signOut(credentialManager, scope)
                                            },
                                            onNotify = { solarVm.notifyMessage(it) }
                                        )
                                    }
                                }

                                auditDetailSummary?.let { detail ->
                                    CycleAuditDetailDialog(
                                        summary = detail,
                                        workspace = state.workspace,
                                        onDismiss = { auditDetailSummary = null },
                                        onEdit = { cycle ->
                                            auditDetailSummary = null
                                            importVm.editExistingCycle(cycle)
                                            solarVm.selectTab(AppTab.IMPORT)
                                        },
                                        onExportPdf = { s ->
                                            ReportExporter.exportAndSharePdf(context, s, state.summariesDesc, state.workspace, state.amortization)
                                        },
                                        onDelete = { cycle ->
                                            auditDetailSummary = null
                                            solarVm.deleteCycle(cycle)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
