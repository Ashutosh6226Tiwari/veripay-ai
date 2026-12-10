package com.example.ml

import android.content.Context
import android.util.Log
import com.example.domain.MlModelMetadata
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

private const val TAG = "SmishingClassifier"
private const val MODEL_ASSET_NAME = "smishing_model.json"

data class SmishingPrediction(
    val probability: Double,
    val isScam: Boolean,
    val threshold: Double,
    val topFeatures: List<String>
)

/**
 * On-device text-only TF-IDF (word 1-2 grams + char 3-5 grams, sublinear TF, independent L2 norm)
 * + balanced Logistic Regression smishing classifier.
 *
 * Loads learned weights exported offline by ml/train_smishing.py from assets/smishing_model.json.
 * Parity with Python inference is verified to <= 1e-4 across English, Hindi (Devanagari), and Hinglish.
 */
class SmishingClassifier private constructor(
    private val wordVocab: Map<String, Int>,
    private val wordIdf: DoubleArray,
    private val wordCoef: DoubleArray,
    private val charVocab: Map<String, Int>,
    private val charIdf: DoubleArray,
    private val charCoef: DoubleArray,
    private val intercept: Double,
    val threshold: Double,
    val escalationLow: Double,
    val escalationHigh: Double,
    val metadata: MlModelMetadata
) {

    fun predict(message: String): SmishingPrediction {
        val normText = normalizeText(message)
        if (normText.isEmpty()) {
            val prob = sigmoid(intercept)
            return SmishingPrediction(
                probability = prob,
                isScam = prob >= threshold,
                threshold = threshold,
                topFeatures = emptyList()
            )
        }

        val wordTokens = extractWordNgrams(normText)
        val charTokens = extractCharNgrams(normText, 3, 5)

        val wordResult = scoreTfidfBlock(
            tokens = wordTokens,
            vocab = wordVocab,
            idf = wordIdf,
            coef = wordCoef,
            collectReadableFeatures = true
        )
        val charResult = scoreTfidfBlock(
            tokens = charTokens,
            vocab = charVocab,
            idf = charIdf,
            coef = charCoef,
            collectReadableFeatures = wordResult.positiveContributions.isEmpty()
        )

        val z = intercept + wordResult.dotProduct + charResult.dotProduct
        val prob = sigmoid(z)

        val featureCandidates = if (wordResult.positiveContributions.isNotEmpty()) {
            wordResult.positiveContributions
        } else {
            charResult.positiveContributions
        }
        val topFeatures = featureCandidates
            .sortedByDescending { it.first }
            .map { it.second }
            .distinct()
            .take(5)

        return SmishingPrediction(
            probability = prob,
            isScam = prob >= threshold,
            threshold = threshold,
            topFeatures = topFeatures
        )
    }

    private data class BlockScore(
        val dotProduct: Double,
        val positiveContributions: List<Pair<Double, String>>
    )

    private fun scoreTfidfBlock(
        tokens: List<String>,
        vocab: Map<String, Int>,
        idf: DoubleArray,
        coef: DoubleArray,
        collectReadableFeatures: Boolean
    ): BlockScore {
        if (tokens.isEmpty() || vocab.isEmpty()) {
            return BlockScore(0.0, emptyList())
        }

        val counts = HashMap<Int, Int>()
        val tokenByIndex = if (collectReadableFeatures) HashMap<Int, String>() else null
        for (tok in tokens) {
            val idx = vocab[tok] ?: continue
            counts[idx] = (counts[idx] ?: 0) + 1
            if (tokenByIndex != null && !tokenByIndex.containsKey(idx)) {
                tokenByIndex[idx] = tok
            }
        }
        if (counts.isEmpty()) {
            return BlockScore(0.0, emptyList())
        }

        val weighted = HashMap<Int, Double>(counts.size)
        var sumSq = 0.0
        for ((idx, count) in counts) {
            val tf = 1.0 + ln(count.toDouble())
            val v = tf * idf[idx]
            weighted[idx] = v
            sumSq += v * v
        }
        if (sumSq <= 0.0) {
            return BlockScore(0.0, emptyList())
        }

        val norm = sqrt(sumSq)
        var dot = 0.0
        val positive = if (collectReadableFeatures) ArrayList<Pair<Double, String>>() else emptyList()
        for ((idx, rawVal) in weighted) {
            val normalized = rawVal / norm
            val contribution = coef[idx] * normalized
            dot += contribution
            if (collectReadableFeatures && contribution > 0.03) {
                val tok = tokenByIndex?.get(idx)
                if (tok != null && positive is ArrayList) {
                    positive.add(contribution to tok)
                }
            }
        }
        return BlockScore(dot, positive)
    }

    companion object {
        private val WS_REGEX = Regex("\\s+")
        private val WORD_TOKEN_REGEX = Regex("[a-z0-9\\u0900-\\u097f]+")

        fun normalizeText(text: String): String {
            return WS_REGEX.replace(text.trim().lowercase(Locale.ROOT), " ")
        }

        fun extractWordNgrams(normText: String): List<String> {
            val words = WORD_TOKEN_REGEX.findAll(normText).map { it.value }.toList()
            if (words.size <= 1) return words
            val out = ArrayList<String>(words.size * 2 - 1)
            out.addAll(words)
            for (i in 0 until words.size - 1) {
                out.add("${words[i]} ${words[i + 1]}")
            }
            return out
        }

        fun extractCharNgrams(normText: String, minN: Int = 3, maxN: Int = 5): List<String> {
            val len = normText.length
            val out = ArrayList<String>()
            for (n in minN..maxN) {
                if (len < n) continue
                for (i in 0..(len - n)) {
                    out.add(normText.substring(i, i + n))
                }
            }
            return out
        }

        private fun sigmoid(z: Double): Double {
            val clamped = z.coerceIn(-35.0, 35.0)
            return 1.0 / (1.0 + exp(-clamped))
        }

        fun fromAssets(context: Context): SmishingClassifier? {
            return try {
                val jsonText = context.assets.open(MODEL_ASSET_NAME)
                    .bufferedReader()
                    .use { it.readText() }
                fromJson(jsonText)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load $MODEL_ASSET_NAME from assets", e)
                null
            }
        }

        fun fromJson(jsonText: String): SmishingClassifier {
            val root = SimpleJsonReader(jsonText).parseObject()

            val wordVec = root.mapVal("word_vectorizer")
            val wordVocabRaw = wordVec.mapVal("vocabulary")
            val wordVocab = HashMap<String, Int>(wordVocabRaw.size)
            for ((k, v) in wordVocabRaw) {
                wordVocab[k] = (v as? Number)?.toInt() ?: continue
            }
            val wordIdfList = wordVec.listVal("idf")
            val wordIdf = DoubleArray(wordIdfList.size) { i -> (wordIdfList[i] as Number).toDouble() }

            val charVec = root.mapVal("char_vectorizer")
            val charVocabRaw = charVec.mapVal("vocabulary")
            val charVocab = HashMap<String, Int>(charVocabRaw.size)
            for ((k, v) in charVocabRaw) {
                charVocab[k] = (v as? Number)?.toInt() ?: continue
            }
            val charIdfList = charVec.listVal("idf")
            val charIdf = DoubleArray(charIdfList.size) { i -> (charIdfList[i] as Number).toDouble() }

            val wordCoefList = root.listVal("word_coefficients")
            val wordCoef = DoubleArray(wordCoefList.size) { i -> (wordCoefList[i] as Number).toDouble() }

            val charCoefList = root.listVal("char_coefficients")
            val charCoef = DoubleArray(charCoefList.size) { i -> (charCoefList[i] as Number).toDouble() }

            val intercept = (root["intercept"] as? Number)?.toDouble() ?: 0.0
            val threshold = (root["threshold"] as? Number)?.toDouble() ?: 0.50

            val bandMap = root["escalation_band"] as? Map<*, *>
            val escalationLow = (bandMap?.get("low") as? Number)?.toDouble() ?: 0.30
            val escalationHigh = (bandMap?.get("high") as? Number)?.toDouble() ?: 0.70

            val backend = (root["backend"] as? String) ?: "unknown"
            val provisional = (root["provisional"] as? Boolean) ?: false
            val datasetIsSynthetic = (root["dataset_is_synthetic"] as? Boolean) ?: true
            val syntheticDisclaimer = (root["synthetic_disclaimer"] as? String)
                ?: "Synthetic benchmark only; does not represent real-world accuracy."

            val metricsMap = root["metrics"] as? Map<*, *>
            val metadata = MlModelMetadata(
                trainer = "TF-IDF (Word 1-2 + Char 3-5) + LogReg",
                backend = backend,
                provisional = provisional,
                datasetIsSynthetic = datasetIsSynthetic,
                syntheticDisclaimer = syntheticDisclaimer,
                datasetSize = (metricsMap?.get("dataset_size") as? Number)?.toInt() ?: 0,
                vocabularySize = (metricsMap?.get("vocabulary_size") as? Number)?.toInt()
                    ?: (wordVocab.size + charVocab.size),
                precision = (metricsMap?.get("precision") as? Number)?.toDouble() ?: 0.0,
                recall = (metricsMap?.get("recall") as? Number)?.toDouble() ?: 0.0,
                f1Score = (metricsMap?.get("f1_scam") as? Number)?.toDouble() ?: 0.0,
                hardF1Score = (metricsMap?.get("hard_f1_scam") as? Number)?.toDouble() ?: 0.0,
                accuracy = (metricsMap?.get("accuracy") as? Number)?.toDouble() ?: 0.0,
                threshold = threshold,
                escalationLow = escalationLow,
                escalationHigh = escalationHigh
            )

            return SmishingClassifier(
                wordVocab = wordVocab,
                wordIdf = wordIdf,
                wordCoef = wordCoef,
                charVocab = charVocab,
                charIdf = charIdf,
                charCoef = charCoef,
                intercept = intercept,
                threshold = threshold,
                escalationLow = escalationLow,
                escalationHigh = escalationHigh,
                metadata = metadata
            )
        }

        @Suppress("UNCHECKED_CAST")
        private fun Map<String, Any?>.mapVal(key: String): Map<String, Any?> =
            (this[key] as? Map<String, Any?>) ?: emptyMap()

        private fun Map<String, Any?>.listVal(key: String): List<Any?> =
            (this[key] as? List<Any?>) ?: emptyList()
    }
}

private class SimpleJsonReader(private val input: String) {
    private var pos = 0

    fun parseObject(): Map<String, Any?> {
        skipWs()
        expect('{')
        val result = LinkedHashMap<String, Any?>()
        skipWs()
        if (peek() == '}') {
            pos++
            return result
        }
        while (true) {
            skipWs()
            val key = parseString()
            skipWs()
            expect(':')
            val value = parseValue()
            result[key] = value
            skipWs()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return result
                }
                else -> error("Unexpected char '${peek()}' at $pos")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        val result = ArrayList<Any?>()
        skipWs()
        if (peek() == ']') {
            pos++
            return result
        }
        while (true) {
            result.add(parseValue())
            skipWs()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return result
                }
                else -> error("Unexpected char '${peek()}' at $pos")
            }
        }
    }

    private fun parseValue(): Any? {
        skipWs()
        return when (peek()) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> { pos += 4; true }
            'f' -> { pos += 5; false }
            'n' -> { pos += 4; null }
            else -> parseNumber()
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            if (ch == '"') return sb.toString()
            if (ch == '\\' && pos < input.length) {
                when (val esc = input[pos++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        val hex = input.substring(pos, pos + 4)
                        sb.append(hex.toInt(16).toChar())
                        pos += 4
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(ch)
            }
        }
        error("Unterminated JSON string")
    }

    private fun parseNumber(): Double {
        val start = pos
        while (pos < input.length && input[pos] in "0123456789+-.eE") {
            pos++
        }
        return input.substring(start, pos).toDouble()
    }

    private fun skipWs() {
        while (pos < input.length && input[pos].isWhitespace()) pos++
    }

    private fun peek(): Char = input[pos]

    private fun expect(ch: Char) {
        if (pos >= input.length || input[pos] != ch) {
            error("Expected '$ch' at position $pos")
        }
        pos++
    }
}
