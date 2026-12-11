package com.example

import com.example.data.local.ScamVpaEntity
import com.example.domain.RiskLevel
import com.example.domain.SecurityParsers
import com.example.ml.OnDeviceOcrEngine
import com.example.ml.SmishingClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class ExampleUnitTest {

    @Test
    fun `validates Indian DLT headers and flags 10-digit spoof numbers`() {
        assertTrue(SecurityParsers.isValidDltHeader("VM-SBIUPI"))
        assertTrue(SecurityParsers.isValidDltHeader("AD-HDFCBK"))
        assertFalse(SecurityParsers.isValidDltHeader("+919876543210"))
        assertTrue(SecurityParsers.isPersonalMobileNumber("+919876543210"))
    }

    @Test
    fun `extracts 12-digit UTR and rupee amount from UPI alert`() {
        val sms = "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 -SBI"
        assertEquals("412345678901", SecurityParsers.extractUtr(sms))
        assertEquals(500.0, SecurityParsers.extractAmount(sms) ?: 0.0, 0.01)
    }

    @Test
    fun `extracts flexible spaced or hyphenated 12-digit UTRs without matching +91 mobile numbers`() {
        assertEquals("412345678901", SecurityParsers.extractUtr("UPI Reference Number:\n4123 4567 8901"))
        assertEquals("412345678901", SecurityParsers.extractUtr("UTR: 41234567 8901"))
        assertEquals("412345678901", SecurityParsers.extractUtr("Ref: 4123-4567-8901"))
        assertNull(SecurityParsers.extractUtr("Call support at +91 9876543210 immediately"))
    }

    @Test
    fun `OnDeviceOcrEngine parses genuine receipt with status bar battery 91 and garbled rupee symbol`() {
        val rawOcr = """
            11:30 AM
            4G
            91
            Payment Completed
            ?500.00
            Paid to: Local Kirana Merchant
            From: Ramesh Kumar
            UPI Reference Number:
            4123 4567 8901
            Bank: SBI UPI
            Time: Today, 11:30 AM
        """.trimIndent()

        val parsed = OnDeviceOcrEngine.parseRawText(rawOcr)
        assertEquals("412345678901", parsed.extractedUtr)
        assertEquals(500.0, parsed.extractedAmount ?: 0.0, 0.01)
        assertEquals("UPI Receipt", parsed.paymentApp)
    }

    @Test
    fun `OnDeviceOcrEngine preserves doctored amount for mismatch detection`() {
        val doctoredOcr = """
            Payment Successful
            ₹5000.00
            UPI Ref No: 412345678901
        """.trimIndent()

        val parsed = OnDeviceOcrEngine.parseRawText(doctoredOcr)
        assertEquals("412345678901", parsed.extractedUtr)
        assertEquals(5000.0, parsed.extractedAmount ?: 0.0, 0.01)
    }

    @Test
    fun `computes critical context risk score for active call plus AnyDesk plus collect scam`() {
        val result = SecurityParsers.computeContextRisk(
            isOnCall = true,
            screenShareAppName = "AnyDesk",
            upiAction = "COLLECT_REQUEST",
            amount = 4999.0,
            payeeVpa = "refund@okaxis",
            matchedScamVpa = ScamVpaEntity("refund@okaxis", 142, "Fake Refund Collect"),
            latencyMs = 12L
        )
        assertEquals(100, result.riskScore)
        assertEquals(RiskLevel.CRITICAL, result.riskLevel)
        assertEquals(4, result.reasonsEnglish.size)
    }

    @Test
    fun `SmishingClassifier matches Python probabilities within 1e-4 across 20 multilingual test samples`() {
        val modelFile = listOf(
            File("src/main/assets/smishing_model.json"),
            File("app/src/main/assets/smishing_model.json")
        ).firstOrNull { it.exists() }
            ?: error("Exported smishing_model.json asset not found")

        val parityFile = listOf(
            File("../ml/outputs/parity_samples.json"),
            File("ml/outputs/parity_samples.json")
        ).firstOrNull { it.exists() }
            ?: error("Exported ml/outputs/parity_samples.json not found")

        val classifier = SmishingClassifier.fromJson(modelFile.readText(Charsets.UTF_8))
        assertTrue("Expected vocabulary > 500", classifier.metadata.vocabularySize > 500)
        assertTrue("Expected synthetic flag to be true", classifier.metadata.datasetIsSynthetic)
        assertTrue(
            "Expected tuned threshold (${classifier.threshold}) inside escalation band [${classifier.escalationLow}, ${classifier.escalationHigh}]",
            classifier.threshold in classifier.escalationLow..classifier.escalationHigh
        )

        val root = TestJsonParser(parityFile.readText(Charsets.UTF_8)).parseObject()
        @Suppress("UNCHECKED_CAST")
        val samples = (root["samples"] as? List<Map<String, Any?>>)
            ?: error("Missing samples list in parity_samples.json")

        assertEquals("Parity suite must contain exactly 20 samples", 20, samples.size)

        var hiCount = 0
        var hinglishCount = 0
        var maxDiff = 0.0

        for (sample in samples) {
            val id = sample["id"] as String
            val text = sample["text"] as String
            val lang = sample["language"] as String
            val pythonProb = (sample["python_probability"] as Number).toDouble()

            if (lang == "hi") hiCount++
            if (lang == "hinglish") hinglishCount++

            val kotlinPred = classifier.predict(text)
            val diff = abs(kotlinPred.probability - pythonProb)
            if (diff > maxDiff) maxDiff = diff

            assertTrue(
                "Parity failure on $id ($lang): Kotlin=${kotlinPred.probability}, Python=$pythonProb, diff=$diff (> 1e-4)",
                diff <= 1e-4
            )
        }

        assertTrue("Parity suite must include >= 5 Devanagari (hi) messages (got $hiCount)", hiCount >= 5)
        assertTrue("Parity suite must include >= 5 Hinglish messages (got $hinglishCount)", hinglishCount >= 5)
        assertTrue("Expected max |Kotlin - Python| <= 1e-4 (was $maxDiff)", maxDiff <= 1e-4)
    }

    @Test
    fun `SmishingClassifier separates obvious phishing KYC SMS from genuine bank UPI credit alert`() {
        val modelFile = listOf(
            File("src/main/assets/smishing_model.json"),
            File("app/src/main/assets/smishing_model.json")
        ).firstOrNull { it.exists() }
            ?: error("Exported smishing_model.json asset not found")

        val classifier = SmishingClassifier.fromJson(modelFile.readText(Charsets.UTF_8))

        val phishing = classifier.predict(
            "Dear customer your SBI YONO KYC has expired today. Your account will be blocked in 2 hours. Click bit.ly/sbi-kyc-verify immediately to update PAN."
        )
        assertTrue("Expected phishing SMS to be classified as scam (prob=${phishing.probability})", phishing.isScam)
        assertTrue("Expected top ML risk tokens to be populated", phishing.topFeatures.isNotEmpty())

        val genuine = classifier.predict(
            "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 on 12-03-26 -SBI"
        )
        assertFalse("Expected genuine SBI credit alert to be safe (prob=${genuine.probability})", genuine.isScam)
    }
}

private class TestJsonParser(private val input: String) {
    private var pos = 0

    fun parseObject(): Map<String, Any?> {
        skipWs()
        expect('{')
        val out = LinkedHashMap<String, Any?>()
        skipWs()
        if (peek() == '}') {
            pos++
            return out
        }
        while (true) {
            skipWs()
            val key = parseString()
            skipWs()
            expect(':')
            out[key] = parseValue()
            skipWs()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return out
                }
                else -> error("Unexpected char '${peek()}' at $pos")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        val out = ArrayList<Any?>()
        skipWs()
        if (peek() == ']') {
            pos++
            return out
        }
        while (true) {
            out.add(parseValue())
            skipWs()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return out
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
        error("Unterminated string")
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
        if (pos >= input.length || input[pos] != ch) error("Expected '$ch' at $pos")
        pos++
    }
}
