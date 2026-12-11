package com.example.domain

import com.example.data.local.ScamVpaEntity
import kotlin.math.min

object SecurityParsers {
    // Indian TRAI DLT header format, e.g., VM-SBIUPI, AD-HDFCBK, JD-ICICIB
    private val DLT_HEADER_REGEX = Regex("^[A-Z]{2}-[A-Z0-9]{5,6}$")
    private val MOBILE_NUMBER_REGEX = Regex("^(\\+91|91|0)?[6-9]\\d{9}$")
    private val UTR_12_REGEX = Regex("(?<![\\d+])(\\d{12})(?!\\d)")
    private val UTR_GROUPED_REGEX = Regex("(?<![\\d+])(\\d{3,8}(?:[ \\t-]\\d{3,8}){1,3})(?!\\d)")
    private val AMOUNT_REGEX = Regex("(?:Rs\\.?|INR|₹)\\s*([0-9,]+(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE)
    private val SHORT_URL_REGEX = Regex(
        "(bit\\.ly|tinyurl\\.com|t\\.co|cutt\\.ly|rb\\.gy|shorturl|ngrok|http://|https://\\S*kyc|\\S*verify\\S*\\.\\w+)",
        RegexOption.IGNORE_CASE
    )
    private val BANK_BRAND_KEYWORDS = listOf(
        "sbi", "hdfc", "icici", "axis", "pnb", "kotak", "paytm", "phonepe", "gpay", "upi", "bank", "kyc"
    )
    private val URGENCY_SCAM_KEYWORDS = listOf(
        "kyc expired", "kyc pending", "account blocked", "account suspended",
        "electricity", "disconnected tonight", "lottery", "won prize", "claim refund",
        "click link", "update pan", "anydesk", "teamviewer", "upi pin"
    )

    fun isValidDltHeader(sender: String): Boolean {
        val cleaned = sender.trim().uppercase()
        return DLT_HEADER_REGEX.matches(cleaned)
    }

    fun isPersonalMobileNumber(sender: String): Boolean {
        val cleaned = sender.trim().replace(" ", "").replace("-", "")
        return MOBILE_NUMBER_REGEX.matches(cleaned)
    }

    fun extractUtr(text: String): String? {
        // 1. Direct contiguous 12-digit UTR (excluding +91 mobile numbers)
        val direct = UTR_12_REGEX.find(text)?.groupValues?.getOrNull(1)
        if (direct != null) return direct

        // 2. Flexible spaced or hyphenated 12-digit UTRs (e.g., "4123 4567 8901", "41234567 8901", "4123-4567-8901")
        for (match in UTR_GROUPED_REGEX.findAll(text)) {
            val raw = match.groupValues[1].trim()
            if (raw.startsWith("91 ") || raw.startsWith("91-")) continue
            val digitsOnly = raw.filter { it.isDigit() }
            if (digitsOnly.length == 12) return digitsOnly
        }
        return null
    }

    fun extractAmount(text: String): Double? {
        val raw = AMOUNT_REGEX.find(text)?.groupValues?.getOrNull(1)?.replace(",", "") ?: return null
        return raw.toDoubleOrNull()
    }

    fun isLikelyBankCreditNotification(sender: String, text: String): Boolean {
        val lower = text.lowercase()
        val creditSignal = lower.contains("credited") ||
            lower.contains("received") ||
            lower.contains("deposited") ||
            lower.contains("paid you")
        val hasAmount = extractAmount(text) != null
        val notCollectRequest = !lower.contains("collect request") &&
            !lower.contains("has requested") &&
            !lower.contains("approve") &&
            !lower.contains("debited")
        return creditSignal && hasAmount && notCollectRequest && !isPersonalMobileNumber(sender)
    }

    data class LocalSmsHeuristic(
        val isDltValid: Boolean,
        val extractedUtr: String?,
        val extractedAmount: Double?,
        val flags: List<String>,
        val heuristicScore: Double
    )

    fun evaluateSmsHeuristics(sender: String, message: String): LocalSmsHeuristic {
        val flags = mutableListOf<String>()
        var score = 0.05
        val lower = message.lowercase()
        val dltValid = isValidDltHeader(sender)
        val isMobile = isPersonalMobileNumber(sender)
        val mentionsBank = BANK_BRAND_KEYWORDS.any { lower.contains(it) }

        if (isMobile && mentionsBank) {
            flags.add("Personal 10-digit sender impersonating bank")
            score += 0.45
        } else if (sender.isNotBlank() && !dltValid && mentionsBank) {
            flags.add("Unverified non-DLT sender ID")
            score += 0.25
        }

        if (SHORT_URL_REGEX.containsMatchIn(message)) {
            flags.add("Suspicious / phishing URL detected")
            score += 0.35
        }

        val matchedUrgency = URGENCY_SCAM_KEYWORDS.filter { lower.contains(it) }
        if (matchedUrgency.isNotEmpty()) {
            flags.add("Urgency or KYC scare tactic (${matchedUrgency.first()})")
            score += 0.30
        }

        if (lower.contains("pin") || lower.contains("otp") || lower.contains("cvv")) {
            flags.add("Asks for sensitive PIN / OTP")
            score += 0.25
        }

        return LocalSmsHeuristic(
            isDltValid = dltValid,
            extractedUtr = extractUtr(message),
            extractedAmount = extractAmount(message),
            flags = flags,
            heuristicScore = score.coerceIn(0.0, 0.99)
        )
    }

    /**
     * Exact weighted Context Risk Engine per blueprint:
     * +45 active phone/VoIP call during UPI flow
     * +50 screen-sharing / remote-access app detected (AnyDesk/TeamViewer/RustDesk)
     * +35 UPI action == COLLECT_REQUEST
     * +40 payee VPA found in scam_vpas registry
     */
    fun computeContextRisk(
        isOnCall: Boolean,
        screenShareAppName: String?,
        upiAction: String,
        amount: Double,
        payeeVpa: String,
        matchedScamVpa: ScamVpaEntity?,
        latencyMs: Long
    ): ContextRiskResult {
        var score = 0
        val reasonsEn = mutableListOf<String>()
        val reasonsHi = mutableListOf<String>()

        if (isOnCall) {
            score += 45
            reasonsEn.add("Active phone or WhatsApp call during UPI action (+45)")
            reasonsHi.add("UPI भुगतान के दौरान सक्रिय फोन या व्हाट्सएप कॉल (+45)")
        }
        if (!screenShareAppName.isNullOrBlank()) {
            score += 50
            reasonsEn.add("Remote screen-sharing app detected: $screenShareAppName (+50)")
            reasonsHi.add("स्क्रीन-शेयरिंग ऐप मिला: $screenShareAppName (+50)")
        }
        if (upiAction.equals("COLLECT_REQUEST", ignoreCase = true)) {
            score += 35
            reasonsEn.add("Incoming UPI Collect Request asks for your PIN to debit money (+35)")
            reasonsHi.add("UPI कलेक्ट रिक्वेस्ट में पिन डालने से आपके खाते से पैसे कटेंगे (+35)")
        }
        if (matchedScamVpa != null) {
            score += 40
            reasonsEn.add("Fraudulent UPI ID flagged (${matchedScamVpa.reportCount} reports: ${matchedScamVpa.category}) (+40)")
            reasonsHi.add("संदिग्ध धोखाधड़ी UPI आईडी (${matchedScamVpa.reportCount} रिपोर्ट: ${matchedScamVpa.category}) (+40)")
        }

        val finalScore = min(score, 100)
        val level = when {
            finalScore >= 70 -> RiskLevel.CRITICAL
            finalScore >= 35 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        val (hindiWarning, englishWarning) = when (level) {
            RiskLevel.CRITICAL -> {
                val hi = if (isOnCall && !screenShareAppName.isNullOrBlank()) {
                    "खतरा! कॉल पर रहते हुए और $screenShareAppName चालू होने पर UPI पिन बिल्कुल मत डालें। पैसा पाने के लिए पिन नहीं लगता!"
                } else if (isOnCall) {
                    "खतरा! कॉल पर रहते हुए UPI पिन मत डालें। यह धोखाधड़ी हो सकती है!"
                } else {
                    "खतरा! यह UPI अनुरोध खतरनाक है। कृपया भुगतान रोकें और पिन न डालें।"
                }
                val en = if (isOnCall && !screenShareAppName.isNullOrBlank()) {
                    "CRITICAL DANGER! Do NOT enter your UPI PIN while on a call with $screenShareAppName active. You never need a PIN to receive money!"
                } else if (isOnCall) {
                    "CRITICAL DANGER! Never enter your UPI PIN while on a phone call. Hang up immediately!"
                } else {
                    "CRITICAL DANGER! High-risk UPI scam pattern detected. Stop immediately and do not enter your PIN."
                }
                hi to en
            }
            RiskLevel.MEDIUM -> {
                "सावधान! इस UPI लेनदेन में जोखिम के संकेत मिले हैं। पिन डालने से पहले जांच करें।" to
                    "Caution! Risk cues detected for this UPI flow. Double-check the recipient before proceeding."
            }
            RiskLevel.LOW -> {
                "सुरक्षित! अभी कोई सक्रिय कॉल, स्क्रीन-शेयरिंग या संदिग्ध UPI आईडी खतरा नहीं मिला।" to
                    "Safe! No active call trap, screen-sharing app, or blacklisted scam VPA detected."
            }
        }

        return ContextRiskResult(
            riskScore = finalScore,
            riskLevel = level,
            reasonsEnglish = reasonsEn,
            reasonsHindi = reasonsHi,
            englishWarning = englishWarning,
            hindiWarning = hindiWarning,
            payeeVpa = payeeVpa,
            amount = amount,
            latencyMs = latencyMs
        )
    }

    fun formatRupeesSpeechHindi(amount: Double): String {
        val whole = amount.toLong()
        return if (amount == whole.toDouble()) {
            "$whole रुपये आपके खाते में आ गए हैं।"
        } else {
            "${String.format("%.2f", amount)} रुपये आपके खाते में आ गए हैं।"
        }
    }

    fun formatRupeesSpeechEnglish(amount: Double): String {
        val whole = amount.toLong()
        return if (amount == whole.toDouble()) {
            "$whole rupees credited to your bank account."
        } else {
            "${String.format("%.2f", amount)} rupees credited to your bank account."
        }
    }
}
