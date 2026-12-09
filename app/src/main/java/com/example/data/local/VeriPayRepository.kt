package com.example.data.local

import kotlinx.coroutines.flow.Flow

class VeriPayRepository(private val dao: VeriPayDao) {
    val bankAlerts: Flow<List<BankAlertEntity>> = dao.observeBankAlerts()
    val scamVpas: Flow<List<ScamVpaEntity>> = dao.observeScamVpas()
    val riskEvents: Flow<List<RiskEventEntity>> = dao.observeRiskEvents()

    suspend fun seedDemoDataIfEmpty() {
        val now = System.currentTimeMillis()
        if (dao.countBankAlerts() == 0) {
            dao.insertBankAlerts(
                listOf(
                    BankAlertEntity(
                        utrNumber = "412345678901",
                        amount = 500.0,
                        senderHeader = "VM-SBIUPI",
                        payerName = "Ramesh Kumar",
                        rawText = "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 from Ramesh Kumar -SBI",
                        receivedAt = now - 15 * 60_000L
                    ),
                    BankAlertEntity(
                        utrNumber = "412345678902",
                        amount = 240.0,
                        senderHeader = "AD-HDFCBK",
                        payerName = "Sunita Devi",
                        rawText = "INR 240.00 credited to A/c XX8821 via UPI Ref 412345678902 (Sunita Devi) -HDFC Bank",
                        receivedAt = now - 48 * 60_000L
                    ),
                    BankAlertEntity(
                        utrNumber = "412345678903",
                        amount = 1250.0,
                        senderHeader = "JD-ICICIB",
                        payerName = "Vikram Singh",
                        rawText = "Rs 1250.00 credited via UPI Ref No 412345678903 from Vikram Singh -ICICI Bank",
                        receivedAt = now - 2 * 3600_000L
                    ),
                    BankAlertEntity(
                        utrNumber = "412345678904",
                        amount = 85.0,
                        senderHeader = "AX-AXISBK",
                        payerName = "Ananya Verma",
                        rawText = "Rs. 85.00 received via UPI Ref 412345678904 in your Axis Bank a/c",
                        receivedAt = now - 4 * 3600_000L
                    ),
                    BankAlertEntity(
                        utrNumber = "412345678905",
                        amount = 750.0,
                        senderHeader = "VM-PYTMUP",
                        payerName = "Mohit Traders",
                        rawText = "Rs 750.00 credited via UPI Ref 412345678905 from Mohit Traders -Paytm Payments",
                        receivedAt = now - 6 * 3600_000L
                    )
                )
            )
        }

        if (dao.countScamVpas() == 0) {
            dao.insertScamVpas(
                listOf(
                    ScamVpaEntity("refund@okaxis", 142, "Fake Refund Collect", now - 3600_000L),
                    ScamVpaEntity("kycupdate@ybl", 118, "Fake Bank KYC", now - 7200_000L),
                    ScamVpaEntity("lotteryclaim@paytm", 95, "Lottery / Cashback Fraud", now - 10800_000L),
                    ScamVpaEntity("sbibankhelp@oksbi", 89, "Impersonated Customer Care", now - 14400_000L),
                    ScamVpaEntity("electricitybill@ybl", 76, "Power Disconnection Scam", now - 18000_000L),
                    ScamVpaEntity("cashbackwin@okicici", 64, "Fake Reward Collect", now - 21600_000L),
                    ScamVpaEntity("customercare99@okhdfcbank", 58, "Fake Helpline VPA", now - 25200_000L),
                    ScamVpaEntity("pmkisanclaim@upi", 51, "Fake Govt Subsidy", now - 28800_000L),
                    ScamVpaEntity("fastagrefund@axl", 47, "FASTag Refund Trap", now - 32400_000L),
                    ScamVpaEntity("airtelkyc@ibl", 39, "SIM Block KYC Scam", now - 36000_000L)
                )
            )
        }

        if (dao.countRiskEvents() == 0) {
            dao.insertRiskEvent(
                RiskEventEntity(
                    eventType = "VERIFIED_CREDIT",
                    riskScore = 0,
                    riskLevel = "LOW",
                    hindiWarning = "500 रुपये आपके खाते में आ गए हैं (UTR 412345678901)।",
                    englishWarning = "₹500 verified credit received from Ramesh Kumar (UTR 412345678901).",
                    latencyMs = 120L,
                    createdAt = now - 15 * 60_000L
                )
            )
        }
    }

    suspend fun getRecentBankAlertsOnce(): List<BankAlertEntity> = dao.getRecentBankAlertsOnce()

    suspend fun findBankAlertByUtr(utr: String): BankAlertEntity? = dao.findBankAlertByUtr(utr)

    suspend fun insertBankAlert(alert: BankAlertEntity): Long = dao.insertBankAlert(alert)

    suspend fun findScamVpa(vpa: String): ScamVpaEntity? {
        if (vpa.isBlank()) return null
        return dao.findScamVpa(vpa.trim())
    }

    suspend fun reportScamVpa(vpa: String, category: String = "User Reported Scam") {
        val normalized = vpa.trim().lowercase()
        if (normalized.isBlank()) return
        val existing = dao.findScamVpa(normalized)
        val updated = if (existing != null) {
            existing.copy(
                reportCount = existing.reportCount + 1,
                lastReported = System.currentTimeMillis()
            )
        } else {
            ScamVpaEntity(
                vpa = normalized,
                reportCount = 1,
                category = category,
                lastReported = System.currentTimeMillis()
            )
        }
        dao.upsertScamVpa(updated)
    }

    suspend fun logRiskEvent(
        eventType: String,
        riskScore: Int,
        riskLevel: String,
        hindiWarning: String,
        englishWarning: String,
        latencyMs: Long
    ) {
        dao.insertRiskEvent(
            RiskEventEntity(
                eventType = eventType,
                riskScore = riskScore,
                riskLevel = riskLevel,
                hindiWarning = hindiWarning,
                englishWarning = englishWarning,
                latencyMs = latencyMs,
                createdAt = System.currentTimeMillis()
            )
        )
    }
}
