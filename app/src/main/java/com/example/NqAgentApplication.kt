package com.example

import android.app.Application
import com.example.data.local.NqDatabase
import com.example.data.local.PreferencesStore
import com.example.nq.core.AgentOrchestrator
import com.example.nq.core.ArabicNormalizer
import com.example.nq.core.AuditAndBackupManager
import com.example.nq.core.AutomationEngine
import com.example.nq.core.Bm25Retriever
import com.example.nq.core.IntentRouter
import com.example.nq.core.ModelLifecycleManager
import com.example.nq.core.TemplateEngine
import com.example.nq.core.TextRankSummarizer
import com.example.nq.core.WebFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class NqAgentApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var webAccessAllowed: Boolean = false
        private set

    lateinit var database: NqDatabase
        private set
    lateinit var preferencesStore: PreferencesStore
        private set
    lateinit var normalizer: ArabicNormalizer
        private set
    lateinit var modelManager: ModelLifecycleManager
        private set
    lateinit var orchestrator: AgentOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        database = NqDatabase.getInstance(this)
        preferencesStore = PreferencesStore(this)
        normalizer = ArabicNormalizer()
        modelManager = ModelLifecycleManager(this, normalizer)
        registerComponentCallbacks(modelManager)

        val summarizer = TextRankSummarizer(normalizer)
        val retriever = Bm25Retriever(normalizer)
        val templateEngine = TemplateEngine()
        val automationEngine = AutomationEngine(normalizer)
        val intentRouter = IntentRouter(normalizer)
        val webFetcher = WebFetcher { webAccessAllowed }
        val auditManager = AuditAndBackupManager(database, normalizer)

        orchestrator = AgentOrchestrator(
            db = database,
            normalizer = normalizer,
            summarizer = summarizer,
            retriever = retriever,
            templateEngine = templateEngine,
            automationEngine = automationEngine,
            intentRouter = intentRouter,
            modelManager = modelManager,
            webFetcher = webFetcher,
            auditManager = auditManager
        )

        appScope.launch {
            orchestrator.ensureSeeded()
            preferencesStore.preferencesFlow.collectLatest { prefs ->
                webAccessAllowed = prefs.webAccessEnabled
                modelManager.configure(
                    selectedModelId = prefs.selectedModelId,
                    kvQuant = prefs.kvCacheQuant,
                    idleUnloadMin = prefs.idleUnloadMinutes,
                    customGgufName = prefs.customGgufName
                )
            }
        }
    }
}
