package com.example.ml

import android.graphics.Bitmap
import com.example.domain.SecurityParsers
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OnDeviceOcrExtraction(
    val extractedUtr: String?,
    val extractedAmount: Double?,
    val payerName: String?,
    val paymentApp: String?,
    val rawText: String
)

/**
 * Bundled on-device ML Kit Text Recognition OCR engine for offline UPI receipt parsing.
 * Extracts 12-digit UTRs, rupee amounts, and UPI app headers across GPay, PhonePe, Paytm, and BHIM.
 */
class OnDeviceOcrEngine {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractReceiptFields(bitmap: Bitmap): OnDeviceOcrExtraction {
        val rawText = recognizeText(bitmap)
        val utr = SecurityParsers.extractUtr(rawText) ?: extractFuzzyUtr(rawText)
        val amount = SecurityParsers.extractAmount(rawText) ?: extractStandaloneRupeeLine(rawText)
        val paymentApp = detectPaymentApp(rawText)
        val payerName = extractPayerName(rawText)

        return OnDeviceOcrExtraction(
            extractedUtr = utr,
            extractedAmount = amount,
            payerName = payerName,
            paymentApp = paymentApp,
            rawText = rawText
        )
    }

    private suspend fun recognizeText(bitmap: Bitmap): String =
        suspendCancellableCoroutine { cont ->
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    if (cont.isActive) {
                        cont.resume(visionText.text.orEmpty())
                    }
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) {
                        cont.resumeWithException(error)
                    }
                }
        }

    private fun extractFuzzyUtr(rawText: String): String? {
        // Handle common OCR confusions (O->0, I/l->1) on lines mentioning UTR / Ref / Transaction ID
        val lines = rawText.lines()
        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase()
            if (lower.contains("utr") || lower.contains("ref") || lower.contains("transaction")) {
                val window = buildString {
                    append(line)
                    if (i + 1 < lines.size) {
                        append(' ')
                        append(lines[i + 1])
                    }
                }
                val normalized = window
                    .replace('O', '0')
                    .replace('o', '0')
                    .replace('I', '1')
                    .replace('l', '1')
                val found = SecurityParsers.extractUtr(normalized)
                if (found != null) return found
            }
        }
        return null
    }

    private fun extractStandaloneRupeeLine(rawText: String): Double? {
        // ML Kit sometimes renders the ₹ symbol as '?' or '2' or drops it before a large centered amount
        val candidate = Regex("(?m)^\\s*[₹?R]?\\s*([0-9]{2,6}(?:\\.\\d{1,2})?)\\s*$")
            .find(rawText)
            ?.groupValues
            ?.getOrNull(1)
        return candidate?.toDoubleOrNull()
    }

    private fun detectPaymentApp(rawText: String): String? {
        val lower = rawText.lowercase()
        return when {
            lower.contains("phonepe") -> "PhonePe"
            lower.contains("google pay") || lower.contains("gpay") -> "GPay"
            lower.contains("paytm") -> "Paytm"
            lower.contains("bhim") -> "BHIM"
            lower.contains("upi") -> "UPI Receipt"
            else -> null
        }
    }

    private fun extractPayerName(rawText: String): String? {
        val match = Regex("(?:paid to|from|to)\\s+([A-Za-z][A-Za-z\\s]{2,28})", RegexOption.IGNORE_CASE)
            .find(rawText)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun close() {
        try {
            recognizer.close()
        } catch (_: Exception) {
        }
    }
}
