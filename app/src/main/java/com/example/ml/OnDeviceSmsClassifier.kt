package com.example.ml

import android.content.Context
import android.util.Log
import com.example.domain.MlModelMetadata
import kotlin.math.exp
import kotlin.math.sqrt

private const val TAG = "OnDeviceSmsClassifier"
private const val MODEL_ASSET_NAME = "scam_sms_model.json"

data class OnDeviceMlPrediction(
    val isScam: Boolean,
    val probability: Double,
    val topFeatures: List<String>
)

/**
 * On-device TF-IDF (unigram + bigram, L2-normalized) + Logistic Regression SMS scam classifier.
 * Executes exact learned weights exported by backend/models/train_scam_model.py completely offline.
 */
class OnDeviceSmsClassifier private constructor(
    private val vocabulary: Map<String, Int>,
    private val idf: DoubleArray,
    private val weights: DoubleArray,
    private val intercept: Double,
    private val threshold: Double,
    val metadata: MlModelMetadata
) {

    fun predict(sender: String, message: String): OnDeviceMlPrediction {
        val combinedText = "SENDER ${sender.trim()} ${message.trim()}"
        val tokens = tokenize(combinedText)

        val counts = HashMap<Int, Int>()
        val tokenByIndex = HashMap<Int, String>()
        for (tok in tokens) {
            val idx = vocabulary[tok] ?: continue
            counts[idx] = (counts[idx] ?: 0) + 1
            if (tok != "sender") {
                tokenByIndex[idx] = tok
            }
        }

        if (counts.isEmpty()) {
            val prob = sigmoid(intercept)
            return OnDeviceMlPrediction(
                isScam = prob >= threshold,
                probability = prob,
                topFeatures = emptyList()
            )
        }

        val tfidf = HashMap<Int, Double>(counts.size)
        var sumSq = 0.0
        for ((idx, count) in counts) {
            val v = count.toDouble() * idf[idx]
            tfidf[idx] = v
            sumSq += v * v
        }
        val norm = sqrt(sumSq).coerceAtLeast(1e-12)

        var z = intercept
        val positiveContributions = ArrayList<Pair<Double, String>>()
        for ((idx, rawVal) in tfidf) {
            val normalized = rawVal / norm
            val w = weights[idx]
            z += w * normalized
            val tokenName = tokenByIndex[idx]
            if (tokenName != null && w > 0.35) {
                positiveContributions.add(w to tokenName)
            }
        }

        val prob = sigmoid(z)
        val topFeatures = positiveContributions
            .sortedByDescending { it.first }
            .map { it.second }
            .distinct()
            .take(4)

        return OnDeviceMlPrediction(
            isScam = prob >= threshold,
            probability = prob,
            topFeatures = topFeatures
        )
    }

    companion object {
        private val TOKEN_REGEX = Regex("[a-z0-9]+(?:[._-][a-z0-9]+)?")

        fun tokenize(text: String): List<String> {
            val words = TOKEN_REGEX.findAll(text.lowercase()).map { it.value }.toList()
            if (words.size <= 1) return words
            val tokens = ArrayList<String>(words.size * 2 - 1)
            tokens.addAll(words)
            for (i in 0 until words.size - 1) {
                tokens.add("${words[i]} ${words[i + 1]}")
            }
            return tokens
        }

        private fun sigmoid(z: Double): Double {
            val clamped = z.coerceIn(-30.0, 30.0)
            return 1.0 / (1.0 + exp(-clamped))
        }

        fun fromAssets(context: Context): OnDeviceSmsClassifier? {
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

        fun fromJson(jsonText: String): OnDeviceSmsClassifier {
            val root = SimpleJsonReader(jsonText).parseObject()

            val vocabMap = root.mapVal("vocabulary")
            val vocab = HashMap<String, Int>(vocabMap.size)
            for ((k, v) in vocabMap) {
                vocab[k] = (v as? Number)?.toInt() ?: continue
            }

            val idfList = root.listVal("idf")
            val idf = DoubleArray(idfList.size) { i -> (idfList[i] as Number).toDouble() }

            val weightList = root.listVal("weights")
            val weights = DoubleArray(weightList.size) { i -> (weightList[i] as Number).toDouble() }

            val intercept = (root["intercept"] as? Number)?.toDouble() ?: 0.0
            val threshold = (root["threshold"] as? Number)?.toDouble() ?: 0.5

            val metricsMap = root["metrics"] as? Map<*, *>
            val metadata = MlModelMetadata(
                trainer = (metricsMap?.get("trainer") as? String) ?: "TF-IDF + LogisticRegression",
                datasetSize = (metricsMap?.get("dataset_size") as? Number)?.toInt() ?: 0,
                vocabularySize = vocab.size,
                precision = (metricsMap?.get("precision") as? Number)?.toDouble() ?: 0.0,
                recall = (metricsMap?.get("recall") as? Number)?.toDouble() ?: 0.0,
                f1Score = (metricsMap?.get("f1_score") as? Number)?.toDouble() ?: 0.0,
                accuracy = (metricsMap?.get("accuracy") as? Number)?.toDouble() ?: 0.0
            )

            return OnDeviceSmsClassifier(
                vocabulary = vocab,
                idf = idf,
                weights = weights,
                intercept = intercept,
                threshold = threshold,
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
