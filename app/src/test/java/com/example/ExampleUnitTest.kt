package com.example

import com.example.data.local.ScamVpaEntity
import com.example.domain.RiskLevel
import com.example.domain.SecurityParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
