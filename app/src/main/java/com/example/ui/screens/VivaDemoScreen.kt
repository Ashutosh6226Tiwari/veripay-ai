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
import androidx.compose.material.icons.filled.PhoneInTalk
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

    val blockedThreatsCount = riskEvents.count { it.riskLevel.equals("CRITICAL", ignoreCase = true) }
    val avgLatencyMs = if (demoMetrics.isNotEmpty()) {
        demoMetrics.map { it.latencyMs }.average().toLong()
    } else {
        riskEvents.mapNotNull { if (it.latencyMs > 0) it.latencyMs else null }
            .takeIf { it.isNotEmpty() }?.average()?.toLong() ?: 0L
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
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
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = if (isHindi) "वाइवा डेमो सिम्युलेटर (4 लाइव टेस्ट)" else "Viva Demo Simulator",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (isHindi) {
                                    "बिना असली बैंक ट्रांसफर के सभी 4 हमलों व सुरक्षा अलर्ट का 1-टैप लाइव प्रदर्शन करें।"
                                } else {
                                    "1-tap evaluation triggers demonstrating all 4 attack & protection scenarios with live latency metrics."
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
                    stepNumber = "01",
                    title = if (isHindi) "असली ₹500 बैंक अलर्ट सिमुलेट करें" else "Simulate Genuine Merchant Credit",
                    description = if (isHindi) {
                        "VM-SBIUPI से ₹500 (UTR 412345678901) लेजर में जोड़ता है और हिंदी में बोलता है।"
                    } else {
                        "Ingests VM-SBIUPI ₹500 alert (UTR 412345678901) into Room ledger & speaks Hindi confirmation."
                    },
                    icon = Icons.Filled.AccountBalanceWallet,
                    accentColor = semantic.safe,
                    testTag = "viva_demo_genuine_credit_btn",
                    onTrigger = onSimulateGenuineCredit
                )
            }

            // Button 2: Simulate Fake Screenshot Attack
            item {
                DemoScenarioCard(
                    stepNumber = "02",
                    title = if (isHindi) "नकली स्क्रीनशॉट हमले का टेस्ट" else "Simulate Fake Screenshot Attack",
                    description = if (isHindi) {
                        "नकली रसीद (UTR 432198765999) पर Gemini Vision OCR चलाता है और लाल धोखाधड़ी अलार्म बजाता है।"
                    } else {
                        "Loads bundled fake payment receipt (UTR 432198765999), runs Gemini OCR + UTR mismatch alarm."
                    },
                    icon = Icons.Filled.DocumentScanner,
                    accentColor = semantic.danger,
                    testTag = "viva_demo_fake_screenshot_btn",
                    onTrigger = onSimulateFakeScreenshot
                )
            }

            // Button 3: Simulate Active Call + UPI Collect Scam
            item {
                DemoScenarioCard(
                    stepNumber = "03",
                    title = if (isHindi) "सक्रिय कॉल + AnyDesk + Collect स्कैम" else "Simulate Active Call + UPI Collect Scam",
                    description = if (isHindi) {
                        "कॉल + AnyDesk + ₹4999 refund@okaxis Collect पर फुल-स्क्रीन लाल चेतावनी और वाइब्रेशन चलाता है।"
                    } else {
                        "Triggers Context Risk Engine (Call + AnyDesk + Collect ₹4999 to refund@okaxis) → Full-screen red alert."
                    },
                    icon = Icons.Filled.PhoneInTalk,
                    accentColor = semantic.danger,
                    testTag = "viva_demo_call_collect_btn",
                    onTrigger = onSimulateCallCollectScam
                )
            }

            // Button 4: Simulate Phishing KYC SMS
            item {
                DemoScenarioCard(
                    stepNumber = "04",
                    title = if (isHindi) "फर्जी SBI KYC फिशिंग SMS टेस्ट" else "Simulate Phishing KYC SMS",
                    description = if (isHindi) {
                        "+919876543210 से आए फर्जी KYC लिंक की DLT व Gemini AI जांच और हिंदी चेतावनी।"
                    } else {
                        "Tests spoofed 10-digit +919876543210 SBI KYC link against DLT rules & Gemini smishing NLP."
                    },
                    icon = Icons.Filled.SmsFailed,
                    accentColor = semantic.caution,
                    testTag = "viva_demo_phishing_sms_btn",
                    onTrigger = onSimulatePhishingSms
                )
            }

            // Live Latency & Accuracy Metrics Footer
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("viva_metrics_footer"),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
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
                                text = if (isHindi) "लाइव लेटेंसी व सुरक्षा मेट्रिक्स" else "Live Latency & Evaluation Metrics",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricTile(
                                modifier = Modifier.weight(1f),
                                value = if (avgLatencyMs > 0) "${avgLatencyMs}ms" else "--",
                                label = if (isHindi) "औसत समय" else "Avg Latency"
                            )
                            MetricTile(
                                modifier = Modifier.weight(1f),
                                value = "$verifiedCreditsCount",
                                label = if (isHindi) "सत्यापित UTR" else "Verified UTRs"
                            )
                            MetricTile(
                                modifier = Modifier.weight(1f),
                                value = "$blockedThreatsCount",
                                label = if (isHindi) "ब्लॉक स्कैम" else "Threats Caught"
                            )
                        }
                    }
                }
            }

            if (demoMetrics.isNotEmpty()) {
                item {
                    Text(
                        text = if (isHindi) "टेस्ट रन लॉग (मिलीसेकंड):" else "Recent Demo Run Benchmarks:",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(demoMetrics) { metric ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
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
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${metric.latencyMs} ms",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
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
    stepNumber: String,
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    onTrigger: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = stepNumber,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor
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
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Run Scenario $stepNumber",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier,
    value: String,
    label: String
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
