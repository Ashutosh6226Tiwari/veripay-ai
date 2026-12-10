package com.example.network

import android.graphics.Bitmap
import com.example.domain.ServerHealthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class FastApiScreenshotResponse(
    val verified: Boolean,
    val extractedUtr: String?,
    val extractedAmount: Double?,
    val payerName: String?,
    val paymentApp: String?,
    val matchedBankSender: String?,
    val reasonEnglish: String,
    val reasonHindi: String,
    val engine: String
)

data class FastApiSmsResponse(
    val isScam: Boolean,
    val confidence: Double,
    val mlProbability: Double,
    val isDltValid: Boolean,
    val extractedUtr: String?,
    val extractedAmount: Double?,
    val flags: List<String>,
    val topFeatures: List<String>,
    val englishWarning: String,
    val hindiWarning: String,
    val engine: String
)

/**
 * Optional HTTP client connecting VeriPay-AI to the companion Python FastAPI server
 * (backend/main.py running PaddleOCR + scikit-learn TF-IDF LogisticRegression + SQLite).
 */
class FastApiSecurityClient {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val jpegMediaType = "image/jpeg".toMediaType()

    private fun normalizeBaseUrl(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    suspend fun checkHealth(baseUrl: String): ServerHealthState = withContext(Dispatchers.IO) {
        try {
            val url = "${normalizeBaseUrl(baseUrl)}/health"
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ServerHealthState.Unreachable("HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val paddleReady = json.optBoolean("paddle_ocr_ready", false)
                val metricsObj = json.optJSONObject("sms_model_metrics")
                val f1 = if (metricsObj != null && metricsObj.has("f1_score")) {
                    metricsObj.optDouble("f1_score")
                } else {
                    null
                }
                ServerHealthState.Connected(paddleOcrReady = paddleReady, modelF1 = f1)
            }
        } catch (e: Exception) {
            ServerHealthState.Unreachable(e.localizedMessage ?: "Connection failed")
        }
    }

    suspend fun verifyScreenshot(baseUrl: String, bitmap: Bitmap): FastApiScreenshotResponse =
        withContext(Dispatchers.IO) {
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, baos)
            val jpegBytes = baos.toByteArray()

            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    "upi_proof.jpg",
                    jpegBytes.toRequestBody(jpegMediaType)
                )
                .build()

            val req = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/v1/verify-screenshot")
                .post(multipartBody)
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("FastAPI OCR HTTP ${resp.code}: $bodyStr")
                }
                val json = JSONObject(bodyStr)
                FastApiScreenshotResponse(
                    verified = json.optBoolean("verified", false),
                    extractedUtr = json.optString("extracted_utr").ifBlank { null },
                    extractedAmount = if (json.isNull("extracted_amount")) null else json.optDouble("extracted_amount"),
                    payerName = json.optString("payer_name").ifBlank { null },
                    paymentApp = json.optString("payment_app").ifBlank { null },
                    matchedBankSender = json.optString("matched_bank_sender").ifBlank { null },
                    reasonEnglish = json.optString("english_warning", json.optString("reason")),
                    reasonHindi = json.optString("hindi_warning", json.optString("reason")),
                    engine = json.optString("engine", "FastAPI PaddleOCR")
                )
            }
        }

    suspend fun analyzeSms(baseUrl: String, sender: String, message: String): FastApiSmsResponse =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("sender", sender)
                put("message", message)
            }.toString()

            val req = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/v1/analyze-sms")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("FastAPI SMS HTTP ${resp.code}: $bodyStr")
                }
                val json = JSONObject(bodyStr)
                val flags = buildList {
                    val arr = json.optJSONArray("flags")
                    if (arr != null) {
                        for (i in 0 until arr.length()) add(arr.optString(i))
                    }
                }
                val features = buildList {
                    val arr = json.optJSONArray("top_features")
                    if (arr != null) {
                        for (i in 0 until arr.length()) add(arr.optString(i))
                    }
                }
                FastApiSmsResponse(
                    isScam = json.optBoolean("is_scam", false),
                    confidence = json.optDouble("confidence", 0.5),
                    mlProbability = json.optDouble("ml_probability", 0.5),
                    isDltValid = json.optBoolean("is_dlt_valid", false),
                    extractedUtr = json.optString("extracted_utr").ifBlank { null },
                    extractedAmount = if (json.isNull("extracted_amount")) null else json.optDouble("extracted_amount"),
                    flags = flags,
                    topFeatures = features,
                    englishWarning = json.optString("english_warning"),
                    hindiWarning = json.optString("hindi_warning"),
                    engine = json.optString("engine", "FastAPI scikit-learn")
                )
            }
        }

    suspend fun ingestAlertBestEffort(baseUrl: String, sender: String, text: String, payerName: String) {
        withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("sender", sender)
                    put("text", text)
                    put("payer_name", payerName)
                }.toString()
                val req = Request.Builder()
                    .url("${normalizeBaseUrl(baseUrl)}/api/v1/ingest-alert")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
                // Non-blocking sync to companion FastAPI server
            }
        }
    }
}
