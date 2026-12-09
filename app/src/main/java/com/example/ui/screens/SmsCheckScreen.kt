package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AppLanguage
import com.example.domain.CapturedSmsPreview
import com.example.domain.SmsUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalVeriPayColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsCheckScreen(
    language: AppLanguage,
    senderInput: String,
    bodyInput: String,
    capturedSmsList: List<CapturedSmsPreview>,
    uiState: SmsUiState,
    onInputsChanged: (String, String) -> Unit,
    onAnalyzeClick: () -> Unit,
    onSpeakText: (String) -> Unit
) {
    val semantic = LocalVeriPayColors.current
    val isHindi = language == AppLanguage.HINDI

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isHindi) "संदिग्ध SMS और लिंक जांच" else "SMS Scam & DLT Analyzer",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = if (isHindi) {
                            "फर्जी बैंक KYC, बिजली कटौती या इनाम वाले संदेश पेस्ट करें — AI और DLT नियम तुरंत जांचेंगे।"
                        } else {
                            "Paste any suspicious bank SMS or pick a captured notification to validate TRAI DLT headers and detect smishing."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick-Load Sample & Captured Notifications
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isHindi) "सैंपल या हालिया संदेश चुनें:" else "Quick-Load Sample or Captured SMS:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                onInputsChanged(
                                    "+919876543210",
                                    "Dear user your SBI KYC expired today. Your account will be suspended. Click bit.ly/sbi-kyc-now to update."
                                )
                            },
                            label = { Text(if (isHindi) "नकली SBI KYC SMS" else "Fake SBI KYC SMS") },
                            modifier = Modifier.testTag("preset_fake_kyc_sms")
                        )
                        AssistChip(
                            onClick = {
                                onInputsChanged(
                                    "9811223344",
                                    "URGENT: Your electricity power will be disconnected tonight at 9:30 PM due to unpaid bill. Call officer & pay Rs 10 via tinyurl.com/elec-pay"
                                )
                            },
                            label = { Text(if (isHindi) "बिजली बिल धोखाधड़ी" else "Electricity Scam") },
                            modifier = Modifier.testTag("preset_electricity_sms")
                        )
                        AssistChip(
                            onClick = {
                                onInputsChanged(
                                    "VM-SBIUPI",
                                    "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 on 09-Dec-26 -SBI"
                                )
                            },
                            label = { Text(if (isHindi) "असली SBI अलर्ट" else "Genuine SBI Alert") },
                            modifier = Modifier.testTag("preset_genuine_sms")
                        )
                        capturedSmsList.take(3).forEach { captured ->
                            AssistChip(
                                onClick = { onInputsChanged(captured.sender, captured.text) },
                                label = { Text("Live: ${captured.sender.take(14)}") }
                            )
                        }
                    }
                }
            }

            // Sender & Message Inputs
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = senderInput,
                            onValueChange = { onInputsChanged(it, bodyInput) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sms_sender_input"),
                            label = {
                                Text(if (isHindi) "भेजने वाले का नंबर / ID (जैसे VM-SBIUPI)" else "Sender ID / Phone (e.g. VM-SBIUPI or +91...)")
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = bodyInput,
                            onValueChange = { onInputsChanged(senderInput, it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .testTag("sms_body_input"),
                            label = {
                                Text(if (isHindi) "SMS संदेश यहाँ पेस्ट करें" else "Paste SMS message text here")
                            },
                            shape = RoundedCornerShape(14.dp)
                        )

                        Button(
                            onClick = onAnalyzeClick,
                            enabled = bodyInput.isNotBlank() && uiState !is SmsUiState.Analyzing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .testTag("analyze_sms_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "AI से SMS जांचें" else "Analyze SMS with Gemini AI",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // Analysis Result
            item {
                when (uiState) {
                    SmsUiState.Idle -> Unit
                    SmsUiState.Analyzing -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 3.dp
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = if (isHindi) "DLT हेडर और Gemini AI से जांच जारी है..."
                                    else "Validating DLT header & running Gemini smishing check...",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    is SmsUiState.Result -> {
                        AnimatedVisibility(visible = true) {
                            SmsVerdictCard(
                                result = uiState,
                                isHindi = isHindi,
                                onSpeakAgain = {
                                    onSpeakText(if (isHindi) uiState.hindiWarning else uiState.englishWarning)
                                }
                            )
                        }
                    }
                    is SmsUiState.Error -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = semantic.dangerContainer)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Error,
                                    contentDescription = null,
                                    tint = semantic.danger
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = uiState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = semantic.onDangerContainer
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun SmsVerdictCard(
    result: SmsUiState.Result,
    isHindi: Boolean,
    onSpeakAgain: () -> Unit
) {
    val semantic = LocalVeriPayColors.current
    val accent = if (result.isScam) semantic.danger else semantic.safe
    val bg = if (result.isScam) semantic.dangerContainer else semantic.safeContainer
    val onBg = if (result.isScam) semantic.onDangerContainer else semantic.onSafeContainer
    val confidencePct = (result.confidence * 100).toInt().coerceIn(0, 100)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sms_verdict_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(2.dp, accent)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (result.isScam) Icons.Filled.GppBad else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (result.isScam) {
                            if (isHindi) "धोखाधड़ी / फर्जी SMS!" else "SCAM / PHISHING SMS DETECTED!"
                        } else {
                            if (isHindi) "सुरक्षित संदेश ✓" else "LOOKS SAFE / GENUINE ✓"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Confidence: $confidencePct% · ${result.latencyMs} ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isHindi) result.hindiWarning else result.englishWarning,
                    style = MaterialTheme.typography.titleMedium,
                    color = onBg
                )

                // Confidence bar
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isHindi) "DLT सेंडर जांच (${result.senderId})" else "DLT Sender Check (${result.senderId})",
                            style = MaterialTheme.typography.labelMedium,
                            color = onBg
                        )
                        Text(
                            text = if (result.isDltValid) "VALID DLT" else "NON-DLT",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (result.isDltValid) semantic.safe else semantic.danger
                        )
                    }
                    LinearProgressIndicator(
                        progress = { result.confidence.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = accent,
                        trackColor = Color.White.copy(alpha = 0.5f)
                    )
                }

                if (result.extractedUtr != null || result.extractedAmount != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            result.extractedAmount?.let {
                                Text(
                                    text = "₹${String.format("%.2f", it)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                                )
                            }
                            result.extractedUtr?.let {
                                Text(
                                    text = "UTR: $it",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                                )
                            }
                        }
                    }
                }

                if (result.flags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isHindi) "पकड़े गए खतरे के संकेत:" else "Detected Risk Flags:",
                            style = MaterialTheme.typography.labelLarge,
                            color = onBg
                        )
                        result.flags.forEach { flag ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Flag,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = flag,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onBg
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onSpeakAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sms_speak_again_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "चेतावनी फिर से सुनें" else "Speak Warning Again",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
