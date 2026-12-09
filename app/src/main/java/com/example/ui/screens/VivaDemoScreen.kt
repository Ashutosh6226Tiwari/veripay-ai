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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SmsFailed
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.RiskEventEntity
import com.example.domain.AppLanguage
import com.example.domain.DemoMetricEntry
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalVeriPayColors

@Composable
fun VivaDemoScreen(
    language: AppLanguage,
    demoMetrics: List<DemoMetricEntry>,
    riskEvents: List<RiskEventEntity>,
    verifiedCreditsCount: Int,
    onSimulateGenuineCredit: () -> Unit,
    onSimulateFakeScreenshot: () -> Unit,
    onSimulateCallCollectScam: () -> Unit,
    onSimulatePhishingSms: () -> Unit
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
