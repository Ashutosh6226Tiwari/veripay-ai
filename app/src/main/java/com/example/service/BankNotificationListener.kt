package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.local.BankAlertEntity
import com.example.data.local.VeriPayDatabase
import com.example.data.local.VeriPayRepository
import com.example.domain.CapturedSmsPreview
import com.example.domain.SecurityParsers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

sealed interface LiveShieldNotificationEvent {
    data class VerifiedBankCredit(val alert: BankAlertEntity) : LiveShieldNotificationEvent
    data class SuspiciousNotification(val preview: CapturedSmsPreview) : LiveShieldNotificationEvent
}

object NotificationEventBus {
    private val _events = MutableSharedFlow<LiveShieldNotificationEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<LiveShieldNotificationEvent> = _events.asSharedFlow()

    fun tryEmit(event: LiveShieldNotificationEvent) {
        _events.tryEmit(event)
    }
}

class BankNotificationListener : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "BankNotificationShield"
        private val MONITORED_PACKAGE_HINTS = listOf(
            "messaging",
            "mms",
            "sms",
            "google.android.apps.nbu.paisa.user", // GPay
            "phonepe",
            "paytm",
            "bhim",
            "upi",
            "bank",
            "sbi",
            "hdfc",
            "icici",
            "axis"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName.orEmpty().lowercase()
        if (pkg == packageName.lowercase()) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val body = bigText.ifBlank {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        }
        if (body.isBlank()) return

        val isRelevantPackage = MONITORED_PACKAGE_HINTS.any { pkg.contains(it) }
        val lowerBody = body.lowercase()
        val mentionsPaymentOrBank = lowerBody.contains("upi") ||
            lowerBody.contains("credited") ||
            lowerBody.contains("kyc") ||
            lowerBody.contains("rs.") ||
            lowerBody.contains("rs ") ||
            lowerBody.contains("₹") ||
            lowerBody.contains("inr")

        if (!isRelevantPackage && !mentionsPaymentOrBank) return

        Log.d(TAG, "Captured notification from $pkg (sender=$title)")

        serviceScope.launch {
            val db = VeriPayDatabase.getInstance(applicationContext)
            val repo = VeriPayRepository(db.veriPayDao())

            if (SecurityParsers.isLikelyBankCreditNotification(title, body)) {
                val amount = SecurityParsers.extractAmount(body) ?: return@launch
                val utr = SecurityParsers.extractUtr(body) ?: "LIVE${System.currentTimeMillis().toString().takeLast(8)}"
                val alert = BankAlertEntity(
                    utrNumber = utr,
                    amount = amount,
                    senderHeader = title.ifBlank { pkg.substringAfterLast('.').uppercase() },
                    payerName = "UPI Customer",
                    rawText = body,
                    receivedAt = System.currentTimeMillis()
                )
                repo.insertBankAlert(alert)
                repo.logRiskEvent(
                    eventType = "LIVE_BANK_CREDIT",
                    riskScore = 0,
                    riskLevel = "LOW",
                    hindiWarning = SecurityParsers.formatRupeesSpeechHindi(amount),
                    englishWarning = SecurityParsers.formatRupeesSpeechEnglish(amount),
                    latencyMs = 45L
                )
                NotificationEventBus.tryEmit(LiveShieldNotificationEvent.VerifiedBankCredit(alert))
            } else {
                val heuristic = SecurityParsers.evaluateSmsHeuristics(title, body)
                if (heuristic.flags.isNotEmpty() || lowerBody.contains("collect") || lowerBody.contains("kyc")) {
                    NotificationEventBus.tryEmit(
                        LiveShieldNotificationEvent.SuspiciousNotification(
                            CapturedSmsPreview(
                                sender = title.ifBlank { pkg.substringAfterLast('.') },
                                text = body,
                                receivedAt = System.currentTimeMillis()
                            )
                        )
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
