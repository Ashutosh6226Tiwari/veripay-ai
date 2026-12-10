package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppLanguage
import com.example.domain.CapturedSmsPreview
import com.example.domain.SmsUiState
import com.example.domain.SmsVerdictLevel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalVeriPayColors
import java.util.Locale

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

    val presets = listOf(
        Triple(
            if (isHindi) "फर्जी SBI KYC SMS" else "Fake SBI KYC SMS",
            "+919876543210",
            "Dear user your SBI KYC expired today. Account will be blocked in 2 hrs. Click bit.ly/sbi-kyc-now to update PAN."
        ),
        Triple(
            if (isHindi) "बिजली कटौती ठगी" else "Electricity Scam",
            "9820112233",
            "Urgent! Your electricity power will be disconnected tonight at 9:30 PM due to unpaid bill. Call officer 9820112233 immediately."
        ),
        Triple(
            if (isHindi) "असली SBI अलर्ट" else "Genuine SBI Alert",
            "VM-SBIUPI",
            "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 -SBI"
        )
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isHindi) "SMS धोखाधड़ी जांच (DLT + ML + AI)" else "Phishing SMS Analyzer",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = if (isHindi) {
                            "संदिग्ध बैंक या KYC मैसेज यहाँ पेस्ट करें। यह भारतीय DLT नियम, ऑन-डिवाइस TF-IDF ML मॉडल और वैकल्पिक Gemini से जांचता है।"
                        } else {
                            "Paste any suspicious bank, KYC, or refund SMS. Runs Indian DLT rules + trained TF-IDF Logistic Regression ML (with optional Gemini boost)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick-Fill Sample & Captured SMS Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isHindi) "एक टैप में नमूना भरें:" else "Quick-fill sample SMS:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { (label, sender, text) ->
                            AssistChip(
                                onClick = { onInputsChanged(sender, text) },
                                label = { Text(label) }
                            )
                        }
                        capturedSmsList.take(3).forEach { captured ->
                            AssistChip(
                                onClick = { onInputsChanged(captured.sender, captured.text) },
                                label = { Text("Live: ${captured.sender}") }
                            )
                        }
                    }
                }
            }

            // Sender + Message Inputs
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
                                Text(if (isHindi) "सेंडर ID या नंबर (जैसे VM-SBIUPI या +91...)" else "Sender ID or Number (e.g. VM-SBIUPI or +91...)")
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
                            Icon(Icons.Filled.Search, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "ML + DLT से SMS जांचें" else "Analyze SMS (ML + DLT)",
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
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = if (isHindi) "DLT और ML मॉडल से SMS जांचा जा रहा है..." else "Checking Indian DLT rules & ML scam signals...",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                    }
                    is SmsUiState.Result -> {
                        SmsVerdictCard(
                            result = uiState,
                            isHindi = isHindi,
                            onSpeakAgain = {
                                onSpeakText(if (isHindi) uiState.hindiWarning else uiState.englishWarning)
                            }
                        )
                    }
                    is SmsUiState.Error -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = semantic.dangerContainer)
                        ) {
                            Text(
                                text = uiState.message,
                                color = semantic.onDangerContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmsVerdictCard(
    result: SmsUiState.Result,
    isHindi: Boolean,
    onSpeakAgain: () -> Unit
) {
    val semantic = LocalVeriPayColors.current
    val accent = when (result.verdictLevel) {
        SmsVerdictLevel.SCAM -> semantic.danger
        SmsVerdictLevel.POSSIBLE_SCAM -> semantic.caution
        SmsVerdictLevel.SAFE -> semantic.safe
    }
    val bg = when (result.verdictLevel) {
        SmsVerdictLevel.SCAM -> semantic.dangerContainer
        SmsVerdictLevel.POSSIBLE_SCAM -> semantic.cautionContainer
        SmsVerdictLevel.SAFE -> semantic.safeContainer
    }
    val onBg = when (result.verdictLevel) {
        SmsVerdictLevel.SCAM -> semantic.onDangerContainer
        SmsVerdictLevel.POSSIBLE_SCAM -> semantic.onCautionContainer
        SmsVerdictLevel.SAFE -> semantic.onSafeContainer
    }
    val headerIcon = when (result.verdictLevel) {
        SmsVerdictLevel.SCAM -> Icons.Filled.GppBad
        SmsVerdictLevel.POSSIBLE_SCAM -> Icons.Filled.Warning
        SmsVerdictLevel.SAFE -> Icons.Filled.VerifiedUser
    }
    val headerTitle = when (result.verdictLevel) {
        SmsVerdictLevel.SCAM -> if (isHindi) "धोखाधड़ी संदेश (SCAM SMS)" else "PHISHING / SCAM SMS"
        SmsVerdictLevel.POSSIBLE_SCAM -> if (isHindi) "संभावित धोखाधड़ी (POSSIBLE SCAM)" else "POSSIBLE SCAM — CAUTION"
        SmsVerdictLevel.SAFE -> if (isHindi) "सुरक्षित संदेश (SAFE SMS)" else "GENUINE / SAFE SMS"
    }
    val confidencePercent = (result.confidence * 100).toInt().coerceIn(0, 100)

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
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = headerIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "${result.verdictSource} · $confidencePercent% · ${result.latencyMs} ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Source pill & optional live second-opinion spinner
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.16f),
                        modifier = Modifier.testTag("sms_verdict_source_badge")
                    ) {
                        Text(
                            text = result.verdictSource,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = result.isFetchingSecondOpinion,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.testTag("sms_second_opinion_progress")
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = accent
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "AI दूसरी राय ली जा रही है…" else "Getting AI second opinion…",
                                style = MaterialTheme.typography.labelSmall,
                                color = onBg
                            )
                        }
                    }
                }

                Text(
                    text = if (isHindi) result.hindiWarning else result.englishWarning,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = onBg
                )

                val disagreementText = if (isHindi) result.disagreementNoteHindi else result.disagreementNoteEnglish
                AnimatedVisibility(
                    visible = !disagreementText.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = semantic.caution.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, semantic.caution),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_disagreement_note")
                    ) {
                        Text(
                            text = disagreementText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = semantic.onCautionContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (!result.escalationReason.isNullOrBlank() && (result.usedGemini || result.isFetchingSecondOpinion)) {
                    Text(
                        text = if (isHindi) {
                            "दूसरी राय का कारण: ${result.escalationReason}"
                        } else {
                            "Second-opinion trigger: ${result.escalationReason}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = onBg.copy(alpha = 0.8f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isHindi) "जोखिम विश्वास (Confidence)" else "Detection Confidence",
                            style = MaterialTheme.typography.labelMedium,
                            color = onBg
                        )
                        Text(
                            text = "${if (result.isDltValid) "VALID DLT" else "NON-DLT"} · ${result.senderId}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = onBg
                        )
                    }
                    LinearProgressIndicator(
                        progress = { result.confidence.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                    )
                }

                if (result.extractedUtr != null || result.extractedAmount != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            result.extractedAmount?.let {
                                Text(
                                    text = "₹${String.format(Locale.US, "%.2f", it)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                                )
                            }
                            result.extractedUtr?.let {
                                Text(
                                    text = "UTR $it",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                                )
                            }
                        }
                    }
                }

                if (result.mlProbability != null || result.topFeatures.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            result.mlProbability?.let { prob ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isHindi) "TF-IDF + LogReg ML स्कोर" else "TF-IDF + LogReg ML Score",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${(prob * 100).toInt()}% scam risk",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (prob >= 0.5) semantic.danger else semantic.safe
                                    )
                                }
                            }
                            if (result.topFeatures.isNotEmpty()) {
                                Text(
                                    text = if (isHindi) "मुख्य ML संकेत (Top n-grams):" else "Top ML Risk Tokens:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    result.topFeatures.forEach { token ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = accent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = token,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = accent,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (result.flags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isHindi) "पहचाने गए जोखिम संकेत:" else "Detected Risk Flags:",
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
                        contentDescription = stringResource(R.string.cd_speak_again)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isHindi) "चेतावनी फिर से सुनें" else "Speak Warning Again")
                }
            }
        }
    }
}
