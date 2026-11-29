package com.example.nq.core

import kotlin.math.sqrt

data class SummaryResult(
    val bullets: List<String>,
    val originalSentenceCount: Int,
    val originalWordCount: Int,
    val summaryWordCount: Int,
    val compressionPercent: Int
)

/**
 * Deterministic multilingual TextRank extractive summarizer (Arabic MSA, Darija, English).
 * Runs purely in code (< 500ms for 1000 words) per Spec Sections 5.5 and 15.
 */
class TextRankSummarizer(private val normalizer: ArabicNormalizer) {

    private val stopWords = setOf(
        // Arabic MSA + Darija common stopwords
        "في", "من", "الي", "علي", "عن", "مع", "هذا", "هذه", "ذلك", "تلك", "التي", "الذي",
        "الذين", "هو", "هي", "هم", "ان", "كان", "كانت", "يكون", "او", "و", "ثم", "بل",
        "لكن", "كما", "حيث", "قد", "لقد", "لا", "ما", "لم", "لن", "كل", "بعض", "بين",
        "عند", "منذ", "حتي", "نحو", "فقط", "ايضا", "جدا", "اكثر", "هنا", "هناك",
        "واش", "علاش", "كيفاش", "بزاف", "راه", "راهي", "راهو", "تاع", "ديال",
        // English stopwords
        "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with",
        "by", "from", "is", "are", "was", "were", "be", "been", "being", "have", "has",
        "had", "do", "does", "did", "will", "would", "could", "should", "that", "this",
        "these", "those", "it", "its", "as", "into", "about", "than", "then", "so"
    )

    fun summarize(text: String, maxSentences: Int = 3): SummaryResult {
        val cleaned = text.trim()
        val totalWords = cleaned.split(Regex("\\s+")).count { it.isNotBlank() }
        val sentences = splitSentences(cleaned)

        if (sentences.isEmpty()) {
            return SummaryResult(emptyList(), 0, totalWords, 0, 0)
        }
        if (sentences.size <= maxSentences) {
            val sumWords = sentences.sumOf { it.split(Regex("\\s+")).count { w -> w.isNotBlank() } }
            return SummaryResult(sentences, sentences.size, totalWords, sumWords, 0)
        }

        val tokenSets = sentences.map { sentence ->
            normalizer.normalize(sentence).tokens
                .filter { it.length > 1 && it !in stopWords }
                .toSet()
        }

        val n = sentences.size
        val weights = Array(n) { DoubleArray(n) }
        val rowSums = DoubleArray(n)

        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val sim = cosineOverlap(tokenSets[i], tokenSets[j])
                if (sim > 0.0) {
                    weights[i][j] = sim
                    weights[j][i] = sim
                    rowSums[i] += sim
                    rowSums[j] += sim
                }
            }
        }

        // PageRank / TextRank power iteration
        val damping = 0.85
        var scores = DoubleArray(n) { 1.0 / n }
        val nextScores = DoubleArray(n)
        repeat(15) {
            for (i in 0 until n) {
                var sum = 0.0
                for (j in 0 until n) {
                    if (i != j && rowSums[j] > 0.0) {
                        sum += (weights[j][i] / rowSums[j]) * scores[j]
                    }
                }
                // Slight positional prior for lead sentence
                val leadBoost = if (i == 0) 0.05 else 0.0
                nextScores[i] = (1.0 - damping) / n + damping * sum + leadBoost
            }
            System.arraycopy(nextScores, 0, scores, 0, n)
        }

        val topIndices = scores.indices
            .sortedByDescending { scores[it] }
            .take(maxSentences.coerceIn(1, n))
            .sorted() // preserve original narrative order

        val selected = topIndices.map { sentences[it].trim() }
        val sumWords = selected.sumOf { it.split(Regex("\\s+")).count { w -> w.isNotBlank() } }
        val compression = if (totalWords > 0) ((1.0 - sumWords.toDouble() / totalWords) * 100).toInt().coerceIn(0, 99) else 0

        return SummaryResult(
            bullets = selected,
            originalSentenceCount = sentences.size,
            originalWordCount = totalWords,
            summaryWordCount = sumWords,
            compressionPercent = compression
        )
    }

    private fun splitSentences(text: String): List<String> {
        return text
            .split(Regex("(?<=[.!?؟\\n])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.length >= 12 }
            .ifEmpty {
                text.split(Regex("[،,;]+")).map { it.trim() }.filter { it.isNotEmpty() }
            }
    }

    private fun cosineOverlap(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var intersection = 0
        for (tok in a) {
            if (tok in b) intersection++
        }
        if (intersection == 0) return 0.0
        return intersection.toDouble() / (sqrt(a.size.toDouble()) * sqrt(b.size.toDouble()))
    }
}
