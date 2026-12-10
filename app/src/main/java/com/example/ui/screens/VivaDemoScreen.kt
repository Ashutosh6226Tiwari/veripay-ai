package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SmsFailed
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.RiskEventEntity
import com.example.domain.AnalysisEngineMode
import com.example.domain.AppLanguage
import com.example.domain.DemoMetricEntry
import com.example.domain.MlModelMetadata
import com.example.domain.ServerHealthState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalVeriPayColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VivaDemoScreen(
    language: AppLanguage,
    demoMetrics: List<DemoMetricEntry>,
    riskEvents: List<RiskEventEntity>,
    verifiedCreditsCount: Int,
    onSimulateGenuineCredit: () -> Unit,
    onSimulateFakeScreenshot: () -> Unit,
    onSimulateCallCollectScam: () -> Unit,
    onSimulatePhishingSms: () -> Unit,
    engineMode: AnalysisEngineMode = AnalysisEngineMode.HYBRID_ML_GEMINI,
    fastApiBaseUrl: String = "http://10.0.2.2:8000",
    mlModelMetadata: MlModelMetadata = MlModelMetadata(),
    serverHealthState: ServerHealthState = ServerHealthState.Idle,
    onEngineModeSelected: (AnalysisEngineMode) -> Unit = {},
    onFastApiBaseUrlSaved: (String) -> Unit = {},
    onTestServerConnection: (String) -> Unit = {}
) {
    val semantic = LocalVeriPayColors.current
    val isHindi = language == AppLanguage.HINDI

    val avgLatencyMs = rememberAvgLatency(demoMetrics, riskEvents)
    val threatsCaught = riskEvents.count { it.riskLevel == "CRITICAL" || it.riskLevel == "MEDIUM" }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = if (isHindi) "विवा डेमो सिम्युलेटर (4 Live Scenarios)" else "Viva Demo Simulator",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (isHindi) {
                                    "लाइव बैंक ट्रांसफर के बिना चारों असली सुरक्षा परिदृश्य 1 टैप में दिखाएं।"
                                } else {
                                    "Demonstrate all 4 attack & verification scenarios reliably in 1 tap with live millisecond latency."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Analysis Engine & Trained ML Model Card
            item {
                var urlDraft by remember { mutableStateOf(fastApiBaseUrl) }
                LaunchedEffect(fastApiBaseUrl) {
                    if (urlDraft != fastApiBaseUrl) {
                        urlDraft = fastApiBaseUrl
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analysis_engine_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isHindi) "विश्लेषण इंजन (ML + OCR + AI)" else "Analysis Engine (ML + OCR + AI)",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (isHindi) {
                                        "ऑन-डिवाइस TF-IDF ML और ML Kit OCR हमेशा तैयार हैं; वैकल्पिक Gemini या FastAPI चुनें।"
                                    } else {
                                        "On-device TF-IDF ML & ML Kit OCR always run offline; switch boost engine anytime."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = engineMode == AnalysisEngineMode.HYBRID_ML_GEMINI,
                                onClick = { onEngineModeSelected(AnalysisEngineMode.HYBRID_ML_GEMINI) },
                                label = { Text(if (isHindi) "हाइब्रिड (ML + Gemini)" else "Hybrid (ML + Gemini)") },
                                modifier = Modifier.testTag("engine_mode_hybrid")
                            )
                            FilterChip(
                                selected = engineMode == AnalysisEngineMode.LOCAL_ML_ONLY,
                                onClick = { onEngineModeSelected(AnalysisEngineMode.LOCAL_ML_ONLY) },
                                label = { Text(if (isHindi) "ऑफ़लाइन ML" else "Offline ML Only") },
                                modifier = Modifier.testTag("engine_mode_local_ml")
                            )
                            FilterChip(
                                selected = engineMode == AnalysisEngineMode.FASTAPI_SERVER,
                                onClick = { onEngineModeSelected(AnalysisEngineMode.FASTAPI_SERVER) },
                                label = { Text(if (isHindi) "FastAPI सर्वर" else "FastAPI Server") },
                                modifier = Modifier.testTag("engine_mode_fastapi")
                            )
                        }

                        if (mlModelMetadata.vocabularySize > 0) {
                            val boxColor = if (mlModelMetadata.provisional) {
                                semantic.caution.copy(alpha = 0.12f)
                            } else {
                                semantic.safe.copy(alpha = 0.10f)
                            }
                            val textTint = if (mlModelMetadata.provisional) semantic.caution else semantic.safe
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = boxColor,
                                border = BorderStroke(1.dp, textTint.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ml_model_provenance_box")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Smishing ML · ${mlModelMetadata.backend}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = textTint
                                        )
                                        if (mlModelMetadata.provisional) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = semantic.caution,
                                                modifier = Modifier.testTag("ml_provisional_badge")
                                            ) {
                                                Text(
                                                    text = "PROVISIONAL",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFamily,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%d synthetic SMS · %d n-grams · Full F1 %.1f%% · Hard F1 %.1f%% · Thr %.2f",
                                            mlModelMetadata.datasetSize,
                                            mlModelMetadata.vocabularySize,
                                            mlModelMetadata.f1Score * 100.0,
                                            mlModelMetadata.hardF1Score * 100.0,
                                            mlModelMetadata.threshold
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (mlModelMetadata.provisional) {
                                            "Synthetic benchmark only (not real-world accuracy). Provisional fallback weights — rerun ml/train_smishing.py with scikit-learn before reporting."
                                        } else {
                                            "Synthetic benchmark only — test metrics do not represent real-world accuracy."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (engineMode == AnalysisEngineMode.FASTAPI_SERVER) {
                            OutlinedTextField(
                                value = urlDraft,
                                onValueChange = { urlDraft = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("fastapi_url_input"),
                                label = {
                                    Text(if (isHindi) "FastAPI सर्वर URL (जैसे http://10.0.2.2:8000)" else "FastAPI Server URL (e.g. http://10.0.2.2:8000)")
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onFastApiBaseUrlSaved(urlDraft) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("fastapi_save_url_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (isHindi) "URL सहेजें" else "Save URL")
                                }
                                Button(
                                    onClick = { onTestServerConnection(urlDraft) },
                                    enabled = serverHealthState !is ServerHealthState.Checking,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("fastapi_test_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    if (serverHealthState is ServerHealthState.Checking) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Text(if (isHindi) "कनेक्शन जांचें" else "Test Server")
                                    }
                                }
                            }

                            when (serverHealthState) {
                                ServerHealthState.Idle -> Unit
                                ServerHealthState.Checking -> {
                                    Text(
                                        text = if (isHindi) "FastAPI सर्वर से जुड़ रहे हैं..." else "Checking FastAPI /health endpoint...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                is ServerHealthState.Connected -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudDone,
                                            contentDescription = null,
                                            tint = semantic.safe,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val ocrLabel = if (serverHealthState.paddleOcrReady) "PaddleOCR Ready" else "OCR Fallback"
                                        val f1Text = serverHealthState.modelF1?.let {
                                            String.format(Locale.US, " · F1 %.1f%%", it * 100.0)
                                        }.orEmpty()
                                        Text(
                                            text = "Connected · $ocrLabel$f1Text",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                            color = semantic.safe
                                        )
                                    }
                                }
                                is ServerHealthState.Unreachable -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudOff,
                                            contentDescription = null,
                                            tint = semantic.danger,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Offline (${serverHealthState.reason}) — auto-fallback to On-Device ML",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = semantic.danger
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Button 1: Simulate Genuine Merchant Credit
            item {
                DemoScenarioCard(
                    number = "01",
                    title = if (isHindi) "असली दुकानदार क्रेडिट (₹500)" else "Simulate Genuine Merchant Credit",
                    description = if (isHindi) {
                        "VM-SBIUPI से ₹500 (UTR 412345678901) लेजर में दर्ज करें और हिंदी आवाज़ में घोषणा सुनें।"
                    } else {
                        "Ingests VM-SBIUPI alert for ₹500 (UTR 412345678901) into local ledger & speaks Hindi credit confirmation."
                    },
                    icon = Icons.Filled.AccountBalanceWallet,
                    accent = semantic.safe,
                    testTag = "demo_btn_genuine_credit",
                    onTrigger = onSimulateGenuineCredit
                )
            }

            // Button 2: Simulate Fake Screenshot Attack
            item {
                DemoScenarioCard(
                    number = "02",
                    title = if (isHindi) "नकली स्क्रीनशॉट हमला (Fake UTR)" else "Simulate Fake Screenshot Attack",
                    description = if (isHindi) {
                        "गलत UTR (432198765999) वाला नकली भुगतान स्क्रीनशॉट Gemini AI से जांचकर लाल अलार्म बजाएं।"
                    } else {
                        "Loads bundled doctored ₹500 screenshot with fake UTR, runs Gemini Vision check & fires red fraud alert."
                    },
                    icon = Icons.Filled.DocumentScanner,
                    accent = semantic.danger,
                    testTag = "demo_btn_fake_screenshot",
                    onTrigger = onSimulateFakeScreenshot
                )
            }

            // Button 3: Simulate Active Call + UPI Collect Scam
            item {
                DemoScenarioCard(
                    number = "03",
                    title = if (isHindi) "कॉल + AnyDesk + UPI Collect ठगी" else "Simulate Active Call + UPI Collect Scam",
                    description = if (isHindi) {
                        "कॉल (+45) + AnyDesk (+50) + Collect (+35) + Scam VPA (+40) के साथ फुल-स्क्रीन लाल चेतावनी खोलें।"
                    } else {
                        "Triggers Context Risk Engine (Score 100/100 CRITICAL) and launches full-screen pulsing emergency overlay + Hindi TTS."
                    },
                    icon = Icons.Filled.PhonelinkLock,
                    accent = semantic.danger,
                    testTag = "demo_btn_call_collect_scam",
                    onTrigger = onSimulateCallCollectScam
                )
            }

            // Button 4: Simulate Phishing KYC SMS
            item {
                DemoScenarioCard(
                    number = "04",
                    title = if (isHindi) "फर्जी SBI KYC फिशिंग SMS" else "Simulate Phishing KYC SMS",
                    description = if (isHindi) {
                        "व्यक्तिगत नंबर (+919876543210) और bit.ly लिंक वाले नकली KYC मैसेज को Gemini AI से पकड़ें।"
                    } else {
                        "Analyzes a spoofed 10-digit sender KYC expiry SMS with shortened URL via Indian DLT rules + Gemini AI."
                    },
                    icon = Icons.Filled.SmsFailed,
                    accent = semantic.caution,
                    testTag = "demo_btn_phishing_sms",
                    onTrigger = onSimulatePhishingSms
                )
            }

            // Live Latency & Accuracy Metrics Footer
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("viva_metrics_footer"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "लाइव लेटेंसी और सटीकता मेट्रिक्स" else "Latency & Accuracy Metrics",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                modifier = Modifier.weight(1f),
                                label = if (isHindi) "औसत लेटेंसी" else "Avg Latency",
                                value = if (avgLatencyMs > 0) "${avgLatencyMs} ms" else "—",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            MetricTile(
                                modifier = Modifier.weight(1f),
                                label = if (isHindi) "सत्यापित UTR" else "Verified UTRs",
                                value = "$verifiedCreditsCount",
                                tint = semantic.safe
                            )
                            MetricTile(
                                modifier = Modifier.weight(1f),
                                label = if (isHindi) "खतरे रोके गए" else "Threats Caught",
                                value = "$threatsCaught",
                                tint = semantic.danger
                            )
                        }
                    }
                }
            }

            if (demoMetrics.isNotEmpty()) {
                item {
                    Text(
                        text = if (isHindi) "हाल के परीक्षण परिणाम (ms)" else "Recent Scenario Benchmarks (ms)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(demoMetrics) { metric ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = metric.scenarioTitle,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = metric.outcomeBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = if (metric.isThreatBlocked) semantic.danger else semantic.safe
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    text = "${metric.latencyMs} ms",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
private fun DemoScenarioCard(
    number: String,
    title: String,
    description: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onTrigger: () -> Unit
) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = number,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accent
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onTrigger,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag(testTag),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Run Scenario $number",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    tint: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.10f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = tint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun rememberAvgLatency(
    demoMetrics: List<DemoMetricEntry>,
    riskEvents: List<RiskEventEntity>
): Long {
    val samples = demoMetrics.map { it.latencyMs }.filter { it > 0 }
        .ifEmpty { riskEvents.map { it.latencyMs }.filter { it > 0 } }
    return if (samples.isEmpty()) 0L else samples.average().toLong()
}
