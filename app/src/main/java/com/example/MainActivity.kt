package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.NqViewModel
import com.example.ui.components.PersistentControlBar
import com.example.ui.components.VaultLockOverlay
import com.example.ui.screens.ApprovalCenterScreen
import com.example.ui.screens.CommandHubScreen
import com.example.ui.screens.MemoryAuditScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.NqAgentTheme
import kotlinx.coroutines.launch

enum class NqTab(val route: String) {
    COMMAND("command_hub"),
    APPROVALS("approval_center"),
    MEMORY("memory_audit"),
    SETTINGS("settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: NqViewModel = viewModel()
            NqAgentRoot(vm)
        }
    }
}

@Composable
fun NqAgentRoot(vm: NqViewModel) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val skills by vm.skills.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val knowledge by vm.knowledge.collectAsStateWithLifecycle()
    val examples by vm.examples.collectAsStateWithLifecycle()
    val dialects by vm.dialects.collectAsStateWithLifecycle()
    val documents by vm.documents.collectAsStateWithLifecycle()
    val pendingApprovals by vm.pendingApprovals.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()

    val isArabic = prefs.uiLanguage == "ar"
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val darkTheme = prefs.darkMode != "light"

    var currentTab by remember { mutableStateOf(NqTab.COMMAND) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pendingExportText by remember { mutableStateOf<String?>(null) }

    // SAF OpenDocument for local text/markdown/json document ingestion (zero broad storage permissions)
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { vm.ingestDocumentFromUri(it) }
    }

    val ggufPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { vm.inspectGgufFromUri(it) }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { vm.importBackupFromUri(it) }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val content = pendingExportText
        if (uri != null && content != null) {
            scope.launch {
                try {
                    vm.getApplication<NqAgentApplication>().contentResolver
                        .openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(content) }
                    snackbarHostState.showSnackbar(if (isArabic) "تم التصدير بنجاح" else "Exported successfully")
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar("Export error: ${e.message}")
                } finally {
                    pendingExportText = null
                }
            }
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        uiState.statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearBanner()
        }
    }

    // BackHandler on non-home tabs returns to Command Hub
    if (currentTab != NqTab.COMMAND) {
        BackHandler { currentTab = NqTab.COMMAND }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        NqAgentTheme(darkTheme = darkTheme) {
            if (uiState.isVaultLocked) {
                VaultLockOverlay(
                    isArabic = isArabic,
                    error = uiState.lockError,
                    onUnlock = vm::unlockVault
                )
                return@NqAgentTheme
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        PersistentControlBar(
                            webEnabled = prefs.webAccessEnabled,
                            telemetry = telemetry,
                            isArabic = isArabic,
                            onToggleInternet = vm::requestToggleInternet,
                            onToggleModel = vm::toggleModelLoaded,
                            onMemoryTap = { currentTab = NqTab.SETTINGS }
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                NqTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val label = tabLabel(tab, isArabic)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            TabIcon(tab, selected, pendingApprovals.size)
                                        },
                                        label = { Text(label, maxLines = 1) },
                                        modifier = Modifier.testTag("nav_${tab.route}")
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
                        if (useNavRail) {
                            NavigationRail {
                                NqTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = { TabIcon(tab, selected, pendingApprovals.size) },
                                        label = { Text(tabLabel(tab, isArabic), maxLines = 1) },
                                        modifier = Modifier.testTag("nav_${tab.route}")
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            when (currentTab) {
                                NqTab.COMMAND -> CommandHubScreen(
                                    inputText = uiState.inputText,
                                    isExecuting = uiState.isExecuting,
                                    responses = uiState.responses,
                                    skills = skills,
                                    documents = documents,
                                    isArabic = isArabic,
                                    onInputChange = vm::updateInputText,
                                    onSendCommand = vm::submitCommand,
                                    onOverrideSkill = vm::overrideSkillForResponse,
                                    onUpdateTemplateVar = vm::updateTemplateVariable,
                                    onPickDocument = {
                                        docPickerLauncher.launch(arrayOf("text/*", "application/json"))
                                    },
                                    onLoadSampleDoc = vm::ingestSampleArabicDoc,
                                    onExportBundle = { bundleMd ->
                                        pendingExportText = bundleMd
                                        createDocumentLauncher.launch("nq_feature_bundle.md")
                                    },
                                    onShowMessage = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )

                                NqTab.APPROVALS -> ApprovalCenterScreen(
                                    pendingItems = pendingApprovals,
                                    isArabic = isArabic,
                                    onApprove = vm::approveProposal,
                                    onReject = vm::rejectProposal
                                )

                                NqTab.MEMORY -> MemoryAuditScreen(
                                    skills = skills,
                                    rules = rules,
                                    knowledge = knowledge,
                                    examples = examples,
                                    dialects = dialects,
                                    documents = documents,
                                    auditLogs = auditLogs,
                                    isArabic = isArabic,
                                    onToggleRule = vm::toggleRule,
                                    onProposeSkillBump = vm::proposeSkillBump,
                                    onRollbackSkill = vm::rollbackSkill,
                                    onRollbackAudit = vm::rollbackAuditEntry
                                )

                                NqTab.SETTINGS -> SettingsScreen(
                                    preferences = prefs,
                                    telemetry = telemetry,
                                    benchmarks = uiState.benchmarks,
                                    isRunningBenchmarks = uiState.isRunningBenchmarks,
                                    isArabic = isArabic,
                                    onSelectModel = vm::setModelProfile,
                                    onSelectKvQuant = vm::setKvCacheQuant,
                                    onSetIdleMinutes = vm::setIdleUnloadMinutes,
                                    onSelectLanguage = vm::setUiLanguage,
                                    onSelectDarkMode = vm::setDarkMode,
                                    onPickGguf = {
                                        ggufPickerLauncher.launch(arrayOf("*/*"))
                                    },
                                    onSimulateTrimMemory = vm::simulateMemoryPressure,
                                    onSetPassphrase = vm::enablePassphraseLock,
                                    onExportBackup = { pass ->
                                        scope.launch {
                                            pendingExportText = vm.exportBackupJson(pass)
                                            val ext = if (pass != null) "nqenc" else "json"
                                            createDocumentLauncher.launch("nq_agent_backup.$ext")
                                        }
                                    },
                                    onImportBackup = {
                                        importJsonLauncher.launch(arrayOf("*/*"))
                                    },
                                    onRunBenchmarks = vm::runBenchmarks,
                                    onClearAllData = vm::clearAllLocalData
                                )
                            }
                        }
                    }
                }
            }

            // Section 13 #2: Explicit confirmation before enabling Internet access
            if (uiState.showInternetEnablePrompt) {
                AlertDialog(
                    onDismissRequest = { vm.confirmEnableInternet(false) },
                    title = {
                        Text(if (isArabic) "تفعيل مفتاح الإنترنت؟" else "Enable Opt-In Internet?")
                    },
                    text = {
                        Text(
                            if (isArabic) {
                                "عند التفعيل، يُسمح لمهارة web_fetch فقط بجلب صفحات الويب أو ملخصات ويكيبيديا مع عزل المحتوى تماماً عن أوامر النظام."
                            } else {
                                "When enabled, only web_fetch is permitted to fetch Wikipedia summaries or web pages inside an untrusted data sandbox."
                            }
                        )
                    },
                    confirmButton = {
                        Button(onClick = { vm.confirmEnableInternet(true) }) {
                            Text(if (isArabic) "تفعيل" else "Enable")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { vm.confirmEnableInternet(false) }) {
                            Text(if (isArabic) "إبقاء مغلقاً" else "Keep Offline")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun TabIcon(tab: NqTab, selected: Boolean, pendingCount: Int) {
    val icon = when (tab) {
        NqTab.COMMAND -> if (selected) Icons.Filled.Terminal else Icons.Outlined.Terminal
        NqTab.APPROVALS -> if (selected) Icons.Filled.Gavel else Icons.Outlined.Gavel
        NqTab.MEMORY -> if (selected) Icons.Filled.Memory else Icons.Outlined.Memory
        NqTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
    }
    if (tab == NqTab.APPROVALS && pendingCount > 0) {
        BadgedBox(badge = { Badge { Text("$pendingCount") } }) {
            Icon(icon, contentDescription = tab.route)
        }
    } else {
        Icon(icon, contentDescription = tab.route)
    }
}

private fun tabLabel(tab: NqTab, isArabic: Boolean): String = when (tab) {
    NqTab.COMMAND -> if (isArabic) "الأوامر" else "Hub"
    NqTab.APPROVALS -> if (isArabic) "الموافقات" else "Approve"
    NqTab.MEMORY -> if (isArabic) "الذاكرة" else "Memory"
    NqTab.SETTINGS -> if (isArabic) "الإعدادات" else "Settings"
}
