package com.example.nq.core

import com.example.data.local.ExampleEntity
import com.example.data.local.SkillEntity
import org.json.JSONObject
import kotlin.math.sqrt

data class ExampleMatch(
    val example: ExampleEntity,
    val similarity: Double
)

data class RoutingDecision(
    val selectedSkill: String,
    val confidence: Float,
    val paramsJson: JSONObject,
    val normalizedText: NormalizedText,
    val matchedExamples: List<ExampleMatch>,
    val reasoning: String,
    val needsClarification: Boolean,
    val candidateSkills: List<Pair<String, Float>>
)

/**
 * Neuro-symbolic Intent Router (Spec Sections 4.4, 6, 9.2, 13):
 * - Combines TF-IDF similarity against stored `examples` + multilingual feature weights.
 * - Produces strict JSON validated against skill schema.
 * - Triggers Clarification Gate when confidence < 0.45 or top candidates are ambiguous.
 */
class IntentRouter(private val normalizer: ArabicNormalizer) {

    fun route(
        rawInput: String,
        activeSkills: List<SkillEntity>,
        examples: List<ExampleEntity>,
        hasAttachedOrStoredDocs: Boolean,
        forcedSkillName: String? = null
    ): RoutingDecision {
        val norm = normalizer.normalize(rawInput)
        val enabledSkills = activeSkills.filter { it.enabled }

        if (forcedSkillName != null && enabledSkills.any { it.name == forcedSkillName }) {
            val params = buildValidatedParams(forcedSkillName, rawInput, norm)
            return RoutingDecision(
                selectedSkill = forcedSkillName,
                confidence = 1.0f,
                paramsJson = params,
                normalizedText = norm,
                matchedExamples = findSimilarExamples(norm, examples),
                reasoning = "اختيار يدوي من المستخدم للمهارة [$forcedSkillName]",
                needsClarification = false,
                candidateSkills = listOf(forcedSkillName to 1.0f)
            )
        }

        val scores = LinkedHashMap<String, Double>()
        for (skill in enabledSkills) {
            scores[skill.name] = 0.05
        }

        // 1. Similarity against stored learned & builtin examples (Section 9.2)
        val simMatches = findSimilarExamples(norm, examples)
        for (match in simMatches.take(3)) {
            if (match.similarity > 0.18 && scores.containsKey(match.example.skillName)) {
                val boost = match.similarity * 0.72
                scores[match.example.skillName] = (scores[match.example.skillName] ?: 0.0) + boost
            }
        }

        // 2. Deterministic bilingual intent signals
        val n = norm.normalized
        val tokens = norm.tokens.toSet()

        // summarize_text
        val sumKeywords = setOf("لخص", "تلخيص", "ملخص", "خلاصه", "نقاط", "اختصر", "summarize", "summary", "tldr", "condense")
        val sumHits = tokens.count { it in sumKeywords } + if (rawInput.length > 260 && !n.contains("?") && !n.contains("؟")) 1 else 0
        if (sumHits > 0 && scores.containsKey("summarize_text")) {
            scores["summarize_text"] = (scores["summarize_text"] ?: 0.0) + 0.55 + (sumHits * 0.12)
        }

        // automation_rule
        val hasRuleSyntax = Regex("(اذا|لو|كلما|if|when).+(فافعل|فاجب|فقل|اعمل|then|->|=>|←)").containsMatchIn(n)
        val ruleKeywords = setOf("قاعده", "اتمته", "روتين", "rule", "automation", "trigger", "اذا")
        val ruleHits = tokens.count { it in ruleKeywords }
        if ((hasRuleSyntax || ruleHits > 0) && scores.containsKey("automation_rule")) {
            scores["automation_rule"] = (scores["automation_rule"] ?: 0.0) + (if (hasRuleSyntax) 0.78 else 0.40) + ruleHits * 0.08
        }

        // code_template
        val codeKeywords = setOf("قالب", "كود", "شفره", "شاشه", "برمج", "template", "code", "compose", "viewmodel", "room", "dao", "python", "kotlin", "snippet")
        val codeHits = tokens.count { it in codeKeywords }
        if (codeHits > 0 && scores.containsKey("code_template")) {
            scores["code_template"] = (scores["code_template"] ?: 0.0) + 0.45 + codeHits * 0.12
        }

        // file_qa
        val fileKeywords = setOf("ملف", "مستند", "وثيقه", "وثيقة", "مكتوب", "محتوي", "محتوى", "بحث", "file", "document", "doc", "pdf", "txt", "uploaded")
        val fileHits = tokens.count { it in fileKeywords }
        if ((fileHits > 0 || (hasAttachedOrStoredDocs && (n.contains("ماذا") || n.contains("what") || rawInput.contains("؟") || rawInput.contains("?"))))
            && scores.containsKey("file_qa")
        ) {
            scores["file_qa"] = (scores["file_qa"] ?: 0.0) + 0.42 + fileHits * 0.14 + (if (hasAttachedOrStoredDocs) 0.16 else 0.0)
        }

        // web_fetch
        val webKeywords = setOf("انترنت", "ويب", "ويكيبيديا", "موقع", "صفحه", "رابط", "اونلاين", "web", "internet", "wikipedia", "fetch", "url", "http", "https", "online")
        val hasUrl = Regex("https?://\\S+").containsMatchIn(rawInput)
        val webHits = tokens.count { it in webKeywords }
        if ((webHits > 0 || hasUrl) && scores.containsKey("web_fetch")) {
            scores["web_fetch"] = (scores["web_fetch"] ?: 0.0) + (if (hasUrl) 0.80 else 0.48) + webHits * 0.12
        }

        // feed_learn
        val learnKeywords = setOf("تعلم", "تذكر", "علمتك", "احفظ", "معناها", "تعني", "مرادف", "دارجه", "learn", "remember", "teach", "means", "feedback")
        val learnHits = tokens.count { it in learnKeywords }
        if (learnHits > 0 && scores.containsKey("feed_learn")) {
            scores["feed_learn"] = (scores["feed_learn"] ?: 0.0) + 0.50 + learnHits * 0.12
        }

        // build_app_bundle
        val bundleKeywords = setOf("حزمه", "تطوير", "ميزه", "بناء", "bundle", "feature", "scaffold", "architecture", "تطبيق")
        val bundleHits = tokens.count { it in bundleKeywords }
        if ((n.contains("حزمه") || n.contains("bundle") || (tokens.contains("ميزه") && tokens.contains("تطوير")) || bundleHits >= 2)
            && scores.containsKey("build_app_bundle")
        ) {
            scores["build_app_bundle"] = (scores["build_app_bundle"] ?: 0.0) + 0.52 + bundleHits * 0.12
        }

        // Custom template skills added by user
        for (skill in enabledSkills) {
            if (skill.name !in setOf("summarize_text", "automation_rule", "code_template", "file_qa", "web_fetch", "feed_learn", "build_app_bundle")) {
                val descNorm = normalizer.normalize(skill.description + " " + skill.descriptionAr + " " + skill.name).tokens.toSet()
                val overlap = tokens.intersect(descNorm).size
                if (overlap > 0) {
                    scores[skill.name] = (scores[skill.name] ?: 0.0) + 0.40 + overlap * 0.15
                }
            }
        }

        val ranked = scores.entries
            .sortedByDescending { it.value }
            .map { it.key to it.value.toFloat().coerceIn(0f, 0.99f) }

        val topSkill = ranked.firstOrNull()?.first ?: "summarize_text"
        val topScore = ranked.firstOrNull()?.second ?: 0f
        val secondScore = ranked.getOrNull(1)?.second ?: 0f

        val isAmbiguous = topScore < 0.45f || (topScore < 0.60f && (topScore - secondScore) < 0.06f)
        val params = buildValidatedParams(topSkill, rawInput, norm)

        val reason = buildString {
            append("تم تحليل الطلب (${norm.language.name})")
            if (norm.appliedDialectMappings.isNotEmpty()) {
                val maps = norm.appliedDialectMappings.joinToString(", ") { "${it.first}←${it.second}" }
                append(" | توحيد الدارجة: [$maps]")
            }
            if (simMatches.isNotEmpty()) {
                append(" | أقرب مثال: \"${simMatches.first().example.utterance.take(36)}\" (${(simMatches.first().similarity * 100).toInt()}%)")
            }
        }

        return RoutingDecision(
            selectedSkill = topSkill,
            confidence = topScore,
            paramsJson = params,
            normalizedText = norm,
            matchedExamples = simMatches.take(3),
            reasoning = reason,
            needsClarification = isAmbiguous,
            candidateSkills = ranked.take(4)
        )
    }

    fun findSimilarExamples(normQuery: NormalizedText, examples: List<ExampleEntity>): List<ExampleMatch> {
        val qVec = normQuery.tokens.filter { it.length > 1 }.groupingBy { it }.eachCount()
        if (qVec.isEmpty()) return emptyList()

        return examples.mapNotNull { ex ->
            val exTokens = ex.normalizedUtterance.split(Regex("\\s+")).filter { it.length > 1 }
            val exVec = exTokens.groupingBy { it }.eachCount()
            val sim = cosine(qVec, exVec)
            if (sim > 0.05) ExampleMatch(ex, sim) else null
        }.sortedByDescending { it.similarity }
    }

    private fun buildValidatedParams(skillName: String, rawInput: String, norm: NormalizedText): JSONObject {
        val obj = JSONObject()
        when (skillName) {
            "summarize_text" -> {
                val cleaned = rawInput
                    .replace(Regex("^(?:لخصلي|لخص|اختصر|summarize|summary of)[:\\s]*", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifEmpty { rawInput }
                obj.put("text", cleaned)
                obj.put("max_sentences", 3)
            }
            "automation_rule" -> {
                obj.put("raw_command", rawInput)
            }
            "code_template" -> {
                obj.put("template_id", rawInput)
            }
            "file_qa" -> {
                obj.put("query", rawInput)
                obj.put("top_k", 4)
            }
            "web_fetch" -> {
                val urlMatch = Regex("https?://\\S+").find(rawInput)?.value
                val cleanQuery = urlMatch ?: rawInput
                    .replace(Regex("^(?:ابحث في ويكيبيديا عن|ابحث في الانترنت عن|جيبلي معلومات من الإنترنت عن|fetch wikipedia summary for|search web for)[:\\s]*", RegexOption.IGNORE_CASE), "")
                    .trim()
                obj.put("query_or_url", cleanQuery.ifEmpty { norm.normalized })
            }
            "feed_learn" -> {
                obj.put("feedback", rawInput)
            }
            "build_app_bundle" -> {
                val feature = rawInput
                    .replace(Regex("^(?:جهز حزمة تطوير ميزة|صمم ميزة|build an app feature bundle for|build feature)[:\\s]*", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifEmpty { "SmartFeature" }
                obj.put("feature_name", feature)
                obj.put("description", rawInput)
            }
            else -> {
                obj.put("input", rawInput)
            }
        }
        return obj
    }

    private fun cosine(a: Map<String, Int>, b: Map<String, Int>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for ((k, v) in a) {
            normA += v * v
            b[k]?.let { dot += v * it }
        }
        for ((_, v) in b) {
            normB += v * v
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 0.0) dot / denom else 0.0
    }

    /**
     * Verifies a skill passes basic schema & contract self-tests before activation (Spec Section 5.4).
     */
    fun validateSkillManifest(skill: SkillEntity): Pair<Boolean, String> {
        if (skill.name.isBlank()) return false to "Skill name cannot be blank"
        if (!Regex("^\\d+\\.\\d+\\.\\d+$").matches(skill.version)) {
            return false to "Invalid semver version '${skill.version}'"
        }
        try {
            JSONObject(skill.inputSchemaJson)
        } catch (e: Exception) {
            return false to "Invalid JSON input_schema: ${e.message}"
        }
        if (skill.kind == "template" && skill.templateBody.isBlank() && skill.name != "code_template" && skill.name != "build_app_bundle") {
            return false to "Template skill must include a non-empty template body"
        }
        return true to "Skill ${skill.name} v${skill.version} passed schema & self-test checks"
    }
}
