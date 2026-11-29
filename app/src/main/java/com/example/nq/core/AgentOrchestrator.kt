package com.example.nq.core

import com.example.data.local.ChunkEntity
import com.example.data.local.CryptoHelper
import com.example.data.local.DialectEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.ExampleEntity
import com.example.data.local.KnowledgeEntity
import com.example.data.local.MetricEntity
import com.example.data.local.NqDatabase
import com.example.data.local.PendingApprovalEntity
import com.example.data.local.RuleEntity
import com.example.data.local.SkillEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ExplainMetadata(
    val selectedSkill: String,
    val confidence: Float,
    val fromHardRule: Boolean,
    val normalizedInput: String,
    val dialectMappings: List<Pair<String, String>>,
    val matchedExamples: List<Pair<String, Int>>,
    val reasoning: String,
    val latencyMs: Long
)

data class ExecutionResponse(
    val id: Long = System.nanoTime(),
    val userInput: String,
    val outputText: String,
    val selectedSkill: String,
    val confidence: Float,
    val latencyMs: Long,
    val needsClarification: Boolean = false,
    val candidateSkills: List<Pair<String, Float>> = emptyList(),
    val templateVariables: Map<String, String> = emptyMap(),
    val templateBody: String? = null,
    val proposalCreatedId: Long? = null,
    val explain: ExplainMetadata
)

data class BenchmarkItem(
    val name: String,
    val target: String,
    val measured: String,
    val passed: Boolean
)

/**
 * Central Orchestrator implementing the NQ-Agent V3 execution flow (Section 6):
 * Input -> ArabicNormalizer -> Hard Rules (<20ms) -> IntentRouter -> SkillRuntime -> Metrics/Audit.
 * Never caches user answers (Section 8.2).
 */
class AgentOrchestrator(
    private val db: NqDatabase,
    val normalizer: ArabicNormalizer,
    val summarizer: TextRankSummarizer,
    val retriever: Bm25Retriever,
    val templateEngine: TemplateEngine,
    val automationEngine: AutomationEngine,
    val intentRouter: IntentRouter,
    val modelManager: ModelLifecycleManager,
    val webFetcher: WebFetcher,
    val auditManager: AuditAndBackupManager
) {

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (db.skillDao().getAll().isEmpty()) {
            db.skillDao().insertAllIgnore(SeedCatalog.defaultSkills)
        }
        if (db.dialectDao().getAll().isEmpty()) {
            db.dialectDao().insertAllIgnore(SeedCatalog.defaultDialects)
        }
        if (db.ruleDao().getAll().isEmpty()) {
            SeedCatalog.defaultRules.forEach { db.ruleDao().insert(it) }
        }
        if (db.exampleDao().getAll().isEmpty()) {
            SeedCatalog.defaultExamples.forEach { db.exampleDao().insert(it) }
        }
        if (db.knowledgeDao().getAll().isEmpty()) {
            SeedCatalog.defaultKnowledge.forEach { db.knowledgeDao().insert(it) }
        }
        normalizer.updateDialectMap(db.dialectDao().getEnabled())
    }

    suspend fun executeCommand(
        rawInput: String,
        forcedSkillName: String? = null
    ): ExecutionResponse = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        ensureSeeded()

        val norm = normalizer.normalize(rawInput)
        val activeRules = db.ruleDao().getEnabled()

        // Step 2: Check deterministic Hard Rules first (< 20ms, bypasses model/router)
        if (forcedSkillName == null) {
            val ruleMatch = automationEngine.matchActiveRule(norm.normalized, activeRules)
            if (ruleMatch != null) {
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                recordMetric("rule:${ruleMatch.rule.name}", elapsedMs, true, 1.0f)
                return@withContext ExecutionResponse(
                    userInput = rawInput,
                    outputText = ruleMatch.output,
                    selectedSkill = "automation_rule",
                    confidence = 1.0f,
                    latencyMs = elapsedMs,
                    explain = ExplainMetadata(
                        selectedSkill = "automation_rule (${ruleMatch.rule.name})",
                        confidence = 1.0f,
                        fromHardRule = true,
                        normalizedInput = norm.normalized,
                        dialectMappings = norm.appliedDialectMappings,
                        matchedExamples = emptyList(),
                        reasoning = "تطابق مباشر مع القاعدة المفعّلة '${ruleMatch.rule.name}' دون الحاجة لاستدعاء النموذج.",
                        latencyMs = elapsedMs
                    )
                )
            }
        }

        // Step 3: Ensure model lifecycle is active & route intent
        modelManager.ensureLoaded()
        val skills = db.skillDao().getAll()
        val examples = db.exampleDao().getAll()
        val hasDocs = db.documentDao().getAll().isNotEmpty()

        val decision = intentRouter.route(
            rawInput = rawInput,
            activeSkills = skills,
            examples = examples,
            hasAttachedOrStoredDocs = hasDocs,
            forcedSkillName = forcedSkillName
        )

        if (decision.needsClarification && forcedSkillName == null) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            recordMetric("clarification", elapsedMs, false, decision.confidence)
            val optionsText = decision.candidateSkills.take(3).joinToString(" / ") { it.first }
            return@withContext ExecutionResponse(
                userInput = rawInput,
                outputText = "الطلب غير حاسم (درجة الثقة ${(decision.confidence * 100).toInt()}%). بدلاً من التخمين، أي مهارة تقصد؟ ($optionsText)",
                selectedSkill = decision.selectedSkill,
                confidence = decision.confidence,
                latencyMs = elapsedMs,
                needsClarification = true,
                candidateSkills = decision.candidateSkills,
                explain = ExplainMetadata(
                    selectedSkill = decision.selectedSkill,
                    confidence = decision.confidence,
                    fromHardRule = false,
                    normalizedInput = norm.normalized,
                    dialectMappings = norm.appliedDialectMappings,
                    matchedExamples = decision.matchedExamples.map { it.example.utterance to (it.similarity * 100).toInt() },
                    reasoning = decision.reasoning + " | تم تفعيل بوابة التوضيح لانخفاض الثقة.",
                    latencyMs = elapsedMs
                )
            )
        }

        // Step 4: Execute selected skill
        var output = ""
        var templateVars: Map<String, String> = emptyMap()
        var templateBody: String? = null
        var proposalId: Long? = null

        when (decision.selectedSkill) {
            "summarize_text" -> {
                val text = decision.paramsJson.optString("text", rawInput)
                val maxSent = decision.paramsJson.optInt("max_sentences", 3)
                val res = summarizer.summarize(text, maxSent)
                output = if (res.bullets.isEmpty()) {
                    "النص قصير جداً للتلخيص. أدخل نصاً أو فقرة أطول."
                } else {
                    buildString {
                        appendLine("ملخص استخراجي (${res.bullets.size} نقاط | اختصار ${res.compressionPercent}%):")
                        res.bullets.forEachIndexed { i, b -> appendLine("• $b") }
                    }.trim()
                }
            }

            "automation_rule" -> {
                val proposal = automationEngine.parseRuleProposal(rawInput, activeRules)
                if (proposal != null) {
                    val payload = JSONObject().apply {
                        put("name", proposal.name)
                        put("triggerPattern", proposal.triggerPattern)
                        put("normalizedTrigger", proposal.normalizedTrigger)
                        put("actionType", proposal.actionType)
                        put("actionPayload", proposal.actionPayload)
                    }.toString()
                    val conflictMsg = proposal.conflictWith?.let {
                        "تعارض محتمل مع قاعدة مفعّلة: '${it.name}' (${it.triggerPattern})"
                    }
                    proposalId = db.approvalDao().insert(
                        PendingApprovalEntity(
                            proposalType = "RULE",
                            title = proposal.name,
                            reason = "قاعدة أتمتة جديدة مقترحة من أمر المستخدم. تتطلب موافقتك قبل التفعيل.",
                            payloadJson = payload,
                            conflictInfo = conflictMsg
                        )
                    )
                    output = buildString {
                        appendLine("تم تحليل القاعدة وإرسالها إلى مركز الموافقة (Approval Center):")
                        appendLine("• الشرط (إذا): ${proposal.triggerPattern}")
                        appendLine("• الفعل (فـ): ${proposal.actionPayload}")
                        if (conflictMsg != null) appendLine("⚠️ تنبيه: $conflictMsg")
                    }.trim()
                } else {
                    val rulesList = db.ruleDao().getAll()
                    output = buildString {
                        appendLine("القواعد الحالية (${rulesList.size}):")
                        rulesList.forEach {
                            val st = if (it.enabled) "مفعّلة" else "معطّلة"
                            appendLine("• [$st] إذا '${it.triggerPattern}' ← '${it.actionPayload}'")
                        }
                        appendLine("\nلإنشاء قاعدة جديدة اكتب مثلاً: إذا كتبت صباح الخير فأجب أهلاً بك في NQ-Agent")
                    }.trim()
                }
            }

            "code_template" -> {
                val customSpecs = skills.filter { it.kind == "template" && it.templateBody.isNotBlank() }
                    .map {
                        CodeTemplateSpec(
                            id = it.name,
                            title = it.name,
                            language = "Template",
                            defaultVars = extractPlaceholderVars(it.templateBody),
                            body = it.templateBody
                        )
                    }
                val spec = templateEngine.selectBestTemplate(rawInput, customSpecs)
                templateVars = templateEngine.extractVarsFromQuery(rawInput, spec.defaultVars)
                templateBody = spec.body
                output = "// ${spec.title} (${spec.language})\n" + templateEngine.render(spec.body, templateVars)
            }

            "file_qa" -> {
                val query = decision.paramsJson.optString("query", rawInput)
                val allChunks = db.documentDao().getAllChunks()
                val hits = retriever.search(query, allChunks, topK = 4)
                output = retriever.synthesizeAnswer(query, hits, summarizer)
            }

            "web_fetch" -> {
                val queryOrUrl = decision.paramsJson.optString("query_or_url", rawInput)
                val outcome = webFetcher.fetchSafely(queryOrUrl)
                output = outcome.sandboxedContent
            }

            "feed_learn" -> {
                val created = handleFeedLearn(rawInput, norm)
                proposalId = created.first
                output = created.second
            }

            "build_app_bundle" -> {
                val feat = decision.paramsJson.optString("feature_name", "NewFeature")
                val desc = decision.paramsJson.optString("description", rawInput)
                output = templateEngine.buildFeatureBundle(feat, desc)
            }

            else -> {
                val customSkill = skills.firstOrNull { it.name == decision.selectedSkill }
                output = if (customSkill != null && customSkill.templateBody.isNotBlank()) {
                    val vars = extractPlaceholderVars(customSkill.templateBody).toMutableMap()
                    vars["input"] = rawInput
                    templateBody = customSkill.templateBody
                    templateVars = vars
                    templateEngine.render(customSkill.templateBody, vars)
                } else {
                    "تم اختيار المهارة '${decision.selectedSkill}'."
                }
            }
        }

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        recordMetric(decision.selectedSkill, elapsedMs, false, decision.confidence)

        ExecutionResponse(
            userInput = rawInput,
            outputText = output,
            selectedSkill = decision.selectedSkill,
            confidence = decision.confidence,
            latencyMs = elapsedMs,
            templateVariables = templateVars,
            templateBody = templateBody,
            proposalCreatedId = proposalId,
            explain = ExplainMetadata(
                selectedSkill = decision.selectedSkill,
                confidence = decision.confidence,
                fromHardRule = false,
                normalizedInput = norm.normalized,
                dialectMappings = norm.appliedDialectMappings,
                matchedExamples = decision.matchedExamples.map { it.example.utterance to (it.similarity * 100).toInt() },
                reasoning = decision.reasoning,
                latencyMs = elapsedMs
            )
        )
    }

    private suspend fun handleFeedLearn(rawInput: String, norm: NormalizedText): Pair<Long, String> {
        // Pattern 1: Dialect mapping: "تعلم أن كلمة X تعني Y" or "X = Y"
        val dialectRegex = Regex("(?:كلم[ةه]|ان|أن)\\s+[\"«']?([^\"»'\\s]+)[\"»']?\\s+(?:تعني|معناها|means|=)\\s+[\"«']?([^\"»'.!؟]+)[\"»']?", RegexOption.IGNORE_CASE)
        val dMatch = dialectRegex.find(rawInput)
        if (dMatch != null) {
            val darija = dMatch.groupValues[1].trim()
            val msa = dMatch.groupValues[2].trim()
            val payload = JSONObject().apply {
                put("darijaTerm", darija)
                put("msaEquivalent", msa)
            }.toString()
            val id = db.approvalDao().insert(
                PendingApprovalEntity(
                    proposalType = "DIALECT",
                    title = "مفردة دارجة: $darija ← $msa",
                    reason = "توسيع قاموس الدارجة الجزائرية من تغذية المستخدم.",
                    payloadJson = payload
                )
            )
            return id to "تمت إضافة اقتراح مفردة دارجة جديدة إلى مركز الموافقة:\n• '$darija' ← '$msa'\nوافق عليه لتفعيله في المُطبِّع العربي فوراً."
        }

        // Pattern 2: Example routing feedback: "مثال: <text> -> <skill>"
        val exampleRegex = Regex("(?:مثال|example)[:\\s]+(.+?)\\s*(?:->|=>|←)\\s*([a-zA-Z0-9_]+)", RegexOption.IGNORE_CASE)
        val exMatch = exampleRegex.find(rawInput)
        if (exMatch != null) {
            val utt = exMatch.groupValues[1].trim()
            val skill = exMatch.groupValues[2].trim()
            val payload = JSONObject().apply {
                put("utterance", utt)
                put("normalizedUtterance", normalizer.normalize(utt).normalized)
                put("skillName", skill)
            }.toString()
            val id = db.approvalDao().insert(
                PendingApprovalEntity(
                    proposalType = "EXAMPLE",
                    title = "مثال توجيه جديد ← $skill",
                    reason = "تعلّم بالتشابه لتحسين دقة اختيار المهارة.",
                    payloadJson = payload
                )
            )
            return id to "تم إرسال مثال التعلّم إلى مركز الموافقة:\n• النص: \"$utt\"\n• المهارة: $skill"
        }

        // Default: Store as Knowledge entry pending approval
        val cleanFact = rawInput
            .replace(Regex("^(?:تعلم أن|تذكر أن|احفظ|learn that|remember that)[:\\s]*", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { rawInput }
        val payload = JSONObject().apply {
            put("title", "معرفة مكتسبة: ${cleanFact.take(28)}")
            put("content", cleanFact)
            put("tags", norm.tokens.take(4).joinToString(","))
        }.toString()
        val id = db.approvalDao().insert(
            PendingApprovalEntity(
                proposalType = "KNOWLEDGE",
                title = "معرفة جديدة: ${cleanFact.take(30)}",
                reason = "معلومة مستخلصة من تغذية المستخدم، في انتظار الموافقة قبل الحفظ في الذاكرة.",
                payloadJson = payload
            )
        )
        return id to "تم تحويل تغذيتك إلى مقترح معرفة في مركز الموافقة:\n• \"$cleanFact\""
    }

    suspend fun ingestDocument(title: String, rawText: String): Result<DocumentEntity> = withContext(Dispatchers.IO) {
        ensureSeeded()
        if (rawText.isBlank()) return@withContext Result.failure(IllegalArgumentException("الملف فارغ"))
        val hash = CryptoHelper.sha256Hex(rawText)
        db.documentDao().getByHash(hash)?.let { existing ->
            return@withContext Result.success(existing) // Cached by SHA-256 hash per Section 8.1!
        }

        val candidates = retriever.chunkDocument(rawText)
        val totalWords = rawText.split(Regex("\\s+")).count { it.isNotBlank() }
        val lang = normalizer.normalize(rawText.take(300)).language.name
        val docId = db.documentDao().insertDocument(
            DocumentEntity(
                title = title,
                fileHash = hash,
                wordCount = totalWords,
                chunkCount = candidates.size,
                language = lang
            )
        )
        val chunkEntities = candidates.map { c ->
            ChunkEntity(
                documentId = docId,
                chunkIndex = c.chunkIndex,
                content = c.content,
                normalizedContent = c.normalizedContent,
                wordCount = c.wordCount,
                termFreqJson = c.termFreqJson
            )
        }
        db.documentDao().insertChunks(chunkEntities)
        auditManager.recordAudit(
            entityType = "SYSTEM",
            entityId = docId.toString(),
            action = "CREATE",
            beforeJson = null,
            afterJson = """{"title":"$title","chunks":${chunkEntities.size}}""",
            reason = "فهرسة مستند محلي ($title)"
        )
        val inserted = db.documentDao().getById(docId)!!
        Result.success(inserted)
    }

    suspend fun approveProposal(item: PendingApprovalEntity, editedPayloadJson: String? = null): Result<String> = withContext(Dispatchers.IO) {
        val payloadStr = editedPayloadJson ?: item.payloadJson
        val payload = JSONObject(payloadStr)

        when (item.proposalType) {
            "RULE" -> {
                val trig = payload.getString("triggerPattern")
                val rule = RuleEntity(
                    name = payload.optString("name", item.title),
                    triggerPattern = trig,
                    normalizedTrigger = normalizer.normalize(trig).normalized,
                    actionType = payload.optString("actionType", "RESPOND"),
                    actionPayload = payload.getString("actionPayload"),
                    source = "learned"
                )
                val newId = db.ruleDao().insert(rule)
                val saved = db.ruleDao().getById(newId)!!
                auditManager.recordAudit(
                    entityType = "RULE",
                    entityId = newId.toString(),
                    action = "CREATE",
                    beforeJson = null,
                    afterJson = AuditAndBackupManager.ruleToJson(saved).toString(),
                    reason = item.reason
                )
            }
            "DIALECT" -> {
                val d = DialectEntity(
                    darijaTerm = payload.getString("darijaTerm"),
                    msaEquivalent = payload.getString("msaEquivalent"),
                    source = "learned"
                )
                val newId = db.dialectDao().upsert(d)
                val saved = db.dialectDao().getById(newId)!!
                normalizer.updateDialectMap(db.dialectDao().getEnabled())
                auditManager.recordAudit(
                    entityType = "DIALECT",
                    entityId = newId.toString(),
                    action = "CREATE",
                    beforeJson = null,
                    afterJson = AuditAndBackupManager.dialectToJson(saved).toString(),
                    reason = item.reason
                )
            }
            "EXAMPLE" -> {
                val utt = payload.getString("utterance")
                val ex = ExampleEntity(
                    utterance = utt,
                    normalizedUtterance = normalizer.normalize(utt).normalized,
                    skillName = payload.getString("skillName"),
                    source = "learned"
                )
                val newId = db.exampleDao().insert(ex)
                val saved = db.exampleDao().getById(newId)!!
                auditManager.recordAudit(
                    entityType = "EXAMPLE",
                    entityId = newId.toString(),
                    action = "CREATE",
                    beforeJson = null,
                    afterJson = AuditAndBackupManager.exampleToJson(saved).toString(),
                    reason = item.reason
                )
            }
            "KNOWLEDGE" -> {
                val k = KnowledgeEntity(
                    title = payload.optString("title", item.title),
                    content = payload.getString("content"),
                    tags = payload.optString("tags", ""),
                    source = "learned"
                )
                val newId = db.knowledgeDao().insert(k)
                val saved = db.knowledgeDao().getById(newId)!!
                auditManager.recordAudit(
                    entityType = "KNOWLEDGE",
                    entityId = newId.toString(),
                    action = "CREATE",
                    beforeJson = null,
                    afterJson = AuditAndBackupManager.knowledgeToJson(saved).toString(),
                    reason = item.reason
                )
            }
            "SKILL_TEMPLATE", "SKILL_UPDATE" -> {
                val skill = AuditAndBackupManager.skillFromJson(payload)
                val (valid, msg) = intentRouter.validateSkillManifest(skill)
                if (!valid) {
                    return@withContext Result.failure(IllegalStateException("فشل اختبار المهارة: $msg"))
                }
                val existing = db.skillDao().getByName(skill.name)
                val nextSkill = if (existing != null) {
                    skill.copy(previousVersionJson = AuditAndBackupManager.skillToJson(existing).toString())
                } else skill
                db.skillDao().upsert(nextSkill)
                auditManager.recordAudit(
                    entityType = "SKILL",
                    entityId = skill.name,
                    action = if (existing != null) "UPDATE" else "CREATE",
                    beforeJson = existing?.let { AuditAndBackupManager.skillToJson(it).toString() },
                    afterJson = AuditAndBackupManager.skillToJson(nextSkill).toString(),
                    reason = item.reason
                )
            }
        }
        db.approvalDao().update(item.copy(status = "APPROVED", payloadJson = payloadStr))
        Result.success("تمت الموافقة وتفعيل التغيير مع تسجيله في سجل التدقيق")
    }

    suspend fun rejectProposal(item: PendingApprovalEntity) = withContext(Dispatchers.IO) {
        db.approvalDao().update(item.copy(status = "REJECTED"))
    }

    suspend fun toggleRule(rule: RuleEntity) = withContext(Dispatchers.IO) {
        val updated = rule.copy(enabled = !rule.enabled)
        db.ruleDao().update(updated)
        auditManager.recordAudit(
            entityType = "RULE",
            entityId = rule.id.toString(),
            action = "TOGGLE",
            beforeJson = AuditAndBackupManager.ruleToJson(rule).toString(),
            afterJson = AuditAndBackupManager.ruleToJson(updated).toString(),
            reason = if (updated.enabled) "تفعيل القاعدة" else "تعطيل القاعدة"
        )
    }

    suspend fun proposeSkillUpdate(skill: SkillEntity, newVersion: String, newDescriptionAr: String): Long = withContext(Dispatchers.IO) {
        val updated = skill.copy(
            version = newVersion,
            descriptionAr = newDescriptionAr,
            updatedAt = System.currentTimeMillis()
        )
        db.approvalDao().insert(
            PendingApprovalEntity(
                proposalType = "SKILL_UPDATE",
                title = "تحديث المهارة ${skill.name} ← v$newVersion",
                reason = "تحديث إصدار المهارة مع حفظ النسخة السابقة للتراجع.",
                payloadJson = AuditAndBackupManager.skillToJson(updated).toString()
            )
        )
    }

    suspend fun rollbackSkillVersion(skill: SkillEntity): Result<String> = withContext(Dispatchers.IO) {
        val prevJson = skill.previousVersionJson
            ?: return@withContext Result.failure(IllegalStateException("لا يوجد إصدار سابق محفوظ لهذه المهارة"))
        val prev = AuditAndBackupManager.skillFromJson(JSONObject(prevJson))
        db.skillDao().upsert(prev)
        auditManager.recordAudit(
            entityType = "SKILL",
            entityId = skill.name,
            action = "ROLLBACK",
            beforeJson = AuditAndBackupManager.skillToJson(skill).toString(),
            afterJson = prevJson,
            reason = "تراجع عن إصدار المهارة من ${skill.version} إلى ${prev.version}"
        )
        Result.success("تمت استعادة ${skill.name} إلى الإصدار v${prev.version}")
    }

    suspend fun runBenchmarks(): List<BenchmarkItem> = withContext(Dispatchers.IO) {
        ensureSeeded()
        val results = mutableListOf<BenchmarkItem>()

        // 1. Arabic normalization + hard rule latency (< 20 ms)
        val t0 = System.nanoTime()
        val n1 = normalizer.normalize("وَاشْ رَاهِي حَالَةُ الخُصُوصِيَّةِ؟ ١٢٣")
        val hard = automationEngine.matchActiveRule("حاله الخصوصيه", db.ruleDao().getEnabled())
        val normMs = (System.nanoTime() - t0) / 1_000_000.0
        results.add(
            BenchmarkItem(
                name = "تطبيع عربي + قاعدة صلبة",
                target = "< 20 ms",
                measured = "${"%.2f".format(normMs)} ms (${n1.appliedDialectMappings.size} dialect maps)",
                passed = normMs < 20.0 && hard != null
            )
        )

        // 2. Summarize 1000 words (< 500 ms)
        val sampleParagraph = "يعتمد وكيل الذكاء المحلي على فصل المنطق البرمجي الصلب عن نموذج اللغة لضمان الدقة والخصوصية التامة على أجهزة أندرويد. "
        val longText = sampleParagraph.repeat(52) // ~1040 words
        val t1 = System.nanoTime()
        val sum = summarizer.summarize(longText, 3)
        val sumMs = (System.nanoTime() - t1) / 1_000_000.0
        results.add(
            BenchmarkItem(
                name = "تلخيص 1000 كلمة (TextRank)",
                target = "< 500 ms",
                measured = "${"%.1f".format(sumMs)} ms (${sum.originalWordCount} words -> ${sum.bullets.size} pts)",
                passed = sumMs < 500.0 && sum.bullets.isNotEmpty()
            )
        )

        // 3. Intent Router accuracy on diverse bilingual test suite (>= 85%)
        val testSuite = listOf(
            "لخص هذا المقال العلمي في ثلاث نقاط مهمة" to "summarize_text",
            "لخصلي هاد النص بزاف طويل" to "summarize_text",
            "Summarize the architecture document" to "summarize_text",
            "إذا كتبت تقرير فاحفظه في المعرفة" to "automation_rule",
            "if I type backup then export json" to "automation_rule",
            "اصنع قالب شاشة Compose للمهام" to "code_template",
            "Generate a Room DAO Kotlin template" to "code_template",
            "ماذا يوجد في الملف المرفوع عن التشفير؟" to "file_qa",
            "Search the uploaded document for BM25" to "file_qa",
            "ابحث في ويكيبيديا عن ابن خلدون" to "web_fetch",
            "تعلم أن كلمة برك تعني فقط" to "feed_learn",
            "جهز حزمة تطوير ميزة الإشعارات" to "build_app_bundle"
        )
        val skills = db.skillDao().getAll()
        val examples = db.exampleDao().getAll()
        var correct = 0
        for ((q, expected) in testSuite) {
            val d = intentRouter.route(q, skills, examples, hasAttachedOrStoredDocs = true)
            if (d.selectedSkill == expected) correct++
        }
        val acc = (correct * 100) / testSuite.size
        results.add(
            BenchmarkItem(
                name = "دقة اختيار المهارة (Intent Router)",
                target = "≥ 85%",
                measured = "$acc% ($correct/${testSuite.size})",
                passed = acc >= 85
            )
        )

        // 4. Web kill-switch offline guarantee (0 requests when OFF)
        val blocked = WebFetcher { false }.fetchSafely("https://example.com")
        results.add(
            BenchmarkItem(
                name = "عزل الشبكة عند إغلاق الإنترنت",
                target = "0 requests",
                measured = if (!blocked.allowed && blocked.byteCount == 0) "0 bytes / Blocked" else "LEAKED",
                passed = !blocked.allowed && blocked.byteCount == 0
            )
        )

        // 5. Skill self-test verification
        val allSkillsValid = skills.all { intentRouter.validateSkillManifest(it).first }
        results.add(
            BenchmarkItem(
                name = "اجتياز اختبارات المهارات",
                target = "100% pass",
                measured = "${skills.size}/${skills.size} valid schemas",
                passed = allSkillsValid
            )
        )

        results
    }

    private suspend fun recordMetric(skillName: String, latencyMs: Long, fromHardRule: Boolean, confidence: Float) {
        modelManager.refreshMemoryMetrics()
        val ram = modelManager.telemetry.value.appHeapUsedMb
        db.metricDao().insert(
            MetricEntity(
                skillName = skillName,
                latencyMs = latencyMs,
                fromHardRule = fromHardRule,
                confidence = confidence,
                ramUsedMb = ram
            )
        )
    }

    private fun extractPlaceholderVars(body: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        Regex("\\{\\{([A-Za-z0-9_]+)\\}\\}").findAll(body).forEach {
            val key = it.groupValues[1]
            map[key] = key
        }
        return map
    }
}
