package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.AppLanguage
import com.example.domain.SecurityParsers
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "GeminiSecurityService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeminiScreenshotExtraction(
    val extractedUtr: String?,
    val extractedAmount: Double?,
    val payerName: String?,
    val paymentApp: String?,
    val tamperingFlags: List<String>,
    val rawExtractedText: String
)

data class GeminiSmsClassification(
    val isScam: Boolean,
    val confidence: Double,
    val flags: List<String>,
    val englishWarning: String,
    val hindiWarning: String
)

data class GeminiVoiceReply(
    val answerHindi: String,
    val answerEnglish: String
)

class GeminiSecurityService {

    private val screenshotSchema = Schema.obj(
        properties = mapOf(
            "extractedUtr" to Schema.string(
                description = "12-digit UPI Reference / UTR number with digits only, or empty string if not visible"
            ),
            "extractedAmount" to Schema.double(
                description = "Numeric rupee transaction amount (e.g. 500.0), or -1 if not visible"
            ),
            "payerName" to Schema.string(
                description = "Sender or merchant name shown on the receipt, or empty string"
            ),
            "paymentApp" to Schema.string(
                description = "Detected payment receipt layout (e.g. UPI Receipt, GPay, PhonePe, Paytm, BHIM)"
            ),
            "tamperingFlags" to Schema.array(
                items = Schema.string(),
                description = "Concrete visual forgery or editing artifacts ONLY (e.g. pasted or misaligned digits, inconsistent background patch behind amount/UTR, overlapping text). Return an empty array if clean; NEVER flag normal photos of another phone screen, clean/generic UPI layouts, or 'Today' timestamps."
            ),
            "rawExtractedText" to Schema.string(
                description = "Concise plain text transcription of key receipt fields"
            )
        )
    )

    private val smsSchema = Schema.obj(
        properties = mapOf(
            "isScam" to Schema.boolean(description = "True if the SMS is a phishing, smishing, or social engineering scam"),
            "confidence" to Schema.double(description = "Confidence score from 0.0 to 1.0"),
            "flags" to Schema.array(
                items = Schema.string(),
                description = "Short clear risk flags in English (max 4 items)"
            ),
            "englishWarning" to Schema.string(
                description = "Short, clear 1-2 sentence advice in simple English for an elderly user or shopkeeper"
            ),
            "hindiWarning" to Schema.string(
                description = "Short, clear 1-2 sentence advice in natural Devanagari Hindi suitable for Text-to-Speech"
            )
        )
    )

    private val voiceSchema = Schema.obj(
        properties = mapOf(
            "answerHindi" to Schema.string(
                description = "Short, warm, protective 1-2 sentence spoken response in simple Devanagari Hindi"
            ),
            "answerEnglish" to Schema.string(
                description = "Short, clear 1-2 sentence spoken response in simple English"
            )
        )
    )

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        instructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(instructionText) }
    )

    private val screenshotSystemPrompt =
        "You are VeriPay-AI, an Indian UPI payment screenshot OCR and fraud-cue analyst. " +
            "Accurately read 12-digit UTR / UPI Reference Numbers (strip spaces or hyphens so only 12 digits remain) and Rupee amounts. " +
            "Never invent a UTR number if none is clearly readable. " +
            "Only add entries to tamperingFlags for clear visual forgery/editing (such as altered or misaligned digits or patched background boxes); " +
            "never flag a photo of a phone screen, a clean generic UPI UI, or a relative 'Today' timestamp as tampering."

    private val smsSystemPrompt =
        "You are VeriPay-AI, an Indian banking SMS smishing & UPI scam detector protecting senior citizens and small shopkeepers. " +
            "Identify fake KYC expiry threats, electricity disconnection scams, lottery/refund collect traps, spoofed 10-digit personal mobile senders pretending to be banks, and suspicious links. " +
            "Respond with simple, reassuring, crystal-clear Hindi (Devanagari) and English spoken warnings."

    private val voiceSystemPrompt =
        "You are VeriPay-AI, a calm vernacular Hindi & English voice security shield for Indian shopkeepers and senior citizens. " +
            "Answer questions concisely (1-2 sentences) so Text-to-Speech sounds crisp and fast. " +
            "Remind users that receiving UPI money NEVER requires entering a UPI PIN or installing AnyDesk/TeamViewer. " +
            "Use the provided verified bank ledger facts accurately."

    private val primaryScreenshotModel by lazy {
        buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, screenshotSchema, screenshotSystemPrompt)
    }
    private val fallbackScreenshotModel by lazy {
        buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, screenshotSchema, screenshotSystemPrompt)
    }

    private val primarySmsModel by lazy {
        buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, smsSchema, smsSystemPrompt)
    }
    private val fallbackSmsModel by lazy {
        buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, smsSchema, smsSystemPrompt)
    }

    private val primaryVoiceModel by lazy {
        buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, voiceSchema, voiceSystemPrompt)
    }
    private val fallbackVoiceModel by lazy {
        buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, voiceSchema, voiceSystemPrompt)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun downscaleForVision(source: Bitmap, maxDim: Int = 1280): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxDim) return source
        val scale = maxDim.toFloat() / largest.toFloat()
        val width = (source.width * scale).roundToInt().coerceAtLeast(1)
        val height = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    suspend fun analyzePaymentScreenshot(bitmap: Bitmap): GeminiScreenshotExtraction {
        val scaled = downscaleForVision(bitmap)
        val inputContent = content {
            image(scaled)
            text(
                "Extract the 12-digit UPI Reference / UTR number (digits only), rupee amount, payer or payee name, " +
                    "and payment app style from this UPI payment proof. Only report tamperingFlags if you see concrete pixel/font editing artifacts."
            )
        }

        val jsonText = runWithFallback(primaryScreenshotModel, fallbackScreenshotModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonText)
        val rawText = json.optString("rawExtractedText", "")
        val rawUtr = json.optString("extractedUtr", "").filter { it.isDigit() }
        val finalUtr = when {
            rawUtr.length == 12 -> rawUtr
            else -> SecurityParsers.extractUtr(rawText) ?: rawUtr.ifBlank { null }
        }
        val rawAmount = json.optDouble("extractedAmount", -1.0)
        val finalAmount = when {
            rawAmount > 0.0 -> rawAmount
            else -> SecurityParsers.extractAmount(rawText)
        }
        val payer = json.optString("payerName", "").trim().ifBlank { null }
        val app = json.optString("paymentApp", "").trim().ifBlank { null }
        val flagsArray = json.optJSONArray("tamperingFlags")
        val flags = buildList {
            if (flagsArray != null) {
                for (i in 0 until flagsArray.length()) {
                    val item = flagsArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }

        return GeminiScreenshotExtraction(
            extractedUtr = finalUtr,
            extractedAmount = finalAmount,
            payerName = payer,
            paymentApp = app,
            tamperingFlags = flags,
            rawExtractedText = rawText
        )
    }

    suspend fun analyzeSms(
        sender: String,
        message: String,
        localFlags: List<String>
    ): GeminiSmsClassification {
        val prompt = buildString {
            appendLine("Analyze this Indian SMS message for UPI / banking scam risk:")
            appendLine("Sender ID: ${sender.ifBlank { "Unknown" }}")
            appendLine("Message: $message")
            if (localFlags.isNotEmpty()) {
                appendLine("On-device DLT/Rule signals: ${localFlags.joinToString("; ")}")
            }
        }

        val jsonText = runWithFallback(primarySmsModel, fallbackSmsModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonText)
        val flagsArray = json.optJSONArray("flags")
        val aiFlags = buildList {
            if (flagsArray != null) {
                for (i in 0 until flagsArray.length()) {
                    val item = flagsArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }

        return GeminiSmsClassification(
            isScam = json.optBoolean("isScam", false),
            confidence = json.optDouble("confidence", 0.5).coerceIn(0.0, 1.0),
            flags = (localFlags + aiFlags).distinct(),
            englishWarning = json.optString("englishWarning", "").ifBlank {
                "Please verify this message directly in your official bank app."
            },
            hindiWarning = json.optString("hindiWarning", "").ifBlank {
                "कृपया इस संदेश की पुष्टि अपने आधिकारिक बैंक ऐप में करें।"
            }
        )
    }

    suspend fun answerVoiceQuery(
        query: String,
        recentLedgerSummary: String,
        deviceContextSummary: String,
        preferredLanguage: AppLanguage
    ): GeminiVoiceReply {
        val prompt = buildString {
            appendLine("User voice question: $query")
            appendLine("Preferred spoken language: ${preferredLanguage.name}")
            appendLine("Recent verified bank credits in user's local ledger:")
            appendLine(recentLedgerSummary)
            appendLine("Current live device security context:")
            appendLine(deviceContextSummary)
            appendLine("Give a concise, direct, trustworthy answer in both Devanagari Hindi and simple English.")
        }

        val jsonText = runWithFallback(primaryVoiceModel, fallbackVoiceModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonText)
        return GeminiVoiceReply(
            answerHindi = json.optString("answerHindi", "").ifBlank {
                "सुरक्षा शील्ड सक्रिय है। कृपया बिना सत्यापन के पिन न डालें।"
            },
            answerEnglish = json.optString("answerEnglish", "").ifBlank {
                "VeriPay-AI shield is active. Never enter your UPI PIN to receive money."
            }
        )
    }
}
