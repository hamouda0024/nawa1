package com.example.ui

import android.app.Application
import android.content.ComponentCallbacks2
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.NqAgentApplication
import com.example.data.local.AgentPreferences
import com.example.data.local.AuditLogEntity
import com.example.data.local.CryptoHelper
import com.example.data.local.DialectEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.ExampleEntity
import com.example.data.local.KnowledgeEntity
import com.example.data.local.MetricEntity
import com.example.data.local.PendingApprovalEntity
import com.example.data.local.RuleEntity
import com.example.data.local.SkillEntity
import com.example.nq.core.BenchmarkItem
import com.example.nq.core.ExecutionResponse
import com.example.nq.core.ModelTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CommandHubUiState(
    val inputText: String = "",
    val isExecuting: Boolean = false,
    val responses: List<ExecutionResponse> = emptyList(),
    val statusBanner: String? = null,
    val benchmarks: List<BenchmarkItem> = emptyList(),
    val isRunningBenchmarks: Boolean = false,
    val showInternetEnablePrompt: Boolean = false,
    val isVaultLocked: Boolean = false,
    val lockError: String? = null
)

class NqViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NqAgentApplication
    private val db = app.database
    private val prefsStore = app.preferencesStore
    private val orchestrator = app.orchestrator
    private val modelManager = app.modelManager

    private val _uiState = MutableStateFlow(CommandHubUiState())
    val uiState: StateFlow<CommandHubUiState> = _uiState.asStateFlow()

    val preferences: StateFlow<AgentPreferences> = prefsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AgentPreferences())

    val telemetry: StateFlow<ModelTelemetry> = modelManager.telemetry

    val skills: StateFlow<List<SkillEntity>> = db.skillDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val rules: StateFlow<List<RuleEntity>> = db.ruleDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val knowledge: StateFlow<List<KnowledgeEntity>> = db.knowledgeDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val examples: StateFlow<List<ExampleEntity>> = db.exampleDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val documents: StateFlow<List<DocumentEntity>> = db.documentDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val dialects: StateFlow<List<DialectEntity>> = db.dialectDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val pendingApprovals: StateFlow<List<PendingApprovalEntity>> = db.approvalDao().observePending()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = db.auditDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val metrics: StateFlow<List<MetricEntity>> = db.metricDao().observeRecent()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        viewModelScope.launch {
            orchestrator.ensureSeeded()
            val snap = prefsStore.getSnapshot()
            if (snap.encryptionEnabled && snap.passphraseHash.isNotBlank()) {
                _uiState.update { it.copy(isVaultLocked = true) }
            }
        }
    }

    fun updateInputText(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun submitCommand(overrideText: String? = null, forcedSkill: String? = null) {
        val text = (overrideText ?: _uiState.value.inputText).trim()
        if (text.isBlank()) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExecuting = true,
                    inputText = if (overrideText == null) "" else it.inputText
                )
            }
            val result = orchestrator.executeCommand(text, forcedSkill)
            _uiState.update { state ->
                state.copy(
                    isExecuting = false,
                    responses = listOf(result) + state.responses,
                    statusBanner = if (result.proposalCreatedId != null) {
                        "تم إرسال اقتراح جديد إلى مركز الموافقة (Approval Center)"
                    } else null
                )
            }
        }
    }

    fun overrideSkillForResponse(response: ExecutionResponse, newSkill: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExecuting = true) }
            val reExecuted = orchestrator.executeCommand(response.userInput, forcedSkillName = newSkill)
            _uiState.update { state ->
                val updatedList = state.responses.map {
                    if (it.id == response.id) reExecuted.copy(id = response.id) else it
                }
                state.copy(
                    isExecuting = false,
                    responses = updatedList,
                    statusBanner = "تمت إعادة التنفيذ بالمهارة [$newSkill]"
                )
            }
        }
    }

    fun updateTemplateVariable(responseId: Long, key: String, value: String) {
        _uiState.update { state ->
            val updated = state.responses.map { resp ->
                if (resp.id == responseId && resp.templateBody != null) {
                    val newVars = resp.templateVariables.toMutableMap().apply { put(key, value) }
                    val rendered = orchestrator.templateEngine.render(resp.templateBody, newVars)
                    resp.copy(templateVariables = newVars, outputText = rendered)
                } else resp
            }
            state.copy(responses = updated)
        }
    }

    fun requestToggleInternet(targetEnabled: Boolean) {
        if (targetEnabled) {
            // Section 13 exception #2: explicitly confirm enabling internet
            _uiState.update { it.copy(showInternetEnablePrompt = true) }
        } else {
            viewModelScope.launch {
                prefsStore.setWebAccess(false)
                _uiState.update { it.copy(statusBanner = "تم قفل الإنترنت: 0 طلبات شبكية مسموحة") }
            }
        }
    }

    fun confirmEnableInternet(confirm: Boolean) {
        _uiState.update { it.copy(showInternetEnablePrompt = false) }
        if (confirm) {
            viewModelScope.launch {
                prefsStore.setWebAccess(true)
                _uiState.update { it.copy(statusBanner = "تم تفعيل الإنترنت الاختياري مؤقتاً") }
            }
        }
    }

    fun toggleModelLoaded() {
        viewModelScope.launch {
            if (telemetry.value.runtimeState == com.example.nq.core.ModelRuntimeState.LOADED) {
                modelManager.unloadModel("تفريغ يدوي من الشريط العلوي")
            } else {
                modelManager.ensureLoaded()
            }
        }
    }

    fun simulateMemoryPressure() {
        modelManager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        _uiState.update { it.copy(statusBanner = "تمت محاكاة ضغط الذاكرة الحرج (onTrimMemory) وتفريغ النموذج بأمان") }
    }

    fun ingestDocumentFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val (name, text) = withContext(Dispatchers.IO) {
                    val cr = app.contentResolver
                    var fileName = "document.txt"
                    cr.query(uri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) {
                            fileName = cursor.getString(idx) ?: fileName
                        }
                    }
                    val content = cr.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                    fileName to content
                }
                val res = orchestrator.ingestDocument(name, text)
                res.onSuccess { doc ->
                    _uiState.update {
                        it.copy(statusBanner = "تمت فهرسة الملف '${doc.title}' (${doc.chunkCount} مقاطع | ${doc.wordCount} كلمة)")
                    }
                }.onFailure { err ->
                    _uiState.update { it.copy(statusBanner = "تعذر قراءة الملف: ${err.message}") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusBanner = "خطأ في استيراد الملف: ${e.message}") }
            }
        }
    }

    fun ingestSampleArabicDoc() {
        viewModelScope.launch {
            val sampleText = """
                وثيقة سياسة الخصوصية والأمن التقني لمشروع NQ-Agent المحلي.
                يعمل النظام بالكامل داخل الهاتف بدون إرسال أي نصوص أو ملفات إلى خوادم سحابية.
                يعتمد فهم المستندات العربية على تقسيم النص إلى مقاطع متداخلة بحجم 300 إلى 500 كلمة مع تداخل 50 كلمة واحترام حدود الفقرات.
                يتم حساب أوزان BM25 بعد تطبيع الحروف العربية وإزالة التشكيل وتوحيد الألف والتاء المربوطة، ثم تُخزن المقاطع في قاعدة SQLite المحلية بهاش SHA-256.
                أما بخصوص الذاكرة العشوائية RAM، فيتم تحميل النموذج عبر mmap وتفريغه تلقائياً بعد 4 دقائق من الخمول أو عند استدعاء onTrimMemory من نظام أندرويد.
                تخضع كل القواعد والمهارات الجديدة لموافقة المستخدم الصريحة عبر مركز الموافقة مع حفظ سجل التدقيق Audit Log لإتاحة التراجع الفوري.
            """.trimIndent()
            val res = orchestrator.ingestDocument("دليل_الأمان_NQ.txt", sampleText)
            res.onSuccess { doc ->
                _uiState.update {
                    it.copy(statusBanner = "تم تحميل وفهرسة مستند التجربة '${doc.title}' (${doc.chunkCount} مقاطع)")
                }
            }
        }
    }

    fun inspectGgufFromUri(uri: Uri) {
        viewModelScope.launch {
            val (name, info) = withContext(Dispatchers.IO) {
                val cr = app.contentResolver
                var fileName = "model.gguf"
                cr.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) {
                        fileName = cursor.getString(idx) ?: fileName
                    }
                }
                val result = cr.openInputStream(uri)?.use { stream ->
                    modelManager.inspectGgufHeader(stream)
                }
                fileName to (result?.summary ?: "تعذر قراءة الملف")
            }
            prefsStore.setCustomGguf(name, info)
            _uiState.update { it.copy(statusBanner = "GGUF ($name): $info") }
        }
    }

    fun approveProposal(item: PendingApprovalEntity, editedPayloadJson: String? = null) {
        viewModelScope.launch {
            val res = orchestrator.approveProposal(item, editedPayloadJson)
            res.onSuccess { msg ->
                _uiState.update { it.copy(statusBanner = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(statusBanner = err.message ?: "فشلت الموافقة") }
            }
        }
    }

    fun rejectProposal(item: PendingApprovalEntity) {
        viewModelScope.launch {
            orchestrator.rejectProposal(item)
            _uiState.update { it.copy(statusBanner = "تم رفض الاقتراح '${item.title}'") }
        }
    }

    fun toggleRule(rule: RuleEntity) {
        viewModelScope.launch {
            orchestrator.toggleRule(rule)
        }
    }

    fun proposeSkillBump(skill: SkillEntity) {
        viewModelScope.launch {
            val parts = skill.version.split(".").mapNotNull { it.toIntOrNull() }
            val nextVer = if (parts.size == 3) "${parts[0]}.${parts[1]}.${parts[2] + 1}" else "1.0.1"
            orchestrator.proposeSkillUpdate(
                skill = skill,
                newVersion = nextVer,
                newDescriptionAr = "${skill.descriptionAr} (محدّثة v$nextVer)"
            )
            _uiState.update { it.copy(statusBanner = "تم إرسال تحديث ${skill.name} v$nextVer لمركز الموافقة") }
        }
    }

    fun rollbackSkill(skill: SkillEntity) {
        viewModelScope.launch {
            orchestrator.rollbackSkillVersion(skill)
                .onSuccess { msg -> _uiState.update { it.copy(statusBanner = msg) } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
        }
    }

    fun rollbackAuditEntry(auditId: Long) {
        viewModelScope.launch {
            orchestrator.auditManager.rollbackTo(auditId)
                .onSuccess { msg -> _uiState.update { it.copy(statusBanner = msg) } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
        }
    }

    fun setModelProfile(id: String) {
        viewModelScope.launch { prefsStore.setModelProfile(id) }
    }

    fun setKvCacheQuant(quant: String) {
        viewModelScope.launch { prefsStore.setKvCacheQuant(quant) }
    }

    fun setIdleUnloadMinutes(min: Int) {
        viewModelScope.launch { prefsStore.setIdleUnloadMinutes(min) }
    }

    fun setUiLanguage(lang: String) {
        viewModelScope.launch { prefsStore.setUiLanguage(lang) }
    }

    fun setDarkMode(mode: String) {
        viewModelScope.launch { prefsStore.setDarkMode(mode) }
    }

    fun enablePassphraseLock(passphrase: String) {
        viewModelScope.launch {
            if (passphrase.isBlank()) {
                prefsStore.setEncryption(false, "")
                _uiState.update { it.copy(statusBanner = "تم تعطيل قفل التشفير") }
            } else {
                val hash = CryptoHelper.hashPassphrase(passphrase)
                prefsStore.setEncryption(true, hash)
                _uiState.update { it.copy(statusBanner = "تم تفعيل تشفير AES-256-GCM وحماية الجلسة") }
            }
        }
    }

    fun unlockVault(passphrase: String) {
        val stored = preferences.value.passphraseHash
        if (CryptoHelper.verifyPassphrase(passphrase, stored)) {
            _uiState.update { it.copy(isVaultLocked = false, lockError = null) }
        } else {
            _uiState.update { it.copy(lockError = "عبارة المرور غير صحيحة") }
        }
    }

    fun runBenchmarks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningBenchmarks = true) }
            val results = orchestrator.runBenchmarks()
            _uiState.update { it.copy(isRunningBenchmarks = false, benchmarks = results) }
        }
    }

    suspend fun exportBackupJson(passphrase: String? = null): String = withContext(Dispatchers.IO) {
        orchestrator.auditManager.exportSnapshotJson(passphrase)
    }

    fun importBackupFromUri(uri: Uri, passphrase: String? = null) {
        viewModelScope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                }
                orchestrator.auditManager.importSnapshotJson(raw, passphrase)
                    .onSuccess { msg -> _uiState.update { it.copy(statusBanner = msg) } }
                    .onFailure { err -> _uiState.update { it.copy(statusBanner = "فشل الاستيراد: ${err.message}") } }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusBanner = "خطأ في قراءة النسخة الاحتياطية: ${e.message}") }
            }
        }
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                db.clearAllTables()
                prefsStore.clearAll()
                orchestrator.normalizer.clearCache()
                orchestrator.ensureSeeded()
            }
            _uiState.update {
                it.copy(
                    responses = emptyList(),
                    benchmarks = emptyList(),
                    statusBanner = "تم مسح جميع البيانات المخصصة وإعادة تهيئة الوكيل"
                )
            }
        }
    }
}
