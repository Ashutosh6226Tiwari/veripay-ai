package com.example.domain

enum class AppLanguage {
    HINDI,
    ENGLISH
}

enum class ShieldMode {
    MERCHANT,
    ELDERLY
}

enum class AnalysisEngineMode {
    HYBRID_ML_GEMINI,
    LOCAL_ML_ONLY,
    FASTAPI_SERVER
}

enum class MainDestination {
    HOME,
    VERIFY_SCREENSHOT,
    CHECK_SMS,
    RISK_SHIELD,
    VIVA_DEMO
}

enum class RiskLevel {
    LOW,
    MEDIUM,
    CRITICAL
}

enum class SmsVerdictLevel {
    SAFE,
    POSSIBLE_SCAM,
    SCAM
}

data class MlModelMetadata(
    val trainer: String = "TF-IDF (Word 1-2 + Char 3-5) + LogReg",
    val backend: String = "unknown",
    val provisional: Boolean = false,
    val datasetIsSynthetic: Boolean = true,
    val syntheticDisclaimer: String = "Synthetic benchmark only; does not represent real-world accuracy.",
    val datasetSize: Int = 0,
    val vocabularySize: Int = 0,
    val precision: Double = 0.0,
    val recall: Double = 0.0,
    val f1Score: Double = 0.0,
    val hardF1Score: Double = 0.0,
    val accuracy: Double = 0.0,
    val threshold: Double = 0.50,
    val escalationLow: Double = 0.30,
    val escalationHigh: Double = 0.70
)

sealed interface ServerHealthState {
    data object Idle : ServerHealthState
    data object Checking : ServerHealthState
    data class Connected(val paddleOcrReady: Boolean, val modelF1: Double?) : ServerHealthState
    data class Unreachable(val reason: String) : ServerHealthState
}

data class DeviceContextSnapshot(
    val isNotificationAccessGranted: Boolean = false,
    val isPhoneStatePermissionGranted: Boolean = false,
    val isOnCellularCall: Boolean = false,
    val isOnVoipCall: Boolean = false,
    val detectedRemoteApps: List<DetectedRemoteApp> = emptyList(),
    val lastCheckedAt: Long = System.currentTimeMillis()
) {
    val isOnAnyCall: Boolean get() = isOnCellularCall || isOnVoipCall
    val primaryRemoteApp: DetectedRemoteApp? get() = detectedRemoteApps.firstOrNull()
}

data class DetectedRemoteApp(
    val packageName: String,
    val displayName: String
)

sealed interface ScreenshotUiState {
    data object Idle : ScreenshotUiState
    data class Analyzing(val label: String) : ScreenshotUiState
    data class Result(
        val verified: Boolean,
        val extractedUtr: String?,
        val extractedAmount: Double?,
        val payerName: String?,
        val paymentApp: String?,
        val matchedBankSender: String?,
        val reasonEnglish: String,
        val reasonHindi: String,
        val tamperingFlags: List<String>,
        val latencyMs: Long,
        val usedGemini: Boolean,
        val engineLabel: String = "ML Kit OCR + Room"
    ) : ScreenshotUiState
    data class Error(val message: String, val latencyMs: Long) : ScreenshotUiState
}

sealed interface SmsUiState {
    data object Idle : SmsUiState
    data object Analyzing : SmsUiState
    data class Result(
        val isScam: Boolean,
        val verdictLevel: SmsVerdictLevel = if (isScam) SmsVerdictLevel.SCAM else SmsVerdictLevel.SAFE,
        val confidence: Double,
        val senderId: String,
        val isDltValid: Boolean,
        val extractedUtr: String?,
        val extractedAmount: Double?,
        val flags: List<String>,
        val englishWarning: String,
        val hindiWarning: String,
        val latencyMs: Long,
        val usedGemini: Boolean,
        val mlProbability: Double? = null,
        val topFeatures: List<String> = emptyList(),
        val engineLabel: String = "On-device check",
        val verdictSource: String = "On-device check",
        val isFetchingSecondOpinion: Boolean = false,
        val disagreementNoteEnglish: String? = null,
        val disagreementNoteHindi: String? = null,
        val escalationReason: String? = null
    ) : SmsUiState
    data class Error(val message: String, val latencyMs: Long) : SmsUiState
}

data class ContextRiskResult(
    val riskScore: Int,
    val riskLevel: RiskLevel,
    val reasonsEnglish: List<String>,
    val reasonsHindi: List<String>,
    val englishWarning: String,
    val hindiWarning: String,
    val payeeVpa: String,
    val amount: Double,
    val latencyMs: Long
)

data class EmergencyAlertState(
    val titleHindi: String,
    val titleEnglish: String,
    val warningHindi: String,
    val warningEnglish: String,
    val riskScore: Int,
    val reasonsHindi: List<String>,
    val reasonsEnglish: List<String>,
    val suspectVpa: String? = null,
    val latencyMs: Long = 0L
)

sealed interface VoiceUiState {
    data object Idle : VoiceUiState
    data object Listening : VoiceUiState
    data class Thinking(val transcript: String) : VoiceUiState
    data class Answered(
        val transcript: String,
        val answerHindi: String,
        val answerEnglish: String,
        val latencyMs: Long
    ) : VoiceUiState
    data class Error(val message: String) : VoiceUiState
}

data class DemoMetricEntry(
    val scenarioTitle: String,
    val outcomeBadge: String,
    val isThreatBlocked: Boolean,
    val latencyMs: Long,
    val timestamp: Long = System.currentTimeMillis()
)

data class CapturedSmsPreview(
    val sender: String,
    val text: String,
    val receivedAt: Long = System.currentTimeMillis()
)
