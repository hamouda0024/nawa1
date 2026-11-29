package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.AgentPreferences
import com.example.data.local.ModelProfile
import com.example.nq.core.BenchmarkItem
import com.example.nq.core.ModelTelemetry

@Composable
fun SettingsScreen(
    preferences: AgentPreferences,
    telemetry: ModelTelemetry,
    benchmarks: List<BenchmarkItem>,
    isRunningBenchmarks: Boolean,
    isArabic: Boolean,
    onSelectModel: (String) -> Unit,
    onSelectKvQuant: (String) -> Unit,
    onSetIdleMinutes: (Int) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectDarkMode: (String) -> Unit,
    onPickGguf: () -> Unit,
    onSimulateTrimMemory: () -> Unit,
    onSetPassphrase: (String) -> Unit,
    onExportBackup: (String?) -> Unit,
    onImportBackup: (String?) -> Unit,
    onRunBenchmarks: () -> Unit,
    onClearAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPassphraseDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var exportPassphraseDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Device Hardware & Model Profile
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (isArabic) "النموذج اللغوي وإدارة الذاكرة (RAM)" else "Model Profile & Memory",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    telemetry.hardwareProfile?.let { hw ->
                        Text(
                            text = if (isArabic) {
                                "الجهاز: ${hw.primaryAbi} • الذاكرة الكلية: ${hw.totalRamMb} MB • المتاح: ${hw.availableRamMb} MB\nالاختيار التلقائي الموصى به: ${hw.recommendedModel.displayName}"
                            } else {
                                "ABI: ${hw.primaryAbi} • Total RAM: ${hw.totalRamMb} MB • Avail: ${hw.availableRamMb} MB\nAuto Recommended: ${hw.recommendedModel.displayName}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val options = listOf("AUTO" to (if (isArabic) "تلقائي حسب الجهاز" else "Auto by Device RAM")) +
                        ModelProfile.entries.map { it.id to "${it.displayName} (~${it.approxSizeMb} MB)" }

                    options.forEach { (id, label) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferences.selectedModelId == id,
                                onClick = { onSelectModel(id) }
                            )
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    OutlinedButton(
                        onClick = onPickGguf,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isArabic) "فحص وتحميل ملف GGUF محلي" else "Inspect Local .gguf File")
                    }
                    if (preferences.customGgufInfo.isNotBlank()) {
                        Text(
                            text = "${preferences.customGgufName}: ${preferences.customGgufInfo}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    Text(
                        text = if (isArabic) "تكميم KV Cache (السياق: 2048 توكن):" else "KV Cache Quantization (2048 ctx):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preferences.kvCacheQuant == "q8_0",
                            onClick = { onSelectKvQuant("q8_0") },
                            label = { Text("q8_0 (~50% أقل RAM)") }
                        )
                        FilterChip(
                            selected = preferences.kvCacheQuant == "f16",
                            onClick = { onSelectKvQuant("f16") },
                            label = { Text("f16 (دقة قصوى)") }
                        )
                    }

                    Text(
                        text = if (isArabic) {
                            "تفريغ النموذج تلقائياً بعد الخمول: ${preferences.idleUnloadMinutes} دقائق"
                        } else {
                            "Idle Auto-Unload Timeout: ${preferences.idleUnloadMinutes} min"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = preferences.idleUnloadMinutes.toFloat(),
                        onValueChange = { onSetIdleMinutes(it.toInt()) },
                        valueRange = 1f..10f,
                        steps = 8
                    )

                    OutlinedButton(
                        onClick = onSimulateTrimMemory,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("simulate_trim_btn")
                    ) {
                        Text(if (isArabic) "اختبار ضغط الذاكرة (onTrimMemory)" else "Test System Trim Memory")
                    }
                    telemetry.lastTrimEvent?.let { ev ->
                        Text(
                            text = "${if (isArabic) "آخر حدث:" else "Last event:"} $ev",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }

        // 2. Language, Theme & Encryption
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isArabic) "الواجهة والأمان" else "UI & Security",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preferences.uiLanguage == "ar",
                            onClick = { onSelectLanguage("ar") },
                            label = { Text("العربية (RTL)") }
                        )
                        FilterChip(
                            selected = preferences.uiLanguage == "en",
                            onClick = { onSelectLanguage("en") },
                            label = { Text("English (LTR)") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preferences.darkMode == "dark",
                            onClick = { onSelectDarkMode("dark") },
                            label = { Text(if (isArabic) "داكن (Obsidian)" else "Dark") }
                        )
                        FilterChip(
                            selected = preferences.darkMode == "light",
                            onClick = { onSelectDarkMode("light") },
                            label = { Text(if (isArabic) "فاتح (Alabaster)" else "Light") }
                        )
                    }
                    OutlinedButton(
                        onClick = { showPassphraseDialog = true },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (preferences.encryptionEnabled) {
                                if (isArabic) "قفل التشفير مفعّل (تعديل/تعطيل)" else "Vault Lock Active (Edit/Disable)"
                            } else {
                                if (isArabic) "تفعيل قفل التشفير المحلي (AES-256)" else "Enable Local Encryption Lock"
                            }
                        )
                    }
                }
            }
        }

        // 3. Export / Import / Clear
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isArabic) "النسخ الاحتياطي والبيانات" else "Backup & Data",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportPassphraseDialog = true },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isArabic) "تصدير JSON" else "Export JSON")
                        }
                        OutlinedButton(
                            onClick = { onImportBackup(null) },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isArabic) "استيراد JSON" else "Import JSON")
                        }
                    }
                    Button(
                        onClick = { showClearConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "مسح البيانات وإعادة التهيئة" else "Clear All Local Data")
                    }
                }
            }
        }

        // 4. Live Self-Test & Benchmarks (Section 15)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (isArabic) "اختبارات الأداء والتحقق الحية" else "Live Benchmarks & Self-Tests",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Button(
                        onClick = onRunBenchmarks,
                        enabled = !isRunningBenchmarks,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("run_benchmarks_btn")
                    ) {
                        Text(
                            if (isRunningBenchmarks) {
                                if (isArabic) "جاري القياس..." else "Running..."
                            } else {
                                if (isArabic) "تشغيل اختبارات القسم 15 الآن" else "Run Section 15 Benchmarks"
                            }
                        )
                    }
                    benchmarks.forEach { b ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(b.name, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${if (isArabic) "الهدف:" else "Target:"} ${b.target} | ${b.measured}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (b.passed) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                contentDescription = null,
                                tint = if (b.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPassphraseDialog) {
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPassphraseDialog = false },
            title = { Text(if (isArabic) "تعيين عبارة مرور التشفير" else "Set Vault Passphrase") },
            text = {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(if (isArabic) "اتركه فارغاً لتعطيل القفل" else "Leave empty to disable") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSetPassphrase(pass)
                    showPassphraseDialog = false
                }) {
                    Text(if (isArabic) "حفظ" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPassphraseDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
    }

    if (exportPassphraseDialog) {
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { exportPassphraseDialog = false },
            title = { Text(if (isArabic) "تصدير نسخة احتياطية" else "Export Snapshot") },
            text = {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(if (isArabic) "كلمة سر تشفير اختيارية" else "Optional encryption passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    exportPassphraseDialog = false
                    onExportBackup(pass.ifBlank { null })
                }) {
                    Text(if (isArabic) "تصدير" else "Export")
                }
            },
            dismissButton = {
                TextButton(onClick = { exportPassphraseDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(if (isArabic) "تأكيد مسح البيانات" else "Confirm Clear Data") },
            text = {
                Text(
                    if (isArabic) {
                        "سيتم حذف القواعد المخصصة، المستندات المفهرسة، والأمثلة المكتسبة، مع الإبقاء على المهارات الأساسية."
                    } else {
                        "This deletes custom rules, indexed documents, and learned examples while restoring defaults."
                    }
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showClearConfirm = false
                        onClearAllData()
                    }
                ) {
                    Text(if (isArabic) "مسح" else "Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
    }
}
