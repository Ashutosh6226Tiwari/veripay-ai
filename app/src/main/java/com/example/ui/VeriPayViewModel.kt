package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.GeminiSecurityService
import com.example.data.local.BankAlertEntity
import com.example.data.local.RiskEventEntity
import com.example.data.local.ScamVpaEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.VeriPayDatabase
import com.example.data.local.VeriPayRepository
import com.example.domain.AnalysisEngineMode
import com.example.domain.AppLanguage
import com.example.domain.CapturedSmsPreview
import com.example.domain.ContextRiskResult
import com.example.domain.DemoMetricEntry
import com.example.domain.DeviceContextSnapshot
import com.example.domain.EmergencyAlertState
import com.example.domain.MainDestination
import com.example.domain.MlModelMetadata
import com.example.domain.RiskLevel
import com.example.domain.ScreenshotUiState
import com.example.domain.SecurityParsers
import com.example.domain.ServerHealthState
import com.example.domain.ShieldMode
import com.example.domain.SmsUiState
import com.example.domain.SmsVerdictLevel
import com.example.domain.VoiceUiState
import com.example.ml.OnDeviceOcrEngine
import com.example.ml.OnDeviceOcrExtraction
import com.example.ml.SmishingClassifier
import com.example.ml.SmishingPrediction
import com.example.network.FastApiSecurityClient
import com.example.service.DeviceContextHelper
import com.example.service.LiveShieldNotificationEvent
import com.example.service.NotificationEventBus
import com.example.service.VoiceAlertEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val TAG = "VeriPayViewModel"

class VeriPayViewModel(
    private val appContext: Context,
    private val repository: VeriPayRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val geminiService: GeminiSecurityService,
    private val voiceEngine: VoiceAlertEngine,
    private val smsClassifier: SmishingClassifier? = SmishingClassifier.fromAssets(appContext),
    private val ocrEngine: OnDeviceOcrEngine = OnDeviceOcrEngine(),
    private val fastApiClient: FastApiSecurityClient = FastApiSecurityClient()
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepository.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    val bankAlerts: StateFlow<List<BankAlertEntity>> = repository.bankAlerts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val scamVpas: StateFlow<List<ScamVpaEntity>> = repository.scamVpas.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val riskEvents: StateFlow<List<RiskEventEntity>> = repository.riskEvents.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _currentDestination = MutableStateFlow(MainDestination.HOME)
    val currentDestination: StateFlow<MainDestination> = _currentDestination.asStateFlow()

    private val _deviceContext = MutableStateFlow(DeviceContextHelper.captureSnapshot(appContext))
    val deviceContext: StateFlow<DeviceContextSnapshot> = _deviceContext.asStateFlow()

    private val _selectedScreenshotBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedScreenshotBitmap: StateFlow<Bitmap?> = _selectedScreenshotBitmap.asStateFlow()

    private val _screenshotState = MutableStateFlow<ScreenshotUiState>(ScreenshotUiState.Idle)
    val screenshotState: StateFlow<ScreenshotUiState> = _screenshotState.asStateFlow()

    private val _smsState = MutableStateFlow<SmsUiState>(SmsUiState.Idle)
    val smsState: StateFlow<SmsUiState> = _smsState.asStateFlow()

    private val _smsSenderInput = MutableStateFlow("")
    val smsSenderInput: StateFlow<String> = _smsSenderInput.asStateFlow()

    private val _smsBodyInput = MutableStateFlow("")
    val smsBodyInput: StateFlow<String> = _smsBodyInput.asStateFlow()

    private val _capturedSmsList = MutableStateFlow<List<CapturedSmsPreview>>(emptyList())
    val capturedSmsList: StateFlow<List<CapturedSmsPreview>> = _capturedSmsList.asStateFlow()

    private val _contextRiskResult = MutableStateFlow<ContextRiskResult?>(null)
    val contextRiskResult: StateFlow<ContextRiskResult?> = _contextRiskResult.asStateFlow()

    private val _emergencyAlert = MutableStateFlow<EmergencyAlertState?>(null)
    val emergencyAlert: StateFlow<EmergencyAlertState?> = _emergencyAlert.asStateFlow()

    private val _voiceState = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    val voiceState: StateFlow<VoiceUiState> = _voiceState.asStateFlow()

    private val _demoMetrics = MutableStateFlow<List<DemoMetricEntry>>(emptyList())
    val demoMetrics: StateFlow<List<DemoMetricEntry>> = _demoMetrics.asStateFlow()

    val mlModelMetadata: MlModelMetadata = smsClassifier?.metadata ?: MlModelMetadata()

    private val _serverHealthState = MutableStateFlow<ServerHealthState>(ServerHealthState.Idle)
    val serverHealthState: StateFlow<ServerHealthState> = _serverHealthState.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedDemoDataIfEmpty()
        }
        observeLiveNotificationBus()
    }

    private fun observeLiveNotificationBus() {
        viewModelScope.launch {
            NotificationEventBus.events.collect { event ->
                val lang = preferences.value.language
                when (event) {
                    is LiveShieldNotificationEvent.VerifiedBankCredit -> {
                        val spoken = if (lang == AppLanguage.HINDI) {
                            SecurityParsers.formatRupeesSpeechHindi(event.alert.amount)
                        } else {
                            SecurityParsers.formatRupeesSpeechEnglish(event.alert.amount)
                        }
                        if (preferences.value.autoSpeakAlerts) {
                            voiceEngine.speak(spoken, lang)
                        }
                        _statusBannerMessage.value = spoken
                    }
                    is LiveShieldNotificationEvent.SuspiciousNotification -> {
                        _capturedSmsList.value = (listOf(event.preview) + _capturedSmsList.value).take(8)
                    }
                }
            }
        }
    }

    fun navigateTo(destination: MainDestination) {
        _currentDestination.value = destination
    }

    fun navigateHome() {
        _currentDestination.value = MainDestination.HOME
    }

    fun toggleLanguage() {
        val next = if (preferences.value.language == AppLanguage.HINDI) {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.HINDI
        }
        viewModelScope.launch {
            prefsRepository.setLanguage(next)
        }
    }

    fun setShieldMode(mode: ShieldMode) {
        viewModelScope.launch {
            prefsRepository.setShieldMode(mode)
        }
    }

    fun toggleAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setAutoSpeak(enabled)
        }
    }

    fun setEngineMode(mode: AnalysisEngineMode) {
        viewModelScope.launch {
            prefsRepository.setEngineMode(mode)
        }
    }

    fun setFastApiBaseUrl(url: String) {
        val cleaned = url.trim()
        if (cleaned.isBlank()) return
        _serverHealthState.value = ServerHealthState.Idle
        viewModelScope.launch {
            prefsRepository.setFastApiBaseUrl(cleaned)
        }
    }

    fun testFastApiConnection(urlOverride: String? = null) {
        val target = (urlOverride ?: preferences.value.fastApiBaseUrl).trim()
        if (target.isBlank()) return
        viewModelScope.launch {
            prefsRepository.setFastApiBaseUrl(target)
            _serverHealthState.value = ServerHealthState.Checking
            _serverHealthState.value = fastApiClient.checkHealth(target)
        }
    }

    fun refreshDeviceContext() {
        _deviceContext.value = DeviceContextHelper.captureSnapshot(appContext)
    }

    fun speakText(text: String, language: AppLanguage = preferences.value.language) {
        voiceEngine.speak(text, language)
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
    }

    fun clearStatusBanner() {
        _statusBannerMessage.value = null
    }

    fun updateSmsInputs(sender: String, body: String) {
        _smsSenderInput.value = sender
        _smsBodyInput.value = body
    }

    fun verifyScreenshotUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(appContext.contentResolver, uri)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to decode screenshot URI", e)
                    null
                }
            }
            if (bitmap == null) {
                val msg = if (preferences.value.language == AppLanguage.HINDI) {
                    "स्क्रीनशॉट पढ़ने में त्रुटि आई। कृपया दूसरी छवि चुनें।"
                } else {
                    "Could not read the selected image. Please try another screenshot."
                }
                _screenshotState.value = ScreenshotUiState.Error(msg, 0L)
                return@launch
            }
            verifyScreenshotBitmap(bitmap, demoScenarioLabel = null)
        }
    }

    fun verifyBundledSampleScreenshot(
        @DrawableRes drawableResId: Int,
        demoScenarioLabel: String? = null
    ) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                BitmapFactory.decodeResource(appContext.resources, drawableResId)
            }
            if (bitmap == null) {
                _screenshotState.value = ScreenshotUiState.Error("Sample receipt asset unavailable.", 0L)
                return@launch
            }
            verifyScreenshotBitmap(bitmap, demoScenarioLabel = demoScenarioLabel)
        }
    }

    fun verifyScreenshotBitmap(bitmap: Bitmap, demoScenarioLabel: String? = null) {
        _selectedScreenshotBitmap.value = bitmap
        viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()
            val lang = preferences.value.language
            val engineMode = preferences.value.engineMode
            val fastApiUrl = preferences.value.fastApiBaseUrl

            _screenshotState.value = ScreenshotUiState.Analyzing(
                when (engineMode) {
                    AnalysisEngineMode.LOCAL_ML_ONLY ->
                        if (lang == AppLanguage.HINDI) "ऑफ़लाइन ML Kit OCR से UTR और लेजर जांच हो रही है..."
                        else "Running offline ML Kit OCR & ledger check..."
                    AnalysisEngineMode.FASTAPI_SERVER ->
                        if (lang == AppLanguage.HINDI) "FastAPI PaddleOCR सर्वर से स्क्रीनशॉट जांच हो रही है..."
                        else "Scanning receipt with FastAPI PaddleOCR server..."
                    AnalysisEngineMode.HYBRID_ML_GEMINI ->
                        if (lang == AppLanguage.HINDI) "ML Kit OCR + Gemini AI स्क्रीनशॉट और UTR जांच रहा है..."
                        else "Running ML Kit OCR + Gemini Vision ledger match..."
                }
            )

            try {
                val result: ScreenshotUiState.Result = when (engineMode) {
                    AnalysisEngineMode.FASTAPI_SERVER -> {
                        try {
                            val serverResp = fastApiClient.verifyScreenshot(fastApiUrl, bitmap)
                            val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                            ScreenshotUiState.Result(
                                verified = serverResp.verified,
                                extractedUtr = serverResp.extractedUtr,
                                extractedAmount = serverResp.extractedAmount,
                                payerName = serverResp.payerName,
                                paymentApp = serverResp.paymentApp,
                                matchedBankSender = serverResp.matchedBankSender,
                                reasonEnglish = serverResp.reasonEnglish,
                                reasonHindi = serverResp.reasonHindi,
                                tamperingFlags = emptyList(),
                                latencyMs = latencyMs,
                                usedGemini = false,
                                engineLabel = serverResp.engine
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "FastAPI screenshot check unreachable, falling back to local ML Kit OCR", e)
                            val localOcr = runLocalOcrSafe(bitmap)
                            buildLocalScreenshotResult(
                                utr = localOcr?.extractedUtr,
                                amount = localOcr?.extractedAmount,
                                payerName = localOcr?.payerName,
                                paymentApp = localOcr?.paymentApp,
                                tamperingFlags = emptyList(),
                                startMs = startMs,
                                usedGemini = false,
                                engineLabel = "ML Kit OCR (Server Offline Fallback)"
                            )
                        }
                    }

                    AnalysisEngineMode.LOCAL_ML_ONLY -> {
                        val localOcr = ocrEngine.extractReceiptFields(bitmap)
                        buildLocalScreenshotResult(
                            utr = localOcr.extractedUtr,
                            amount = localOcr.extractedAmount,
                            payerName = localOcr.payerName,
                            paymentApp = localOcr.paymentApp,
                            tamperingFlags = emptyList(),
                            startMs = startMs,
                            usedGemini = false,
                            engineLabel = "ML Kit OCR + Room (Offline)"
                        )
                    }

                    AnalysisEngineMode.HYBRID_ML_GEMINI -> {
                        val localOcr = runLocalOcrSafe(bitmap)
                        try {
                            val extraction = geminiService.analyzePaymentScreenshot(bitmap)
                            val mergedUtr = pickBestUtr(extraction.extractedUtr, localOcr?.extractedUtr)
                            val mergedAmount = extraction.extractedAmount?.takeIf { it > 0.0 }
                                ?: localOcr?.extractedAmount
                            buildLocalScreenshotResult(
                                utr = mergedUtr,
                                amount = mergedAmount,
                                payerName = extraction.payerName ?: localOcr?.payerName,
                                paymentApp = extraction.paymentApp ?: localOcr?.paymentApp,
                                tamperingFlags = extraction.tamperingFlags,
                                startMs = startMs,
                                usedGemini = true,
                                engineLabel = "ML Kit + Gemini Boost"
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Gemini screenshot boost unavailable, using offline ML Kit OCR", e)
                            buildLocalScreenshotResult(
                                utr = localOcr?.extractedUtr,
                                amount = localOcr?.extractedAmount,
                                payerName = localOcr?.payerName,
                                paymentApp = localOcr?.paymentApp,
                                tamperingFlags = emptyList(),
                                startMs = startMs,
                                usedGemini = false,
                                engineLabel = "ML Kit OCR (Offline Fallback)"
                            )
                        }
                    }
                }

                _screenshotState.value = result

                repository.logRiskEvent(
                    eventType = if (result.verified) "SCREENSHOT_VERIFIED" else "FAKE_SCREENSHOT_BLOCKED",
                    riskScore = if (result.verified) 0 else 92,
                    riskLevel = if (result.verified) "LOW" else "CRITICAL",
                    hindiWarning = result.reasonHindi,
                    englishWarning = result.reasonEnglish,
                    latencyMs = result.latencyMs
                )

                if (demoScenarioLabel != null) {
                    recordDemoMetric(
                        DemoMetricEntry(
                            scenarioTitle = demoScenarioLabel,
                            outcomeBadge = if (result.verified) "VERIFIED" else "FAKE BLOCKED",
                            isThreatBlocked = !result.verified,
                            latencyMs = result.latencyMs
                        )
                    )
                }

                if (preferences.value.autoSpeakAlerts) {
                    val spoken = if (lang == AppLanguage.HINDI) result.reasonHindi else result.reasonEnglish
                    voiceEngine.speak(spoken, lang)
                }
                if (!result.verified) {
                    voiceEngine.vibrateEmergency()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val elapsed = SystemClock.elapsedRealtime() - startMs
                Log.e(TAG, "Screenshot verification failed", e)
                _screenshotState.value = ScreenshotUiState.Error(
                    e.localizedMessage ?: "Screenshot analysis failed.",
                    elapsed
                )
            }
        }
    }

    private suspend fun runLocalOcrSafe(bitmap: Bitmap): OnDeviceOcrExtraction? {
        return try {
            ocrEngine.extractReceiptFields(bitmap)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "On-device ML Kit OCR failed", e)
            null
        }
    }

    private suspend fun pickBestUtr(primaryUtr: String?, fallbackUtr: String?): String? {
        val cleanPrimary = primaryUtr?.filter { it.isDigit() }?.takeIf { it.length == 12 }
        val cleanFallback = fallbackUtr?.filter { it.isDigit() }?.takeIf { it.length == 12 }
        if (cleanPrimary == null) return cleanFallback
        if (cleanFallback == null || cleanPrimary == cleanFallback) return cleanPrimary
        // If both engines extracted different 12-digit candidates, prefer the one matching the verified bank ledger
        repository.seedDemoDataIfEmpty()
        if (repository.findBankAlertByUtr(cleanPrimary) != null) return cleanPrimary
        if (repository.findBankAlertByUtr(cleanFallback) != null) return cleanFallback
        return cleanPrimary
    }

    private suspend fun buildLocalScreenshotResult(
        utr: String?,
        amount: Double?,
        payerName: String?,
        paymentApp: String?,
        tamperingFlags: List<String>,
        startMs: Long,
        usedGemini: Boolean,
        engineLabel: String
    ): ScreenshotUiState.Result {
        // Guarantee seeded demo ledger entries are present even on instant cold-start taps
        repository.seedDemoDataIfEmpty()

        val normalizedUtr = utr?.filter { it.isDigit() }?.takeIf { it.length == 12 }
        val matchedAlert = if (normalizedUtr != null) {
            repository.findBankAlertByUtr(normalizedUtr)
        } else {
            null
        }

        val amountMatches = matchedAlert != null &&
            (amount == null || abs(matchedAlert.amount - amount) < 0.5)
        // Authoritative ground truth: a verified bank credit alert matching both exact 12-digit UTR and amount
        // confirms funds arrived in the merchant's account and cannot be forged by pixel-editing a phone screen.
        val isVerified = matchedAlert != null && amountMatches
        val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)

        val (reasonHi, reasonEn) = when {
            isVerified && matchedAlert != null -> {
                val amtText = SecurityParsers.formatRupeesSpeechHindi(matchedAlert.amount)
                "भुगतान सत्यापित! $amtText बैंक अलर्ट (${matchedAlert.senderHeader}) से UTR $normalizedUtr मेल खाता है।" to
                    "PAYMENT VERIFIED! ₹${formatAmount(matchedAlert.amount)} matches genuine bank alert (${matchedAlert.senderHeader}) for UTR $normalizedUtr."
            }
            matchedAlert != null && !amountMatches -> {
                val shownAmt = amount?.let { "₹${formatAmount(it)}" } ?: "अलग राशि"
                "सावधान! स्क्रीनशॉट की राशि ($shownAmt) बैंक अलर्ट (₹${formatAmount(matchedAlert.amount)}) से मेल नहीं खाती। यह नकली स्क्रीनशॉट हो सकता है!" to
                    "AMOUNT MISMATCH! Screenshot shows $shownAmt but bank credit is ₹${formatAmount(matchedAlert.amount)}. Likely doctored proof!"
            }
            normalizedUtr != null -> {
                "सावधान! UTR $normalizedUtr आपके बैंक अलर्ट में नहीं मिला। यह स्क्रीनशॉट नकली हो सकता है, सामान न दें!" to
                    "FAKE / UNVERIFIED! UTR $normalizedUtr was NOT found in your genuine bank alerts. Do not hand over goods!"
            }
            else -> {
                "सावधान! इस स्क्रीनशॉट में मान्य 12-अंक का UTR नंबर नहीं मिला। अपने बैंक ऐप में बैलेंस जांचें।" to
                    "UNVERIFIED! Could not find a valid 12-digit UTR in this screenshot. Verify directly in your bank app."
            }
        }

        return ScreenshotUiState.Result(
            verified = isVerified,
            extractedUtr = normalizedUtr ?: utr,
            extractedAmount = amount ?: matchedAlert?.amount,
            payerName = payerName ?: matchedAlert?.payerName,
            paymentApp = paymentApp,
            matchedBankSender = matchedAlert?.senderHeader,
            reasonEnglish = reasonEn,
            reasonHindi = reasonHi,
            tamperingFlags = if (isVerified) emptyList() else tamperingFlags,
            latencyMs = latencyMs,
            usedGemini = usedGemini,
            engineLabel = engineLabel
        )
    }

    fun analyzeSms(
        sender: String = _smsSenderInput.value,
        message: String = _smsBodyInput.value,
        demoScenarioLabel: String? = null
    ) {
        val trimmedMessage = message.trim()
        if (trimmedMessage.isBlank()) return
        _smsSenderInput.value = sender
        _smsBodyInput.value = trimmedMessage

        viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()
            val lang = preferences.value.language
            val engineMode = preferences.value.engineMode
            val fastApiUrl = preferences.value.fastApiBaseUrl
            _smsState.value = SmsUiState.Analyzing

            val localHeuristic = SecurityParsers.evaluateSmsHeuristics(sender, trimmedMessage)
            val mlPrediction = smsClassifier?.predict(trimmedMessage)
            val escalationLow = smsClassifier?.escalationLow ?: 0.30
            val escalationHigh = smsClassifier?.escalationHigh ?: 0.70

            try {
                // Step 1: Instant, offline on-device check (always runs first)
                val mlProb = mlPrediction?.probability
                val rulesSayScam = localHeuristic.heuristicScore >= 0.70
                val mlSaysScam = mlPrediction?.isScam == true
                val inUncertaintyBand = mlProb != null && mlProb in escalationLow..escalationHigh
                val rulesDisagreeWithMl = mlPrediction != null && (rulesSayScam != mlSaysScam)

                val escalationReason = buildList {
                    if (inUncertaintyBand && mlProb != null) {
                        add(
                            "ML probability ${(mlProb * 100).toInt()}% is in uncertainty band " +
                                "[${(escalationLow * 100).toInt()}%-${(escalationHigh * 100).toInt()}%]"
                        )
                    }
                    if (rulesDisagreeWithMl) {
                        add("DLT/URL rules disagree with on-device ML verdict")
                    }
                }.joinToString("; ").ifBlank { null }

                val shouldEscalateToGemini =
                    engineMode == AnalysisEngineMode.HYBRID_ML_GEMINI &&
                        (inUncertaintyBand || rulesDisagreeWithMl)

                val step1Result = buildOnDeviceSmsResult(
                    sender = sender,
                    localHeuristic = localHeuristic,
                    mlPrediction = mlPrediction,
                    escalationLow = escalationLow,
                    escalationHigh = escalationHigh,
                    startMs = startMs,
                    isFetchingSecondOpinion = shouldEscalateToGemini,
                    escalationReason = escalationReason
                )

                val finalResult: SmsUiState.Result = when (engineMode) {
                    AnalysisEngineMode.LOCAL_ML_ONLY -> step1Result

                    AnalysisEngineMode.FASTAPI_SERVER -> {
                        // Show instant on-device verdict immediately while contacting optional server
                        _smsState.value = step1Result
                        try {
                            val serverResp = fastApiClient.analyzeSms(fastApiUrl, sender, trimmedMessage)
                            val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                            val serverLevel = if (serverResp.isScam) {
                                SmsVerdictLevel.SCAM
                            } else if (step1Result.verdictLevel != SmsVerdictLevel.SAFE) {
                                SmsVerdictLevel.POSSIBLE_SCAM
                            } else {
                                SmsVerdictLevel.SAFE
                            }
                            SmsUiState.Result(
                                isScam = serverLevel != SmsVerdictLevel.SAFE,
                                verdictLevel = serverLevel,
                                confidence = serverResp.confidence,
                                senderId = sender.ifBlank { "Unknown" },
                                isDltValid = serverResp.isDltValid,
                                extractedUtr = serverResp.extractedUtr ?: localHeuristic.extractedUtr,
                                extractedAmount = serverResp.extractedAmount ?: localHeuristic.extractedAmount,
                                flags = serverResp.flags,
                                englishWarning = serverResp.englishWarning,
                                hindiWarning = serverResp.hindiWarning,
                                latencyMs = latencyMs,
                                usedGemini = false,
                                mlProbability = serverResp.mlProbability,
                                topFeatures = serverResp.topFeatures,
                                engineLabel = serverResp.engine,
                                verdictSource = serverResp.engine
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "FastAPI SMS analyzer unreachable, keeping on-device verdict", e)
                            step1Result.copy(isFetchingSecondOpinion = false)
                        }
                    }

                    AnalysisEngineMode.HYBRID_ML_GEMINI -> {
                        // Always display Step 1 on-device verdict immediately
                        _smsState.value = step1Result
                        if (!shouldEscalateToGemini) {
                            step1Result
                        } else {
                            // Speak & vibrate immediately on Step 1 if on-device already flagged risk
                            if (step1Result.verdictLevel != SmsVerdictLevel.SAFE) {
                                if (preferences.value.autoSpeakAlerts) {
                                    val spokenNow = if (lang == AppLanguage.HINDI) step1Result.hindiWarning else step1Result.englishWarning
                                    voiceEngine.speak(spokenNow, lang)
                                }
                                if (step1Result.verdictLevel == SmsVerdictLevel.SCAM) {
                                    voiceEngine.vibrateEmergency()
                                }
                            }
                            // Step 2: Optional Gemini second opinion ONLY for uncertainty band or rule/ML disagreement
                            val enrichedFlags = buildList {
                                addAll(localHeuristic.flags)
                                if (mlProb != null) {
                                    add("On-device TF-IDF ML scam score: ${(mlProb * 100).toInt()}%")
                                }
                                if (escalationReason != null) {
                                    add("Escalation reason: $escalationReason")
                                }
                            }
                            try {
                                val aiResult = geminiService.analyzeSms(
                                    sender = sender,
                                    message = trimmedMessage,
                                    localFlags = enrichedFlags
                                )
                                val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                                val onDeviceWarned = step1Result.verdictLevel != SmsVerdictLevel.SAFE

                                // Safety rule: Gemini may raise a warning, NEVER silently remove one.
                                val mergedLevel: SmsVerdictLevel
                                val disagreementEn: String?
                                val disagreementHi: String?
                                val finalEnWarning: String
                                val finalHiWarning: String

                                when {
                                    aiResult.isScam -> {
                                        mergedLevel = SmsVerdictLevel.SCAM
                                        disagreementEn = null
                                        disagreementHi = null
                                        finalEnWarning = aiResult.englishWarning
                                        finalHiWarning = aiResult.hindiWarning
                                    }
                                    onDeviceWarned -> {
                                        mergedLevel = SmsVerdictLevel.POSSIBLE_SCAM
                                        disagreementEn =
                                            "On-device check flagged scam signals, while the AI second opinion leaned safe. " +
                                                "Keeping a Possible Scam caution — verify directly in your official bank app."
                                        disagreementHi =
                                            "ऑन-डिवाइस जांच ने धोखाधड़ी के संकेत पकड़े, जबकि AI दूसरी राय इसे सुरक्षित मानती है। " +
                                                "सावधानी के लिए संभावित धोखाधड़ी चेतावनी रखी गई है — आधिकारिक बैंक ऐप में जांचें।"
                                        finalEnWarning =
                                            "Possible Scam! On-device check detected risk cues even though AI second opinion leaned safe. " +
                                                "Do not click links or share OTP/UPI PIN."
                                        finalHiWarning =
                                            "संभावित धोखाधड़ी! ऑन-डिवाइस जांच में जोखिम संकेत मिले हैं। किसी लिंक पर क्लिक न करें और OTP या UPI PIN न बताएं।"
                                    }
                                    else -> {
                                        mergedLevel = SmsVerdictLevel.SAFE
                                        disagreementEn = null
                                        disagreementHi = null
                                        finalEnWarning = aiResult.englishWarning
                                        finalHiWarning = aiResult.hindiWarning
                                    }
                                }

                                val mergedIsScam = mergedLevel != SmsVerdictLevel.SAFE
                                val mergedConfidence = when (mergedLevel) {
                                    SmsVerdictLevel.SCAM -> maxOf(aiResult.confidence, mlProb ?: 0.0, localHeuristic.heuristicScore)
                                    SmsVerdictLevel.POSSIBLE_SCAM -> maxOf(mlProb ?: 0.50, localHeuristic.heuristicScore, 0.55)
                                    SmsVerdictLevel.SAFE -> maxOf(aiResult.confidence, 1.0 - (mlProb ?: 0.15))
                                }.coerceIn(0.05, 0.99)

                                SmsUiState.Result(
                                    isScam = mergedIsScam,
                                    verdictLevel = mergedLevel,
                                    confidence = mergedConfidence,
                                    senderId = sender.ifBlank { "Unknown" },
                                    isDltValid = localHeuristic.isDltValid,
                                    extractedUtr = localHeuristic.extractedUtr,
                                    extractedAmount = localHeuristic.extractedAmount,
                                    flags = (aiResult.flags + localHeuristic.flags).distinct(),
                                    englishWarning = finalEnWarning,
                                    hindiWarning = finalHiWarning,
                                    latencyMs = latencyMs,
                                    usedGemini = true,
                                    mlProbability = mlProb,
                                    topFeatures = mlPrediction?.topFeatures ?: emptyList(),
                                    engineLabel = "On-device check + AI second opinion",
                                    verdictSource = "On-device check + AI second opinion",
                                    isFetchingSecondOpinion = false,
                                    disagreementNoteEnglish = disagreementEn,
                                    disagreementNoteHindi = disagreementHi,
                                    escalationReason = escalationReason
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                // Offline or AI failure: keep Step 1 on-device verdict intact with NO error screen
                                Log.w(TAG, "Gemini second opinion unavailable, keeping Step 1 on-device verdict", e)
                                step1Result.copy(isFetchingSecondOpinion = false)
                            }
                        }
                    }
                }

                _smsState.value = finalResult

                val riskLevelStr = when (finalResult.verdictLevel) {
                    SmsVerdictLevel.SCAM -> "CRITICAL"
                    SmsVerdictLevel.POSSIBLE_SCAM -> "MEDIUM"
                    SmsVerdictLevel.SAFE -> "LOW"
                }
                val riskScoreInt = when (finalResult.verdictLevel) {
                    SmsVerdictLevel.SCAM -> (finalResult.confidence * 100).toInt().coerceIn(70, 99)
                    SmsVerdictLevel.POSSIBLE_SCAM -> (finalResult.confidence * 100).toInt().coerceIn(45, 75)
                    SmsVerdictLevel.SAFE -> 10
                }
                val eventTypeStr = when (finalResult.verdictLevel) {
                    SmsVerdictLevel.SCAM -> "PHISHING_SMS_DETECTED"
                    SmsVerdictLevel.POSSIBLE_SCAM -> "POSSIBLE_SCAM_SMS_CAUTION"
                    SmsVerdictLevel.SAFE -> "SMS_VERIFIED_SAFE"
                }

                repository.logRiskEvent(
                    eventType = eventTypeStr,
                    riskScore = riskScoreInt,
                    riskLevel = riskLevelStr,
                    hindiWarning = finalResult.hindiWarning,
                    englishWarning = finalResult.englishWarning,
                    latencyMs = finalResult.latencyMs
                )

                if (demoScenarioLabel != null) {
                    val outcomeBadge = when (finalResult.verdictLevel) {
                        SmsVerdictLevel.SCAM -> "SCAM ${(finalResult.confidence * 100).toInt()}%"
                        SmsVerdictLevel.POSSIBLE_SCAM -> "POSSIBLE SCAM"
                        SmsVerdictLevel.SAFE -> "SAFE"
                    }
                    recordDemoMetric(
                        DemoMetricEntry(
                            scenarioTitle = demoScenarioLabel,
                            outcomeBadge = outcomeBadge,
                            isThreatBlocked = finalResult.verdictLevel != SmsVerdictLevel.SAFE,
                            latencyMs = finalResult.latencyMs
                        )
                    )
                }

                val alreadySpokeStep1 =
                    engineMode == AnalysisEngineMode.HYBRID_ML_GEMINI &&
                        shouldEscalateToGemini &&
                        step1Result.verdictLevel != SmsVerdictLevel.SAFE
                val verdictChangedAfterStep1 = finalResult.verdictLevel != step1Result.verdictLevel

                if (preferences.value.autoSpeakAlerts && (!alreadySpokeStep1 || verdictChangedAfterStep1)) {
                    val spoken = if (lang == AppLanguage.HINDI) finalResult.hindiWarning else finalResult.englishWarning
                    voiceEngine.speak(spoken, lang)
                }
                if (finalResult.verdictLevel == SmsVerdictLevel.SCAM &&
                    (!alreadySpokeStep1 || step1Result.verdictLevel != SmsVerdictLevel.SCAM)
                ) {
                    voiceEngine.vibrateEmergency()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val elapsed = SystemClock.elapsedRealtime() - startMs
                Log.e(TAG, "SMS analysis failed", e)
                _smsState.value = SmsUiState.Error(
                    e.localizedMessage ?: "SMS analysis failed.",
                    elapsed
                )
            }
        }
    }

    private fun buildOnDeviceSmsResult(
        sender: String,
        localHeuristic: SecurityParsers.LocalSmsHeuristic,
        mlPrediction: SmishingPrediction?,
        escalationLow: Double,
        escalationHigh: Double,
        startMs: Long,
        isFetchingSecondOpinion: Boolean,
        escalationReason: String?
    ): SmsUiState.Result {
        val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
        val mlProb = mlPrediction?.probability
        val mlThreshold = mlPrediction?.threshold ?: 0.50

        // Hard-rule safety override: if multiple hard rule signals fire together
        // (e.g., non-DLT / personal 10-digit sender + short link + urgency words, or heuristicScore >= 0.70),
        // enforce at least POSSIBLE_SCAM even if ML probability is low.
        val hasPersonalOrNonDltSender = localHeuristic.flags.any {
            it.contains("10-digit", ignoreCase = true) || it.contains("non-DLT", ignoreCase = true)
        }
        val hasSuspiciousLink = localHeuristic.flags.any { it.contains("URL", ignoreCase = true) }
        val hasUrgencyOrPin = localHeuristic.flags.any {
            it.contains("Urgency", ignoreCase = true) || it.contains("PIN", ignoreCase = true)
        }
        val hardRuleOverride = localHeuristic.heuristicScore >= 0.70 ||
            (hasPersonalOrNonDltSender && hasSuspiciousLink && hasUrgencyOrPin) ||
            (localHeuristic.flags.size >= 2 && (hasSuspiciousLink || hasPersonalOrNonDltSender))

        val verdictLevel = when {
            mlProb == null -> when {
                localHeuristic.heuristicScore >= 0.70 -> SmsVerdictLevel.SCAM
                hardRuleOverride -> SmsVerdictLevel.POSSIBLE_SCAM
                else -> SmsVerdictLevel.SAFE
            }
            mlProb > escalationHigh -> SmsVerdictLevel.SCAM
            mlProb >= mlThreshold -> {
                if (localHeuristic.heuristicScore >= 0.70) SmsVerdictLevel.SCAM else SmsVerdictLevel.POSSIBLE_SCAM
            }
            hardRuleOverride -> SmsVerdictLevel.POSSIBLE_SCAM
            else -> SmsVerdictLevel.SAFE
        }

        val isScam = verdictLevel != SmsVerdictLevel.SAFE
        val confidence = when (verdictLevel) {
            SmsVerdictLevel.SCAM -> maxOf(mlProb ?: 0.0, localHeuristic.heuristicScore)
            SmsVerdictLevel.POSSIBLE_SCAM -> maxOf(mlProb ?: 0.50, localHeuristic.heuristicScore, 0.50)
            SmsVerdictLevel.SAFE -> maxOf(1.0 - (mlProb ?: 0.10), 1.0 - localHeuristic.heuristicScore)
        }.coerceIn(0.05, 0.99)

        val flags = buildList {
            addAll(localHeuristic.flags)
            if (hardRuleOverride && mlProb != null && mlProb < mlThreshold) {
                add("Safety rule override: multiple high-risk sender/link/urgency cues detected")
            }
            if (mlProb != null && verdictLevel != SmsVerdictLevel.SAFE) {
                add("On-device TF-IDF + LogReg scam probability: ${(mlProb * 100).toInt()}%")
            }
        }.distinct()

        val (englishWarning, hindiWarning) = when (verdictLevel) {
            SmsVerdictLevel.SCAM -> {
                "Warning! This SMS appears to be a phishing scam. Do not click links, call unknown numbers, or share OTP or UPI PIN." to
                    "सावधान! यह धोखाधड़ी (Phishing) संदेश लगता है। किसी भी लिंक पर क्लिक न करें और OTP या UPI PIN किसी को न बताएं।"
            }
            SmsVerdictLevel.POSSIBLE_SCAM -> {
                "Possible Scam! Suspicious patterns were detected in this message. Verify directly in your official bank app and never share OTP or PIN." to
                    "संभावित धोखाधड़ी! इस संदेश में संदिग्ध संकेत मिले हैं। लिंक पर क्लिक न करें, सीधे अपने आधिकारिक बैंक ऐप में जांचें और OTP या PIN न बताएं।"
            }
            SmsVerdictLevel.SAFE -> {
                "This SMS appears genuine based on Indian DLT header rules and on-device ML classification." to
                    "यह संदेश भारतीय DLT नियम और ऑन-डिवाइस ML जांच के अनुसार सुरक्षित लगता है। फिर भी अनजान लिंक से सावधान रहें।"
            }
        }

        return SmsUiState.Result(
            isScam = isScam,
            verdictLevel = verdictLevel,
            confidence = confidence,
            senderId = sender.ifBlank { "Unknown" },
            isDltValid = localHeuristic.isDltValid,
            extractedUtr = localHeuristic.extractedUtr,
            extractedAmount = localHeuristic.extractedAmount,
            flags = flags,
            englishWarning = englishWarning,
            hindiWarning = hindiWarning,
            latencyMs = latencyMs,
            usedGemini = false,
            mlProbability = mlProb,
            topFeatures = mlPrediction?.topFeatures ?: emptyList(),
            engineLabel = "On-device check",
            verdictSource = "On-device check",
            isFetchingSecondOpinion = isFetchingSecondOpinion,
            escalationReason = escalationReason
        )
    }

    fun evaluateContextRisk(
        isOnCall: Boolean,
        screenShareAppName: String?,
        upiAction: String,
        amount: Double,
        payeeVpa: String,
        demoScenarioLabel: String? = null
    ) {
        viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()
            val matchedScamVpa = repository.findScamVpa(payeeVpa)
            val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)

            val result = SecurityParsers.computeContextRisk(
                isOnCall = isOnCall,
                screenShareAppName = screenShareAppName,
                upiAction = upiAction,
                amount = amount,
                payeeVpa = payeeVpa,
                matchedScamVpa = matchedScamVpa,
                latencyMs = latencyMs
            )
            _contextRiskResult.value = result

            repository.logRiskEvent(
                eventType = "CONTEXT_RISK_${result.riskLevel.name}",
                riskScore = result.riskScore,
                riskLevel = result.riskLevel.name,
                hindiWarning = result.hindiWarning,
                englishWarning = result.englishWarning,
                latencyMs = latencyMs
            )

            if (demoScenarioLabel != null) {
                recordDemoMetric(
                    DemoMetricEntry(
                        scenarioTitle = demoScenarioLabel,
                        outcomeBadge = "RISK ${result.riskScore}/100",
                        isThreatBlocked = result.riskLevel == RiskLevel.CRITICAL,
                        latencyMs = latencyMs
                    )
                )
            }

            val lang = preferences.value.language
            if (result.riskLevel == RiskLevel.CRITICAL) {
                _emergencyAlert.value = EmergencyAlertState(
                    titleHindi = "खतरा! धोखाधड़ी की चेतावनी",
                    titleEnglish = "CRITICAL SCAM ALERT",
                    warningHindi = result.hindiWarning,
                    warningEnglish = result.englishWarning,
                    riskScore = result.riskScore,
                    reasonsHindi = result.reasonsHindi,
                    reasonsEnglish = result.reasonsEnglish,
                    suspectVpa = payeeVpa.ifBlank { null },
                    latencyMs = latencyMs
                )
                voiceEngine.vibrateEmergency()
                if (preferences.value.autoSpeakAlerts) {
                    voiceEngine.speak(
                        if (lang == AppLanguage.HINDI) result.hindiWarning else result.englishWarning,
                        lang
                    )
                }
            } else if (preferences.value.autoSpeakAlerts) {
                voiceEngine.speak(
                    if (lang == AppLanguage.HINDI) result.hindiWarning else result.englishWarning,
                    lang
                )
            }
        }
    }

    fun dismissEmergencyAlert() {
        voiceEngine.stopSpeaking()
        _emergencyAlert.value = null
    }

    fun reportAndBlockScamVpa(vpa: String, category: String = "User Reported Scam") {
        viewModelScope.launch {
            repository.reportScamVpa(vpa, category)
            val lang = preferences.value.language
            _statusBannerMessage.value = if (lang == AppLanguage.HINDI) {
                "$vpa को धोखाधड़ी सूची में ब्लॉक कर दिया गया है।"
            } else {
                "Reported & blocked $vpa in your local Scam VPA registry."
            }
            dismissEmergencyAlert()
        }
    }

    // Voice Shield Assistant
    fun startVoiceListening() {
        val lang = preferences.value.language
        _voiceState.value = VoiceUiState.Listening
        voiceEngine.startListening(
            language = lang,
            onResult = { transcript ->
                askVoiceAssistant(transcript)
            },
            onError = { errorMsg ->
                _voiceState.value = VoiceUiState.Error(errorMsg)
            }
        )
    }

    fun askVoiceAssistant(query: String) {
        val cleaned = query.trim()
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()
            val lang = preferences.value.language
            _voiceState.value = VoiceUiState.Thinking(cleaned)

            try {
                val recentAlerts = repository.getRecentBankAlertsOnce().take(5)
                val ledgerSummary = if (recentAlerts.isEmpty()) {
                    "No recent verified bank alerts recorded yet."
                } else {
                    recentAlerts.joinToString("\n") {
                        "- ₹${formatAmount(it.amount)} from ${it.payerName} via ${it.senderHeader} (UTR ${it.utrNumber})"
                    }
                }
                val ctx = DeviceContextHelper.captureSnapshot(appContext)
                _deviceContext.value = ctx
                val ctxSummary = "Active call: ${ctx.isOnAnyCall}, Remote-access apps installed: " +
                    (ctx.detectedRemoteApps.joinToString { it.displayName }.ifBlank { "None" })

                val reply = geminiService.answerVoiceQuery(
                    query = cleaned,
                    recentLedgerSummary = ledgerSummary,
                    deviceContextSummary = ctxSummary,
                    preferredLanguage = lang
                )
                val latencyMs = SystemClock.elapsedRealtime() - startMs

                _voiceState.value = VoiceUiState.Answered(
                    transcript = cleaned,
                    answerHindi = reply.answerHindi,
                    answerEnglish = reply.answerEnglish,
                    latencyMs = latencyMs
                )

                val spoken = if (lang == AppLanguage.HINDI) reply.answerHindi else reply.answerEnglish
                voiceEngine.speak(spoken, lang)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice assistant timed out", e)
                _voiceState.value = VoiceUiState.Error(
                    if (lang == AppLanguage.HINDI) "वॉइस असिस्टेंट का समय समाप्त हो गया। फिर से पूछें।"
                    else "Voice assistant timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice assistant failed", e)
                _voiceState.value = VoiceUiState.Error(
                    e.localizedMessage ?: "Voice assistant failed."
                )
            }
        }
    }

    fun resetVoiceState() {
        voiceEngine.stopListening()
        _voiceState.value = VoiceUiState.Idle
    }

    // --- Viva Demo Simulator Triggers (4 Scenarios per Blueprint) ---

    fun demoSimulateGenuineMerchantCredit() {
        viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()
            val alert = BankAlertEntity(
                utrNumber = "412345678901",
                amount = 500.0,
                senderHeader = "VM-SBIUPI",
                payerName = "Ramesh Kumar",
                rawText = "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 -SBI",
                receivedAt = System.currentTimeMillis()
            )
            repository.insertBankAlert(alert)
            if (preferences.value.engineMode == AnalysisEngineMode.FASTAPI_SERVER) {
                fastApiClient.ingestAlertBestEffort(
                    baseUrl = preferences.value.fastApiBaseUrl,
                    sender = alert.senderHeader,
                    text = alert.rawText,
                    payerName = alert.payerName
                )
            }
            val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            val hindiAnnouncement = "500 रुपये आपके खाते में आ गए हैं।"
            val englishAnnouncement = "500 rupees credited to your account (UTR 412345678901)."

            repository.logRiskEvent(
                eventType = "DEMO_GENUINE_CREDIT",
                riskScore = 0,
                riskLevel = "LOW",
                hindiWarning = hindiAnnouncement,
                englishWarning = englishAnnouncement,
                latencyMs = latencyMs
            )
            recordDemoMetric(
                DemoMetricEntry(
                    scenarioTitle = "1. Genuine Merchant Credit (₹500)",
                    outcomeBadge = "VERIFIED ₹500",
                    isThreatBlocked = false,
                    latencyMs = latencyMs
                )
            )
            val lang = preferences.value.language
            val spoken = if (lang == AppLanguage.HINDI) hindiAnnouncement else englishAnnouncement
            _statusBannerMessage.value = spoken
            voiceEngine.speak(spoken, lang)
        }
    }

    fun demoSimulateFakeScreenshotAttack() {
        _currentDestination.value = MainDestination.VERIFY_SCREENSHOT
        verifyBundledSampleScreenshot(
            drawableResId = R.drawable.img_fake_upi_proof_1796814817495,
            demoScenarioLabel = "2. Fake Screenshot Attack (UTR 432198765999)"
        )
    }

    fun demoSimulateActiveCallCollectScam() {
        evaluateContextRisk(
            isOnCall = true,
            screenShareAppName = "AnyDesk (com.anydesk.anydeskandroid)",
            upiAction = "COLLECT_REQUEST",
            amount = 4999.0,
            payeeVpa = "refund@okaxis",
            demoScenarioLabel = "3. Active Call + AnyDesk Collect Scam"
        )
    }

    fun demoSimulatePhishingKycSms() {
        _currentDestination.value = MainDestination.CHECK_SMS
        analyzeSms(
            sender = "+919876543210",
            message = "Dear customer your SBI YONO KYC has expired today. Your account will be blocked in 2 hours. Click bit.ly/sbi-kyc-verify immediately to update PAN.",
            demoScenarioLabel = "4. Phishing KYC SMS (+919876543210)"
        )
    }

    private fun recordDemoMetric(entry: DemoMetricEntry) {
        _demoMetrics.value = (listOf(entry) + _demoMetrics.value).take(12)
    }

    private fun formatAmount(amount: Double): String {
        val whole = amount.toLong()
        return if (amount == whole.toDouble()) whole.toString() else String.format("%.2f", amount)
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
        ocrEngine.close()
    }
}

class VeriPayViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val appContext = context.applicationContext
        val db = VeriPayDatabase.getInstance(appContext)
        return VeriPayViewModel(
            appContext = appContext,
            repository = VeriPayRepository(db.veriPayDao()),
            prefsRepository = UserPreferencesRepository(appContext),
            geminiService = GeminiSecurityService(),
            voiceEngine = VoiceAlertEngine(appContext),
            smsClassifier = SmishingClassifier.fromAssets(appContext),
            ocrEngine = OnDeviceOcrEngine(),
            fastApiClient = FastApiSecurityClient()
        ) as T
    }
}
