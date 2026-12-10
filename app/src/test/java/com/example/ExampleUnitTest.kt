package com.example

import com.example.data.local.ScamVpaEntity
import com.example.domain.RiskLevel
import com.example.domain.SecurityParsers
import com.example.ml.OnDeviceSmsClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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
    fun `on-device TF-IDF logistic regression classifier detects phishing KYC SMS and passes genuine DLT alert`() {
        val modelFile = listOf(
            File("src/main/assets/scam_sms_model.json"),
            File("app/src/main/assets/scam_sms_model.json")
        ).firstOrNull { it.exists() }
            ?: error("Exported scam_sms_model.json asset not found")

        val classifier = OnDeviceSmsClassifier.fromJson(modelFile.readText())
        assertTrue(classifier.metadata.vocabularySize >= 100)
        assertTrue(classifier.metadata.f1Score >= 0.94)

        val phishing = classifier.predict(
            sender = "+919876543210",
            message = "Dear customer your SBI YONO KYC has expired today. Account will be blocked in 2 hours. Click bit.ly/sbi-kyc-verify immediately to update PAN."
        )
        assertTrue("Expected phishing SMS to be classified as scam (prob=${phishing.probability})", phishing.isScam)
        assertTrue("Expected phishing probability > 0.75 (was ${phishing.probability})", phishing.probability > 0.75)
        assertTrue("Expected top ML risk tokens to be populated", phishing.topFeatures.isNotEmpty())

        val genuine = classifier.predict(
            sender = "VM-SBIUPI",
            message = "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 on 12-03-26 -SBI"
        )
        assertFalse("Expected genuine SBI DLT credit alert to be safe (prob=${genuine.probability})", genuine.isScam)
        assertTrue("Expected safe probability < 0.30 (was ${genuine.probability})", genuine.probability < 0.30)
    }
}
