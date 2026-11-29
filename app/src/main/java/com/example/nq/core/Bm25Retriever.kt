package com.example.nq.core

import com.example.data.local.ChunkEntity
import org.json.JSONObject
import kotlin.math.ln

data class ChunkCandidate(
    val chunkIndex: Int,
    val content: String,
    val normalizedContent: String,
    val wordCount: Int,
    val termFreqJson: String
)

data class RetrievalHit(
    val chunk: ChunkEntity,
    val score: Double,
    val matchedTerms: List<String>
)

/**
 * Local Arabic/English document chunker & BM25 retriever (Spec Section 7).
 * Splits documents into 300-500 word chunks with 50-word overlap respecting paragraph boundaries,
 * precomputes normalized term frequencies in SQLite, and ranks top 3-5 chunks.
 */
class Bm25Retriever(private val normalizer: ArabicNormalizer) {

    fun chunkDocument(
        rawText: String,
        targetChunkWords: Int = 350,
        overlapWords: Int = 50
    ): List<ChunkCandidate> {
        val paragraphs = rawText
            .split(Regex("\\n\\s*\\n|\\r\\n\\r\\n"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (paragraphs.isEmpty()) return emptyList()

        // Flatten into paragraph-aware word blocks while keeping paragraph boundaries when possible
        val chunks = mutableListOf<String>()
        val currentWords = mutableListOf<String>()

        for (para in paragraphs) {
            val pWords = para.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (currentWords.isNotEmpty() && currentWords.size + pWords.size > targetChunkWords + 120) {
                chunks.add(currentWords.joinToString(" "))
                val overlap = currentWords.takeLast(overlapWords.coerceAtMost(currentWords.size))
                currentWords.clear()
                currentWords.addAll(overlap)
            }
            if (pWords.size > targetChunkWords + 120) {
                // Split very large paragraph cleanly
                var idx = 0
                while (idx < pWords.size) {
                    val end = (idx + targetChunkWords).coerceAtMost(pWords.size)
                    currentWords.addAll(pWords.subList(idx, end))
                    if (currentWords.size >= targetChunkWords) {
                        chunks.add(currentWords.joinToString(" "))
                        val overlap = currentWords.takeLast(overlapWords.coerceAtMost(currentWords.size))
                        currentWords.clear()
                        currentWords.addAll(overlap)
                    }
                    idx = end
                }
            } else {
                currentWords.addAll(pWords)
                if (currentWords.size >= targetChunkWords) {
                    chunks.add(currentWords.joinToString(" "))
                    val overlap = currentWords.takeLast(overlapWords.coerceAtMost(currentWords.size))
                    currentWords.clear()
                    currentWords.addAll(overlap)
                }
            }
        }
        if (currentWords.isNotEmpty()) {
            chunks.add(currentWords.joinToString(" "))
        }

        return chunks.mapIndexed { index, chunkText ->
            val norm = normalizer.normalize(chunkText)
            val tf = HashMap<String, Int>()
            for (tok in norm.tokens) {
                if (tok.length > 1) {
                    tf[tok] = (tf[tok] ?: 0) + 1
                }
            }
            val tfJson = JSONObject().apply {
                tf.forEach { (k, v) -> put(k, v) }
            }.toString()

            ChunkCandidate(
                chunkIndex = index,
                content = chunkText,
                normalizedContent = norm.normalized,
                wordCount = norm.tokens.size,
                termFreqJson = tfJson
            )
        }
    }

    fun search(query: String, chunks: List<ChunkEntity>, topK: Int = 4): List<RetrievalHit> {
        if (chunks.isEmpty()) return emptyList()
        val normQuery = normalizer.normalize(query)
        val queryTokens = normQuery.tokens.filter { it.length > 1 }.distinct()
        if (queryTokens.isEmpty()) return emptyList()

        val n = chunks.size.toDouble()
        val avgLen = chunks.sumOf { it.wordCount }.toDouble().coerceAtLeast(1.0) / n

        // Parse stored term frequencies from SQLite
        val chunkTfs = chunks.map { chunk ->
            val map = HashMap<String, Int>()
            try {
                val obj = JSONObject(chunk.termFreqJson)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    map[key] = obj.optInt(key, 0)
                }
            } catch (_: Exception) {
                normalizer.normalize(chunk.content).tokens.forEach { t ->
                    map[t] = (map[t] ?: 0) + 1
                }
            }
            map
        }

        // Document frequency per query token
        val df = HashMap<String, Int>()
        for (q in queryTokens) {
            df[q] = chunkTfs.count { (it[q] ?: 0) > 0 }
        }

        val k1 = 1.5
        val b = 0.75

        val hits = mutableListOf<RetrievalHit>()
        for (i in chunks.indices) {
            val tfMap = chunkTfs[i]
            val docLen = chunks[i].wordCount.toDouble().coerceAtLeast(1.0)
            var score = 0.0
            val matched = mutableListOf<String>()

            for (q in queryTokens) {
                val tf = tfMap[q]?.toDouble() ?: 0.0
                if (tf > 0.0) {
                    matched.add(q)
                    val docFreq = df[q] ?: 0
                    val idf = ln(((n - docFreq + 0.5) / (docFreq + 0.5)) + 1.0)
                    val numer = tf * (k1 + 1.0)
                    val denom = tf + k1 * (1.0 - b + b * (docLen / avgLen))
                    score += idf * (numer / denom)
                }
            }

            if (score > 0.0) {
                hits.add(RetrievalHit(chunks[i], score, matched))
            }
        }

        return hits.sortedByDescending { it.score }.take(topK)
    }

    fun synthesizeAnswer(query: String, hits: List<RetrievalHit>, summarizer: TextRankSummarizer): String {
        if (hits.isEmpty()) {
            return "لم يتم العثور على مقاطع مطابقة في الملفات المخزنة لهذا السؤال. جرّب صياغة كلمات مفتاحية أدق أو رفع ملف نصي."
        }
        val combinedText = hits.joinToString("\n") { it.chunk.content }
        val summary = summarizer.summarize(combinedText, maxSentences = 3)
        val sb = StringBuilder()
        sb.appendLine("الإجابة المستخرجة من أقرب ${hits.size} مقاطع في الملفات:")
        summary.bullets.forEachIndexed { idx, s ->
            sb.appendLine("${idx + 1}. $s")
        }
        sb.appendLine()
        sb.appendLine("المراجع المسترجعة (BM25):")
        hits.forEach { hit ->
            val preview = hit.chunk.content.take(110).replace("\n", " ")
            sb.appendLine("• مقطع #${hit.chunk.chunkIndex + 1} (درجة ${"%.2f".format(hit.score)} | كلمات: ${hit.matchedTerms.joinToString(", ")}): \"$preview...\"")
        }
        return sb.toString().trim()
    }
}
