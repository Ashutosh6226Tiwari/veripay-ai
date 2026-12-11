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
        return parseRawText(rawText)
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

    fun close() {
        try {
            recognizer.close()
        } catch (_: Exception) {
        }
    }

    companion object {
        private val GARBLED_RUPEE_LINE_REGEX =
            Regex("(?m)^\\s*[₹?RFET¥€£]\\s*([0-9,]{1,7}(?:\\.\\d{1,2})?)\\s*$")
        private val STANDALONE_DECIMAL_AMOUNT_REGEX =
            Regex("(?m)^\\s*([0-9,]{1,7}\\.\\d{2})\\s*$")
        private val STANDALONE_INT_AMOUNT_REGEX =
            Regex("^\\s*([0-9,]{2,6})\\s*$")
        private val STATUS_BAR_HINT_REGEX =
            Regex("(?:\\b[45]g\\b|\\blte\\b|\\bvolte\\b|\\b(?:am|pm)\\b|\\b\\d{1,2}:\\d{2}\\b|%)", RegexOption.IGNORE_CASE)

        fun parseRawText(rawText: String): OnDeviceOcrExtraction {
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

        private fun extractFuzzyUtr(rawText: String): String? {
            // Handle common OCR confusions (O->0, I/l/|->1, S->5, B->8) in a 3-line window around UTR / Ref labels
            val lines = rawText.lines()
            for (i in lines.indices) {
                val lower = lines[i].lowercase()
                if (lower.contains("utr") || lower.contains("ref") || lower.contains("transaction") || lower.contains("txn")) {
                    val window = lines.subList(i, minOf(i + 3, lines.size)).joinToString(" ")
                    val normalized = normalizeDigitConfusions(window)
                    val found = SecurityParsers.extractUtr(normalized)
                    if (found != null) return found
                }
            }
            // Fallback across any line that is mostly digits/spaces/hyphens
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.length in 12..18 && trimmed.count { it.isDigit() } >= 9) {
                    val normalized = normalizeDigitConfusions(trimmed)
                    val found = SecurityParsers.extractUtr(normalized)
                    if (found != null) return found
                }
            }
            return null
        }

        private fun normalizeDigitConfusions(input: String): String =
            input
                .replace('O', '0')
                .replace('o', '0')
                .replace('I', '1')
                .replace('l', '1')
                .replace('|', '1')
                .replace('S', '5')
                .replace('B', '8')

        private fun extractStandaloneRupeeLine(rawText: String): Double? {
            // 1. Prefer lines with an explicit or OCR-garbled currency symbol (₹ often read as ?, F, E, R, T)
            GARBLED_RUPEE_LINE_REGEX.find(rawText)?.groupValues?.getOrNull(1)
                ?.replace(",", "")
                ?.toDoubleOrNull()
                ?.takeIf { it > 0.0 }
                ?.let { return it }

            // 2. Next prefer standalone lines with exact 2-decimal currency format (e.g. "500.00", "1,250.00")
            STANDALONE_DECIMAL_AMOUNT_REGEX.find(rawText)?.groupValues?.getOrNull(1)
                ?.replace(",", "")
                ?.toDoubleOrNull()
                ?.takeIf { it > 0.0 }
                ?.let { return it }

            // 3. Last resort: standalone integer line outside top phone status bar (avoiding battery "91" / "88")
            val nonBlankLines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            for ((index, line) in nonBlankLines.withIndex()) {
                if (STATUS_BAR_HINT_REGEX.containsMatchIn(line)) continue
                val match = STANDALONE_INT_AMOUNT_REGEX.find(line) ?: continue
                val parsed = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
                // Skip 2-digit battery percentages appearing in the top status bar area (first 3 lines)
                if (index < 3 && parsed <= 100.0) continue
                if (parsed > 0.0) return parsed
            }
            return null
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
            val match = Regex("(?:from|paid by|paid to|to)\\s*:?\\s*([A-Za-z][A-Za-z\\s]{2,28})", RegexOption.IGNORE_CASE)
                .find(rawText)
            return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }
    }
}
