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
import com.example.domain.AppLanguage
import com.example.domain.CapturedSmsPreview
import com.example.domain.ContextRiskResult
import com.example.domain.DemoMetricEntry
import com.example.domain.DeviceContextSnapshot
import com.example.domain.EmergencyAlertState
import com.example.domain.MainDestination
import com.example.domain.RiskLevel
import com.example.domain.ScreenshotUiState
import com.example.domain.SecurityParsers
import com.example.domain.ShieldMode
import com.example.domain.SmsUiState
import com.example.domain.VoiceUiState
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
    private val voiceEngine: VoiceAlertEngine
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
            _screenshotState.value = ScreenshotUiState.Analyzing(
                if (lang == AppLanguage.HINDI) "Gemini AI स्क्रीनशॉट और UTR जांच रहा है..."
                else "Gemini AI is scanning UTR & ledger match..."
            )
            try {
                val extraction = geminiService.analyzePaymentScreenshot(bitmap)
                val utr = extraction.extractedUtr
                val amount = extraction.extractedAmount
                val matchedAlert = if (!utr.isNullOrBlank()) {
                    repository.findBankAlertByUtr(utr)
                } else {
                    null
                }

                val amountMatches = matchedAlert != null &&
                    (amount == null || abs(matchedAlert.amount - amount) < 0.5)
                val isVerified = matchedAlert != null && amountMatches && extraction.tamperingFlags.isEmpty()

                val latencyMs = SystemClock.elapsedRealtime() - startMs

                val (reasonHi, reasonEn) = when {
                    isVerified && matchedAlert != null -> {
                        val amtText = SecurityParsers.formatRupeesSpeechHindi(matchedAlert.amount)
                        "भुगतान सत्यापित! $amtText बैंक अलर्ट (${matchedAlert.senderHeader}) से UTR $utr मेल खाता है।" to
                            "PAYMENT VERIFIED! ₹${formatAmount(matchedAlert.amount)} matches genuine bank alert (${matchedAlert.senderHeader}) for UTR $utr."
                    }
                    matchedAlert != null && !amountMatches -> {
                        "सावधान! स्क्रीनशॉट की राशि बैंक अलर्ट (₹${formatAmount(matchedAlert.amount)}) से मेल नहीं खाती। यह नकली स्क्रीनशॉट हो सकता है!" to
                            "AMOUNT MISMATCH! Screenshot amount does not match bank credit of ₹${formatAmount(matchedAlert.amount)}. Likely doctored proof!"
                    }
                    !utr.isNullOrBlank() -> {
                        "सावधान! UTR $utr आपके बैंक अलर्ट में नहीं मिला। यह स्क्रीनशॉट नकली हो सकता है, सामान न दें!" to
                            "FAKE / UNVERIFIED! UTR $utr was NOT found in your genuine bank alerts. Do not hand over goods!"
                    }
                    else -> {
                        "सावधान! इस स्क्रीनशॉट में मान्य 12-अंक का UTR नंबर नहीं मिला। अपने बैंक ऐप में बैलेंस जांचें।" to
                            "UNVERIFIED! Could not find a valid 12-digit UTR in this screenshot. Verify directly in your bank app."
                    }
                }

                val result = ScreenshotUiState.Result(
                    verified = isVerified,
                    extractedUtr = utr,
                    extractedAmount = amount ?: matchedAlert?.amount,
                    payerName = extraction.payerName ?: matchedAlert?.payerName,
                    paymentApp = extraction.paymentApp,
                    matchedBankSender = matchedAlert?.senderHeader,
                    reasonEnglish = reasonEn,
                    reasonHindi = reasonHi,
                    tamperingFlags = extraction.tamperingFlags,
                    latencyMs = latencyMs,
                    usedGemini = true
                )
                _screenshotState.value = result

                repository.logRiskEvent(
                    eventType = if (isVerified) "SCREENSHOT_VERIFIED" else "FAKE_SCREENSHOT_BLOCKED",
                    riskScore = if (isVerified) 0 else 92,
                    riskLevel = if (isVerified) "LOW" else "CRITICAL",
                    hindiWarning = reasonHi,
                    englishWarning = reasonEn,
                    latencyMs = latencyMs
                )

                if (demoScenarioLabel != null) {
                    recordDemoMetric(
                        DemoMetricEntry(
                            scenarioTitle = demoScenarioLabel,
                            outcomeBadge = if (isVerified) "VERIFIED" else "FAKE BLOCKED",
                            isThreatBlocked = !isVerified,
                            latencyMs = latencyMs
                        )
                    )
                }

                if (preferences.value.autoSpeakAlerts) {
                    val spoken = if (lang == AppLanguage.HINDI) reasonHi else reasonEn
                    voiceEngine.speak(spoken, lang)
                }
                if (!isVerified) {
                    voiceEngine.vibrateEmergency()
                }
            } catch (e: TimeoutCancellationException) {
                val elapsed = SystemClock.elapsedRealtime() - startMs
                Log.e(TAG, "Screenshot verification timed out", e)
                val msg = if (lang == AppLanguage.HINDI) {
                    "AI जांच में समय समाप्त हो गया। कृपया इंटरनेट जांच कर फिर प्रयास करें।"
                } else {
                    "Gemini screenshot scan timed out. Please check connectivity and try again."
                }
                _screenshotState.value = ScreenshotUiState.Error(msg, elapsed)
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
            _smsState.value = SmsUiState.Analyzing
            val localHeuristic = SecurityParsers.evaluateSmsHeuristics(sender, trimmedMessage)

            try {
                val aiResult = geminiService.analyzeSms(
                    sender = sender,
                    message = trimmedMessage,
                    localFlags = localHeuristic.flags
                )
                val latencyMs = SystemClock.elapsedRealtime() - startMs
                val combinedScam = aiResult.isScam || localHeuristic.heuristicScore >= 0.70
                val combinedConfidence = maxOf(aiResult.confidence, localHeuristic.heuristicScore)

                val result = SmsUiState.Result(
                    isScam = combinedScam,
                    confidence = combinedConfidence,
                    senderId = sender.ifBlank { "Unknown" },
                    isDltValid = localHeuristic.isDltValid,
                    extractedUtr = localHeuristic.extractedUtr,
                    extractedAmount = localHeuristic.extractedAmount,
                    flags = aiResult.flags,
                    englishWarning = aiResult.englishWarning,
                    hindiWarning = aiResult.hindiWarning,
                    latencyMs = latencyMs,
                    usedGemini = true
                )
                _smsState.value = result

                repository.logRiskEvent(
                    eventType = if (combinedScam) "PHISHING_SMS_DETECTED" else "SMS_VERIFIED_SAFE",
                    riskScore = if (combinedScam) (combinedConfidence * 100).toInt().coerceIn(60, 99) else 10,
                    riskLevel = if (combinedScam) "CRITICAL" else "LOW",
                    hindiWarning = aiResult.hindiWarning,
                    englishWarning = aiResult.englishWarning,
                    latencyMs = latencyMs
                )

                if (demoScenarioLabel != null) {
                    recordDemoMetric(
                        DemoMetricEntry(
                            scenarioTitle = demoScenarioLabel,
                            outcomeBadge = if (combinedScam) "SCAM ${(combinedConfidence * 100).toInt()}%" else "SAFE",
                            isThreatBlocked = combinedScam,
                            latencyMs = latencyMs
                        )
                    )
                }

                if (preferences.value.autoSpeakAlerts) {
                    val spoken = if (lang == AppLanguage.HINDI) aiResult.hindiWarning else aiResult.englishWarning
                    voiceEngine.speak(spoken, lang)
                }
                if (combinedScam) {
                    voiceEngine.vibrateEmergency()
                }
            } catch (e: TimeoutCancellationException) {
                val elapsed = SystemClock.elapsedRealtime() - startMs
                Log.e(TAG, "SMS analysis timed out", e)
                _smsState.value = SmsUiState.Error(
                    if (lang == AppLanguage.HINDI) "AI जांच का समय समाप्त हो गया। कृपया फिर से प्रयास करें।"
                    else "Gemini SMS analysis timed out. Please try again.",
                    elapsed
                )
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
            voiceEngine = VoiceAlertEngine(appContext)
        ) as T
    }
}
