package com.example.nq.core

import android.util.LruCache
import com.example.data.local.DialectEntity

enum class DetectedLanguage {
    ARABIC_MSA,
    ARABIC_DARIJA,
    ENGLISH,
    MIXED
}

data class NormalizedText(
    val original: String,
    val normalized: String,
    val tokens: List<String>,
    val language: DetectedLanguage,
    val appliedDialectMappings: List<Pair<String, String>>
)

/**
 * Arabic & Algerian Darija text normalizer with a 500-entry LRU cache (Spec Section 8.1 & 8.4).
 * Display text is NEVER mutated; normalization is strictly used for matching, routing, and BM25.
 */
class ArabicNormalizer {
    private val cache = LruCache<String, NormalizedText>(500)

    @Volatile
    private var dialectMap: Map<String, String> = emptyMap()

    fun updateDialectMap(entries: List<DialectEntity>) {
        val next = LinkedHashMap<String, String>(entries.size)
        for (entry in entries) {
            if (entry.enabled) {
                next[normalizeBase(entry.darijaTerm)] = normalizeBase(entry.msaEquivalent)
            }
        }
        dialectMap = next
        cache.evictAll()
    }

    fun clearCache() {
        cache.evictAll()
    }

    fun cacheSize(): Int = cache.size()

    fun normalize(input: String): NormalizedText {
        cache.get(input)?.let { return it }

        val base = normalizeBase(input)
        val rawTokens = base.split(TOKEN_SPLIT_REGEX).filter { it.isNotBlank() }
        val appliedDialects = mutableListOf<Pair<String, String>>()
        val resolvedTokens = mutableListOf<String>()

        for (tok in rawTokens) {
            val mapped = dialectMap[tok]
            if (mapped != null) {
                appliedDialects.add(tok to mapped)
                resolvedTokens.addAll(mapped.split(' ').filter { it.isNotBlank() })
            } else {
                resolvedTokens.add(tok)
            }
        }

        val normalizedFull = resolvedTokens.joinToString(" ")
        val lang = detectLanguage(input, appliedDialects.isNotEmpty())
        val result = NormalizedText(
            original = input,
            normalized = normalizedFull,
            tokens = resolvedTokens,
            language = lang,
            appliedDialectMappings = appliedDialects
        )
        cache.put(input, result)
        return result
    }

    fun normalizeBase(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                // Remove Arabic Tashkeel & Tatweel
                in '\u064B'..'\u065F', '\u0670', '\u0640' -> Unit
                // Normalize Alef variants
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                // Normalize Teh Marbuta -> Heh for comparison only
                'ة' -> sb.append('ه')
                // Normalize Alef Maksura -> Yeh for comparison only
                'ى' -> sb.append('ي')
                // Normalize Arabic-Indic digits (٠-٩)
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                // Normalize Eastern Arabic-Indic digits (۰-۹)
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().replace(PUNCT_KEEP_SPACE_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
    }

    private fun detectLanguage(text: String, hasDarija: Boolean): DetectedLanguage {
        var arabicChars = 0
        var latinChars = 0
        for (ch in text) {
            when {
                ch in '\u0600'..'\u06FF' -> arabicChars++
                ch in 'a'..'z' || ch in 'A'..'Z' -> latinChars++
            }
        }
        return when {
            arabicChars > 0 && latinChars > arabicChars / 2 -> DetectedLanguage.MIXED
            hasDarija && arabicChars > 0 -> DetectedLanguage.ARABIC_DARIJA
            arabicChars > 0 -> DetectedLanguage.ARABIC_MSA
            else -> DetectedLanguage.ENGLISH
        }
    }

    companion object {
        private val TOKEN_SPLIT_REGEX = Regex("\\s+")
        private val PUNCT_KEEP_SPACE_REGEX = Regex("[\\p{Punct}،؛؟«»\"'`~]+")
        private val MULTI_SPACE_REGEX = Regex("\\s{2,}")
    }
}
