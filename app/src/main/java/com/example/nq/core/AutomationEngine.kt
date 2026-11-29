package com.example.nq.core

import com.example.data.local.RuleEntity

data class HardRuleMatch(
    val rule: RuleEntity,
    val output: String
)

data class ParsedRuleProposal(
    val name: String,
    val triggerPattern: String,
    val normalizedTrigger: String,
    val actionType: String,
    val actionPayload: String,
    val conflictWith: RuleEntity?
)

/**
 * Deterministic IF -> THEN (إذا ← فعل) automation engine (Spec Section 6 step 2 & Section 5.5).
 * Executes BEFORE the Intent Router in < 20ms.
 */
class AutomationEngine(private val normalizer: ArabicNormalizer) {

    fun matchActiveRule(normalizedInput: String, activeRules: List<RuleEntity>): HardRuleMatch? {
        for (rule in activeRules) {
            if (!rule.enabled) continue
            val trig = rule.normalizedTrigger.trim()
            if (trig.isEmpty()) continue
            if (normalizedInput == trig || normalizedInput.startsWith("$trig ") || normalizedInput.contains(trig)) {
                val response = when (rule.actionType) {
                    "RESPOND" -> rule.actionPayload
                    "CHAIN_SKILL" -> "تنفيذ آلي للمهارة [${rule.actionPayload}] بناءً على القاعدة: ${rule.name}"
                    else -> rule.actionPayload
                }
                return HardRuleMatch(rule, response)
            }
        }
        return null
    }

    fun parseRuleProposal(rawCommand: String, existingRules: List<RuleEntity>): ParsedRuleProposal? {
        val trimmed = rawCommand.trim()

        // Arabic patterns: إذا <trigger> فافعل/فأجب/فقل/اعمل/أظهر <action>
        val arRegex = Regex(
            "(?:اذا|إذا|لو|كلما)\\s+(.+?)\\s+(?:فافعل|فأجب|فقل|فاعرض|فنفذ|اعمل|اظهر|اطبع|رد ب|then|->|=>|←)\\s+(.+)",
            RegexOption.IGNORE_CASE
        )
        // English pattern: if <trigger> then <action>
        val enRegex = Regex(
            "(?:if|when)\\s+(.+?)\\s+(?:then|->|=>)\\s+(.+)",
            RegexOption.IGNORE_CASE
        )

        val match = arRegex.find(trimmed) ?: enRegex.find(trimmed) ?: return null
        val trigger = match.groupValues[1]
            .replace(Regex("^(?:كتبت|قلت|أرسلت|I say|I type)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .trim('"', '\'', '«', '»')
        val action = match.groupValues[2].trim().trim('"', '\'', '«', '»')
        if (trigger.isBlank() || action.isBlank()) return null

        val normTrigger = normalizer.normalize(trigger).normalized
        val conflict = existingRules.firstOrNull {
            it.enabled && (it.normalizedTrigger == normTrigger ||
                it.normalizedTrigger.contains(normTrigger) ||
                normTrigger.contains(it.normalizedTrigger))
        }

        val actionType = when {
            action.startsWith("skill:", ignoreCase = true) -> "CHAIN_SKILL"
            else -> "RESPOND"
        }

        return ParsedRuleProposal(
            name = "قاعدة: ${trigger.take(28)}",
            triggerPattern = trigger,
            normalizedTrigger = normTrigger,
            actionType = actionType,
            actionPayload = action.removePrefix("skill:").trim(),
            conflictWith = conflict
        )
    }
}
