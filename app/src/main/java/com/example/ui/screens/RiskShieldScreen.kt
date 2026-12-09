package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddModerator
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ScamVpaEntity
import com.example.domain.AppLanguage
import com.example.domain.ContextRiskResult
import com.example.domain.DeviceContextSnapshot
import com.example.domain.RiskLevel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalVeriPayColors

@Composable
fun RiskShieldScreen(
    language: AppLanguage,
    deviceContext: DeviceContextSnapshot,
    latestRiskResult: ContextRiskResult?,
    scamVpas: List<ScamVpaEntity>,
    onRefreshDeviceContext: () -> Unit,
    onEvaluateRisk: (Boolean, String?, String, Double, String) -> Unit,
    onReportNewScamVpa: (String) -> Unit
) {
    val semantic = LocalVeriPayColors.current
    val isHindi = language == AppLanguage.HINDI

    var payeeVpa by remember { mutableStateOf("refund@okaxis") }
    var amountText by remember { mutableStateOf("4999") }
    var upiAction by remember { mutableStateOf("COLLECT_REQUEST") }
    var simulateCall by remember { mutableStateOf(false) }
    var simulateAnyDesk by remember { mutableStateOf(false) }
    var newScamVpaInput by remember { mutableStateOf("") }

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
                        text = if (isHindi) "कॉल + स्क्रीन शेयर सुरक्षा (Context Risk)" else "Elderly Context Risk Shield",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = if (isHindi) {
                            "सक्रिय कॉल (+45), रिमोट ऐप (+50), UPI Collect (+35) और संदिग्ध UPI ID (+40) की लाइव जांच।"
                        } else {
                            "Weighted social-engineering detector: Active Call (+45), Remote App (+50), Collect Request (+35), Scam VPA (+40)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Real Native OS Telemetry Card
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "लाइव फ़ोन स्थिति (Real OS Signals)" else "Live Native OS Telemetry",
                                style = MaterialTheme.typography.titleMedium
                            )
                            IconButton(
                                onClick = onRefreshDeviceContext,
                                modifier = Modifier.testTag("refresh_device_context_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = if (isHindi) "स्थिति ताज़ा करें" else "Refresh device signals"
                                )
                            }
                        }

                        SignalRow(
                            icon = Icons.Filled.Call,
                            title = if (isHindi) "सक्रिय कॉल / WhatsApp VoIP कॉल" else "Active Cellular / VoIP Call",
                            status = if (deviceContext.isOnAnyCall) {
                                if (isHindi) "कॉल चालू है (+45 जोखिम)" else "ON CALL (+45 risk)"
                            } else {
                                if (isHindi) "कोई कॉल नहीं (सुरक्षित)" else "Idle (Safe)"
                            },
                            isAlert = deviceContext.isOnAnyCall
                        )

                        SignalRow(
                            icon = Icons.Filled.PhonelinkLock,
                            title = if (isHindi) "स्क्रीन शेयरिंग ऐप (AnyDesk / TeamViewer)" else "Remote-Access Apps Installed",
                            status = if (deviceContext.detectedRemoteApps.isNotEmpty()) {
                                deviceContext.detectedRemoteApps.joinToString { it.displayName }
                            } else {
                                if (isHindi) "कोई संदिग्ध ऐप नहीं मिला" else "None detected"
                            },
                            isAlert = deviceContext.detectedRemoteApps.isNotEmpty()
                        )
                    }
                }
            }

            // Interactive Context Risk Evaluator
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
                        Text(
                            text = if (isHindi) "UPI भुगतान से पहले जोखिम जांचें" else "Check UPI Request Before Approving",
                            style = MaterialTheme.typography.titleMedium
                        )

                        OutlinedTextField(
                            value = payeeVpa,
                            onValueChange = { payeeVpa = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("risk_vpa_input"),
                            label = { Text(if (isHindi) "सामने वाले की UPI ID (VPA)" else "Payee / Requester UPI ID (VPA)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("risk_amount_input"),
                            label = { Text(if (isHindi) "राशि (₹)" else "Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = upiAction == "COLLECT_REQUEST",
                                onClick = { upiAction = "COLLECT_REQUEST" },
                                label = {
                                    Text(if (isHindi) "Collect Request (+35)" else "Collect Request (+35)")
                                }
                            )
                            FilterChip(
                                selected = upiAction == "DIRECT_PAY",
                                onClick = { upiAction = "DIRECT_PAY" },
                                label = {
                                    Text(if (isHindi) "सीधा भुगतान (Pay)" else "Direct Pay")
                                }
                            )
                        }

                        // Optional test toggles for live demonstration without making a real call
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "सक्रिय कॉल मानकर जांचें (+45)" else "Simulate Active Call (+45)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = simulateCall,
                                onCheckedChange = { simulateCall = it },
                                modifier = Modifier.testTag("simulate_call_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "AnyDesk सक्रिय मानकर जांचें (+50)" else "Simulate AnyDesk Active (+50)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = simulateAnyDesk,
                                onCheckedChange = { simulateAnyDesk = it },
                                modifier = Modifier.testTag("simulate_anydesk_switch")
                            )
                        }

                        Button(
                            onClick = {
                                val effectiveCall = deviceContext.isOnAnyCall || simulateCall
                                val effectiveRemote = when {
                                    deviceContext.primaryRemoteApp != null -> deviceContext.primaryRemoteApp?.displayName
                                    simulateAnyDesk -> "AnyDesk (Simulated)"
                                    else -> null
                                }
                                val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
                                onEvaluateRisk(
                                    effectiveCall,
                                    effectiveRemote,
                                    upiAction,
                                    parsedAmount,
                                    payeeVpa
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .testTag("evaluate_context_risk_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = semantic.danger)
                        ) {
                            Icon(Icons.Filled.Shield, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "जोखिम स्कोर जांचें (0–100)" else "Check Risk Score (0–100)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // Latest Risk Result Card
            if (latestRiskResult != null) {
                item {
                    val (bg, fg, border) = when (latestRiskResult.riskLevel) {
                        RiskLevel.CRITICAL -> Triple(semantic.dangerContainer, semantic.onDangerContainer, semantic.danger)
                        RiskLevel.MEDIUM -> Triple(semantic.cautionContainer, semantic.onCautionContainer, semantic.caution)
                        RiskLevel.LOW -> Triple(semantic.safeContainer, semantic.onSafeContainer, semantic.safe)
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("context_risk_result_card"),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = bg),
                        border = BorderStroke(1.5.dp, border)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "SCORE ${latestRiskResult.riskScore}/100 · ${latestRiskResult.riskLevel.name}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = fg
                                )
                                Text(
                                    text = "${latestRiskResult.latencyMs} ms",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = fg
                                )
                            }
                            Text(
                                text = if (isHindi) latestRiskResult.hindiWarning else latestRiskResult.englishWarning,
                                style = MaterialTheme.typography.bodyMedium,
                                color = fg
                            )
                        }
                    }
                }
            }

            // Report & View Known Scam VPAs
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isHindi) "नई धोखाधड़ी UPI ID रिपोर्ट करें" else "Report Fraudulent UPI ID",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newScamVpaInput,
                                onValueChange = { newScamVpaInput = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_scam_vpa_input"),
                                placeholder = { Text("scammer@okaxis") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            OutlinedButton(
                                onClick = {
                                    if (newScamVpaInput.contains("@")) {
                                        onReportNewScamVpa(newScamVpaInput)
                                        newScamVpaInput = ""
                                    }
                                },
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("report_scam_vpa_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Filled.AddModerator, contentDescription = null)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = if (isHindi) "ब्लॉक की गई धोखाधड़ी UPI IDs (${scamVpas.size})" else "Known Scam VPA Registry (${scamVpas.size})",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            items(scamVpas, key = { it.vpa }) { scam ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Block,
                            contentDescription = null,
                            tint = semantic.danger,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = scam.vpa,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = scam.category,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = semantic.dangerContainer
                        ) {
                            Text(
                                text = "${scam.reportCount} reports",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = semantic.onDangerContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun SignalRow(
    icon: ImageVector,
    title: String,
    status: String,
    isAlert: Boolean
) {
    val semantic = LocalVeriPayColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isAlert) semantic.dangerContainer else semantic.safeContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isAlert) semantic.danger else semantic.safe,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isAlert) semantic.onDangerContainer else semantic.onSafeContainer
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isAlert) semantic.onDangerContainer else semantic.onSafeContainer
                )
            }
        }
    }
}
