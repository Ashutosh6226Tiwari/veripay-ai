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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.Color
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
    onEvaluateRisk: (
        isOnCall: Boolean,
        screenShareAppName: String?,
        upiAction: String,
        amount: Double,
        payeeVpa: String
    ) -> Unit,
    onReportNewScamVpa: (String) -> Unit
) {
    val semantic = LocalVeriPayColors.current
    val isHindi = language == AppLanguage.HINDI

    var payeeVpa by remember { mutableStateOf("refund@okaxis") }
    var amountText by remember { mutableStateOf("4999") }
    var isCollectRequest by remember { mutableStateOf(true) }
    var simulateActiveCall by remember { mutableStateOf(false) }
    var simulateAnyDesk by remember { mutableStateOf(false) }
    var newScamVpaInput by remember { mutableStateOf("") }

    val effectiveOnCall = deviceContext.isOnAnyCall || simulateActiveCall
    val effectiveRemoteApp = deviceContext.primaryRemoteApp?.displayName
        ?: if (simulateAnyDesk) "AnyDesk (Simulated)" else null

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
                        text = if (isHindi) "कॉल व UPI कलेक्ट खतरा कवच" else "Elderly Context Risk Guard",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = if (isHindi) {
                            "लाइव फोन/व्हाट्सएप कॉल, स्क्रीन-शेयरिंग ऐप और संदिग्ध UPI ID का 0–100 जोखिम स्कोर जांचें।"
                        } else {
                            "Real-time check combining active cellular/VoIP calls, AnyDesk/TeamViewer detection, Collect requests, and known Scam VPAs."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Native OS Telemetry Card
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "लाइव फोन स्थिति (Native OS)" else "Live Device Signals (Native OS)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            IconButton(
                                onClick = onRefreshDeviceContext,
                                modifier = Modifier.testTag("refresh_device_context_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh device context"
                                )
                            }
                        }

                        SignalRow(
                            icon = Icons.Filled.Call,
                            title = if (isHindi) "कॉल / व्हाट्सएप VoIP स्थिति" else "Cellular / WhatsApp VoIP Call",
                            status = if (deviceContext.isOnAnyCall) {
                                if (isHindi) "सक्रिय कॉल (+45)" else "ACTIVE CALL (+45)"
                            } else {
                                if (isHindi) "कोई कॉल नहीं (सुरक्षित)" else "Idle (Safe)"
                            },
                            isAlert = deviceContext.isOnAnyCall
                        )

                        SignalRow(
                            icon = Icons.Filled.PhonelinkLock,
                            title = if (isHindi) "स्क्रीन-शेयरिंग ऐप स्कैन" else "Remote-Access Apps (AnyDesk/TeamViewer)",
                            status = if (deviceContext.detectedRemoteApps.isNotEmpty()) {
                                "${deviceContext.detectedRemoteApps.joinToString { it.displayName }} (+50)"
                            } else {
                                if (isHindi) "कोई नहीं मिला (सुरक्षित)" else "None Installed (Safe)"
                            },
                            isAlert = deviceContext.detectedRemoteApps.isNotEmpty()
                        )
                    }
                }
            }

            // Interactive Context Risk Check Card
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
                            text = if (isHindi) "UPI भुगतान / कलेक्ट रिक्वेस्ट जांचें" else "Evaluate UPI Flow & Payee VPA",
                            style = MaterialTheme.typography.titleMedium
                        )

                        OutlinedTextField(
                            value = payeeVpa,
                            onValueChange = { payeeVpa = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("risk_vpa_input"),
                            label = { Text(if (isHindi) "UPI आईडी (VPA)" else "Payee UPI ID (VPA)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("risk_amount_input"),
                            label = { Text(if (isHindi) "राशि (₹)" else "Amount (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = isCollectRequest,
                                onClick = { isCollectRequest = true },
                                label = { Text(if (isHindi) "Collect रिक्वेस्ट (+35)" else "Collect Request (+35)") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = !isCollectRequest,
                                onClick = { isCollectRequest = false },
                                label = { Text(if (isHindi) "सामान्य भुगतान" else "Direct Pay") },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Optional test toggles so users can test active-call / AnyDesk traps safely
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "सक्रिय कॉल सिमुलेट करें (+45)" else "Simulate Active Call (+45)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = simulateActiveCall,
                                onCheckedChange = { simulateActiveCall = it }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "AnyDesk सक्रिय मानें (+50)" else "Simulate AnyDesk Active (+50)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = simulateAnyDesk,
                                onCheckedChange = { simulateAnyDesk = it }
                            )
                        }

                        Button(
                            onClick = {
                                onEvaluateRisk(
                                    effectiveOnCall,
                                    effectiveRemoteApp,
                                    if (isCollectRequest) "COLLECT_REQUEST" else "DIRECT_PAY",
                                    amountText.toDoubleOrNull() ?: 0.0,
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
                            Icon(imageVector = Icons.Filled.Shield, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "खतरा स्कोर जांचें (0–100)" else "Check Risk Score (0–100)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // Latest Context Risk Result Banner
            if (latestRiskResult != null) {
                item {
                    val accent = when (latestRiskResult.riskLevel) {
                        RiskLevel.CRITICAL -> semantic.danger
                        RiskLevel.MEDIUM -> semantic.caution
                        RiskLevel.LOW -> semantic.safe
                    }
                    val container = when (latestRiskResult.riskLevel) {
                        RiskLevel.CRITICAL -> semantic.dangerContainer
                        RiskLevel.MEDIUM -> semantic.cautionContainer
                        RiskLevel.LOW -> semantic.safeContainer
                    }
                    val onContainer = when (latestRiskResult.riskLevel) {
                        RiskLevel.CRITICAL -> semantic.onDangerContainer
                        RiskLevel.MEDIUM -> semantic.onCautionContainer
                        RiskLevel.LOW -> semantic.onSafeContainer
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = container),
                        border = BorderStroke(2.dp, accent)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = RoundedCornerShape(8.dp), color = accent) {
                                    Text(
                                        text = "SCORE ${latestRiskResult.riskScore}/100 · ${latestRiskResult.riskLevel.name}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = "${latestRiskResult.latencyMs} ms",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = onContainer
                                )
                            }
                            Text(
                                text = if (isHindi) latestRiskResult.hindiWarning else latestRiskResult.englishWarning,
                                style = MaterialTheme.typography.titleMedium,
                                color = onContainer
                            )
                        }
                    }
                }
            }

            // Report new Scam VPA + Known Scam VPA Registry
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isHindi) "धोखाधड़ी UPI ID रिपोर्ट करें" else "Report Fraudulent UPI ID",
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
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("scammer@ybl") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedButton(
                                onClick = {
                                    if (newScamVpaInput.isNotBlank()) {
                                        onReportNewScamVpa(newScamVpaInput)
                                        newScamVpaInput = ""
                                    }
                                },
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("report_new_vpa_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Report, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isHindi) "जोड़ें" else "Block")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = if (isHindi) "ज्ञात धोखाधड़ी UPI सूची (${scamVpas.size})" else "Known Scam VPA Registry (${scamVpas.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            items(scamVpas, key = { it.vpa }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.vpa,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = semantic.danger
                            )
                            Text(
                                text = item.category,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = semantic.dangerContainer
                        ) {
                            Text(
                                text = "${item.reportCount} reports",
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    status: String,
    isAlert: Boolean
) {
    val semantic = LocalVeriPayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isAlert) semantic.dangerContainer else semantic.safeContainer,
                RoundedCornerShape(14.dp)
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isAlert) Icons.Filled.Warning else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = if (isAlert) semantic.danger else semantic.safe,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (isAlert) semantic.onDangerContainer else semantic.onSafeContainer
            )
            Text(
                text = status,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isAlert) semantic.danger else semantic.safe
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = (if (isAlert) semantic.danger else semantic.safe).copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}
