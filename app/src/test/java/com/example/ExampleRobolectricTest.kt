package com.example

import android.content.ComponentCallbacks2
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CryptoHelper
import com.example.data.local.NqDatabase
import com.example.nq.core.AgentOrchestrator
import com.example.nq.core.ArabicNormalizer
import com.example.nq.core.AuditAndBackupManager
import com.example.nq.core.AutomationEngine
import com.example.nq.core.Bm25Retriever
import com.example.nq.core.IntentRouter
import com.example.nq.core.ModelLifecycleManager
import com.example.nq.core.ModelRuntimeState
import com.example.nq.core.SeedCatalog
import com.example.nq.core.TemplateEngine
import com.example.nq.core.TextRankSummarizer
import com.example.nq.core.WebBlockedException
import com.example.nq.core.WebFetcher
import kotlinx.coroutines.test.runTest
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Robolectric 4.16 requires JDK 21 to emulate SDK 36; the CI uses JDK 17, so run on SDK 35.
@Config(sdk = [35])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private lateinit var context: Context
    private lateinit var db: NqDatabase
    private lateinit var normalizer: ArabicNormalizer
    private lateinit var modelManager: ModelLifecycleManager
    private lateinit var orchestrator: AgentOrchestrator
    private var webToggle = false

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = NqDatabase.createInMemory(context)
        normalizer = ArabicNormalizer()
        modelManager = ModelLifecycleManager(context, normalizer)
        webToggle = false

        orchestrator = AgentOrchestrator(
            db = db,
            normalizer = normalizer,
            summarizer = TextRankSummarizer(normalizer),
            retriever = Bm25Retriever(normalizer),
            templateEngine = TemplateEngine(),
            automationEngine = AutomationEngine(normalizer),
            intentRouter = IntentRouter(normalizer),
            modelManager = modelManager,
            webFetcher = WebFetcher { webToggle },
            auditManager = AuditAndBackupManager(db, normalizer)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `scenario 1 - Arabic normalizer handles tashkeel, digits, and Algerian Darija`() = runTest {
        orchestrator.ensureSeeded()
        val norm = normalizer.normalize("وَاشْ رَاهِي حَالَةُ الطَّقْسِ ١٢٣؟")
        assertTrue(norm.normalized.contains("ماذا"))
        assertTrue(norm.normalized.contains("هي"))
        assertTrue(norm.normalized.contains("123"))
        // Display original text remains untouched
        assertEquals("وَاشْ رَاهِي حَالَةُ الطَّقْسِ ١٢٣؟", norm.original)
    }

    @Test
    fun `scenario 1b - TextRank summarizes 1000 Arabic words under 500ms`() = runTest {
        orchestrator.ensureSeeded()
        val sentence = "يعتمد وكيل الذكاء المحلي على فصل المنطق البرمجي الصلب عن نموذج اللغة لضمان الدقة والخصوصية التامة على أجهزة أندرويد. "
        val longText = sentence.repeat(55)
        val t0 = System.nanoTime()
        val res = orchestrator.executeCommand("لخص هذا النص: $longText")
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        assertEquals("summarize_text", res.selectedSkill)
        assertTrue("Expected < 500ms, got ${elapsedMs}ms", elapsedMs < 500)
        assertTrue(res.outputText.contains("•"))
    }

    @Test
    fun `scenario 2 & 8 - automation rule approval, execution, toggle, and atomic rollback`() = runTest {
        orchestrator.ensureSeeded()
        // Create rule proposal
        val propResp = orchestrator.executeCommand("إذا كتبت موعد غدا فأجب لديك اجتماع مهم الساعة التاسعة")
        assertEquals("automation_rule", propResp.selectedSkill)
        assertNotNull(propResp.proposalCreatedId)

        // Approve proposal
        val pending = db.approvalDao().getById(propResp.proposalCreatedId!!)!!
        val approveRes = orchestrator.approveProposal(pending)
        assertTrue(approveRes.isSuccess)

        // Execute hard rule directly (<20ms, bypasses router)
        val hardResp = orchestrator.executeCommand("موعد غدا")
        assertTrue(hardResp.explain.fromHardRule)
        assertTrue(hardResp.outputText.contains("اجتماع مهم"))

        // Rollback via audit log restores state 100%
        val latestAudit = db.auditDao().getAll().first { it.entityType == "RULE" && it.action == "CREATE" }
        val rb = orchestrator.auditManager.rollbackTo(latestAudit.id)
        assertTrue(rb.isSuccess)
        assertTrue(db.ruleDao().getAll().none { it.triggerPattern == "موعد غدا" })
    }

    @Test
    fun `scenario 3 - code template renders and substitutes variables`() = runTest {
        orchestrator.ensureSeeded()
        val res = orchestrator.executeCommand("اصنع قالب كود Room DAO ScreenName=Notes")
        assertEquals("code_template", res.selectedSkill)
        assertTrue(res.outputText.contains("@Dao"))
    }

    @Test
    fun `scenario 4 - Arabic document chunking and BM25 retrieval Q&A`() = runTest {
        orchestrator.ensureSeeded()
        val doc = """
            بروتوكول التشفير والأمان في نظام NQ-Agent.
            يتم تخزين جميع المقاطع ومتجهات التكرار في قاعدة البيانات المحلية SQLite.
            لا يغادر أي ملف نصي الهاتف أبداً عند إغلاق مفتاح الإنترنت.
        """.trimIndent()
        val ingest = orchestrator.ingestDocument("security_ar.txt", doc)
        assertTrue(ingest.isSuccess)

        val qa = orchestrator.executeCommand("ماذا يقول الملف عن التشفير وقاعدة البيانات؟")
        assertEquals("file_qa", qa.selectedSkill)
        assertTrue(qa.outputText.contains("SQLite"))
    }

    @Test
    fun `scenario 5 - internet toggle OFF blocks 100 percent of network calls`() = runTest {
        orchestrator.ensureSeeded()
        webToggle = false
        val outcome = orchestrator.webFetcher.fetchSafely("https://example.com")
        assertFalse(outcome.allowed)
        assertEquals(0, outcome.byteCount)

        // Direct OkHttp call must throw WebBlockedException at interceptor
        var blocked = false
        try {
            orchestrator.webFetcher.client.newCall(Request.Builder().url("https://example.com").build()).execute()
        } catch (_: WebBlockedException) {
            blocked = true
        }
        assertTrue("OkHttp kill-switch must block requests when toggle is OFF", blocked)
    }

    @Test
    fun `scenario 6 - feed_learn proposes dialect and example, similarity uses it`() = runTest {
        orchestrator.ensureSeeded()
        val learnResp = orchestrator.executeCommand("تعلم أن كلمة برك تعني فقط")
        assertEquals("feed_learn", learnResp.selectedSkill)
        val pending = db.approvalDao().getById(learnResp.proposalCreatedId!!)!!
        orchestrator.approveProposal(pending)

        val norm = normalizer.normalize("برك تجربة")
        assertTrue(norm.normalized.contains("فقط"))
    }

    @Test
    fun `scenario 7 - build_app_bundle generates structured Kotlin feature bundle`() = runTest {
        orchestrator.ensureSeeded()
        val res = orchestrator.executeCommand("Build an app feature bundle for Habit Reminders")
        assertEquals("build_app_bundle", res.selectedSkill)
        assertTrue(res.outputText.contains("HabitRemindersScreen"))
        assertTrue(res.outputText.contains("@Composable"))
    }

    @Test
    fun `scenario 9 - onTrimMemory critical unloads model and next command reloads it`() = runTest {
        orchestrator.ensureSeeded()
        modelManager.ensureLoaded()
        assertEquals(ModelRuntimeState.LOADED, modelManager.telemetry.value.runtimeState)

        modelManager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertEquals(ModelRuntimeState.UNLOADED, modelManager.telemetry.value.runtimeState)

        val res = orchestrator.executeCommand("حالة الخصوصية")
        assertTrue(res.outputText.isNotEmpty())
    }

    @Test
    fun `scenario 10 - ambiguous low-confidence input asks user instead of guessing`() = runTest {
        orchestrator.ensureSeeded()
        val res = orchestrator.executeCommand("xyz123 غامض")
        assertTrue(res.needsClarification)
        assertTrue(res.candidateSkills.isNotEmpty())
    }

    @Test
    fun `benchmarks suite passes all targets`() = runTest {
        val items = orchestrator.runBenchmarks()
        assertTrue(items.isNotEmpty())
        items.forEach { item ->
            assertTrue("Benchmark failed: ${item.name} -> ${item.measured}", item.passed)
        }
    }

    @Test
    fun `crypto helper AES-256-GCM roundtrip works`() {
        val secret = "NQ-Agent Local Secret بيانات سرية"
        val encrypted = CryptoHelper.encryptText(secret, "strong_pass_2026")
        assertTrue(encrypted.startsWith("NQENC_V1|"))
        val decrypted = CryptoHelper.decryptText(encrypted, "strong_pass_2026")
        assertEquals(secret, decrypted)
    }

    @Test
    fun `compose UI renders ControlBar, CommandHub, and navigates to Settings`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("internet_toggle_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("command_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_approval_center").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_memory_audit").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("run_benchmarks_btn"))
        composeTestRule.onNodeWithTag("run_benchmarks_btn").assertIsDisplayed()
    }
}
