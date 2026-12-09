package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Elderly
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SmsFailed
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BankAlertEntity
import com.example.data.local.RiskEventEntity
import com.example.domain.AppLanguage
import com.example.domain.DeviceContextSnapshot
import com.example.domain.MainDestination
import com.example.domain.SecurityParsers
import com.example.domain.ShieldMode
import com.example.service.DeviceContextHelper
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalVeriPayColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeShieldScreen(
    language: AppLanguage,
    shieldMode: ShieldMode,
    deviceContext: DeviceContextSnapshot,
    bankAlerts: List<BankAlertEntity>,
    riskEvents: List<RiskEventEntity>,
    onModeSelected: (ShieldMode) -> Unit,
    onNavigate: (MainDestination) -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onRefreshContext: () -> Unit,
    onSpeakAlert: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalVeriPayColors.current
    val isHindi = language == AppLanguage.HINDI

    val phonePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshContext()
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Suraksha Active Status Hero Banner
            item {
                SurakshaHeroBanner(
                    isHindi = isHindi,
                    deviceContext = deviceContext,
                    onRefreshContext = onRefreshContext
                )
            }

            // 2. Permission Setup Card (when Notification Access or Call State not enabled)
            if (!deviceContext.isNotificationAccessGranted || !deviceContext.isPhoneStatePermissionGranted) {
                item {
                    PermissionSetupCard(
                        isHindi = isHindi,
                        notifGranted = deviceContext.isNotificationAccessGranted,
                        phoneGranted = deviceContext.isPhoneStatePermissionGranted,
                        onOpenNotificationSettings = {
                            context.startActivity(DeviceContextHelper.createNotificationAccessIntent())
                        },
                        onRequestPhonePermission = {
                            phonePermLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                        }
                    )
                }
            }

            // 3. Dual Mode Switcher: Merchant Mode vs Elderly Shield
            item {
                DualModeSwitcher(
                    isHindi = isHindi,
                    activeMode = shieldMode,
                    onModeSelected = onModeSelected
                )
            }

            // 4. Primary High-Contrast Action Grid adapted to Mode
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (shieldMode == ShieldMode.MERCHANT) {
                            if (isHindi) "दुकानदार त्वरित सुरक्षा उपकरण" else "Merchant Quick Shield Tools"
                        } else {
                            if (isHindi) "बुजुर्ग सुरक्षा कवच उपकरण" else "Elderly Protection Tools"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (shieldMode == ShieldMode.MERCHANT) {
                        BigActionCard(
                            title = if (isHindi) "पेमेंट स्क्रीनशॉट जांचें" else "Verify Payment Screenshot",
                            subtitle = if (isHindi) "नकली GPay / PhonePe रसीद 1 टैप में पकड़ें" else "Catch fake UPI screenshots via Gemini Vision + UTR match",
                            icon = Icons.Filled.DocumentScanner,
                            accentColor = semantic.safe,
                            containerColor = semantic.safeContainer,
                            onContainerColor = semantic.onSafeContainer,
                            testTag = "home_verify_screenshot_card",
                            onClick = { onNavigate(MainDestination.VERIFY_SCREENSHOT) }
                        )
                        BigActionCard(
                            title = if (isHindi) "संदिग्ध SMS जांचें" else "Check Suspicious SMS",
                            subtitle = if (isHindi) "फर्जी KYC लिंक व नकली बैंक संदेश पहचानें" else "DLT sender verification + Gemini smishing check",
                            icon = Icons.Filled.SmsFailed,
                            accentColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            onContainerColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            testTag = "home_check_sms_card",
                            onClick = { onNavigate(MainDestination.CHECK_SMS) }
                        )
                    } else {
                        BigActionCard(
                            title = if (isHindi) "कॉल व UPI कलेक्ट खतरा जांचें" else "Live Call & UPI Collect Guard",
                            subtitle = if (isHindi) "कॉल, AnyDesk और फर्जी Collect रिक्वेस्ट से बचें" else "Detect active call traps, AnyDesk & scam UPI IDs",
                            icon = Icons.Filled.PhonelinkLock,
                            accentColor = semantic.danger,
                            containerColor = semantic.dangerContainer,
                            onContainerColor = semantic.onDangerContainer,
                            testTag = "home_risk_guard_card",
                            onClick = { onNavigate(MainDestination.RISK_SHIELD) }
                        )
                        BigActionCard(
                            title = if (isHindi) "बोलकर पूछें (वॉइस शील्ड)" else "Ask Voice Shield Aloud",
                            subtitle = if (isHindi) "हिंदी या अंग्रेजी में बोलकर सुरक्षित सलाह सुनें" else "Speak in Hindi or English for instant spoken guidance",
                            icon = Icons.Filled.Mic,
                            accentColor = semantic.safe,
                            containerColor = semantic.safeContainer,
                            onContainerColor = semantic.onSafeContainer,
                            testTag = "home_voice_shield_card",
                            onClick = onOpenVoiceAssistant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SecondaryToolButton(
                            modifier = Modifier.weight(1f),
                            label = if (shieldMode == ShieldMode.MERCHANT) {
                                if (isHindi) "बोलकर पूछें" else "Voice Ask"
                            } else {
                                if (isHindi) "SMS जांचें" else "Check SMS"
                            },
                            icon = if (shieldMode == ShieldMode.MERCHANT) Icons.Filled.Mic else Icons.Filled.SmsFailed,
                            testTag = "home_secondary_tool_left",
                            onClick = {
                                if (shieldMode == ShieldMode.MERCHANT) onOpenVoiceAssistant()
                                else onNavigate(MainDestination.CHECK_SMS)
                            }
                        )
                        SecondaryToolButton(
                            modifier = Modifier.weight(1f),
                            label = if (isHindi) "वाइवा डेमो टेस्ट" else "Viva Demo Mode",
                            icon = Icons.Filled.Science,
                            testTag = "home_secondary_viva_demo",
                            onClick = { onNavigate(MainDestination.VIVA_DEMO) }
                        )
                    }
                }
            }

            // 5. Verified Bank Credit Ledger (Merchant Mode) or Recent Shield Events (Elderly Mode)
            if (shieldMode == ShieldMode.MERCHANT) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "सत्यापित बैंक अलर्ट (UTR लेजर)" else "Verified Bank Credits (UTR Ledger)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${bankAlerts.size}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = semantic.safe
                        )
                    }
                }
                items(bankAlerts.take(6), key = { "bank_alert_${it.id}" }) { alert ->
                    BankAlertRowCard(
                        alert = alert,
                        isHindi = isHindi,
                        onSpeak = {
                            val speech = if (isHindi) {
                                SecurityParsers.formatRupeesSpeechHindi(alert.amount)
                            } else {
                                SecurityParsers.formatRupeesSpeechEnglish(alert.amount)
                            }
                            onSpeakAlert(speech)
                        }
                    )
                }
            }

            // 6. Recent Security Audit Log
            item {
                Text(
                    text = if (isHindi) "हालिया सुरक्षा अलर्ट व लॉग" else "Recent Shield Activity Feed",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (riskEvents.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text(
                            text = if (isHindi) "अभी कोई खतरा दर्ज नहीं हुआ है। आपकी सुरक्षा सक्रिय है।"
                            else "No threats logged yet. Your shield is actively protecting your UPI flow.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(riskEvents.take(6), key = { "risk_event_${it.id}" }) { event ->
                    RiskEventCard(event = event, isHindi = isHindi)
                }
            }

            item { Spacer(modifier = Modifier.height(76.dp)) }
        }
    }
}

@Composable
private fun SurakshaHeroBanner(
    isHindi: Boolean,
    deviceContext: DeviceContextSnapshot,
    onRefreshContext: () -> Unit
) {
    val semantic = LocalVeriPayColors.current
    val hasActiveDanger = deviceContext.isOnAnyCall || deviceContext.detectedRemoteApps.isNotEmpty()

    val pulse = rememberInfiniteTransition(label = "shield_pulse")
    val ringAlpha by pulse.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "ring_alpha"
    )

    val gradientColors = if (hasActiveDanger) {
        listOf(Color(0xFF991B1B), Color(0xFFDC2626))
    } else {
        listOf(semantic.heroStart, semantic.heroEnd, Color(0xFF0B6E52))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onRefreshContext() }
            .testTag("suraksha_status_banner"),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = ringAlpha)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (hasActiveDanger) semantic.danger else semantic.safe),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (hasActiveDanger) Icons.Filled.GppMaybe else Icons.Filled.GppGood,
                                contentDescription = "Shield status",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasActiveDanger) {
                                if (isHindi) "सावधान! संदिग्ध स्थिति मिली" else "Attention: Active Risk Signal"
                            } else {
                                if (isHindi) "सुरक्षा सक्रिय (Suraksha Active)" else "Suraksha Active"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = if (hasActiveDanger) {
                                if (isHindi) "कॉल या स्क्रीन-शेयर ऐप सक्रिय है — UPI पिन न डालें"
                                else "Call or remote-access app detected — avoid UPI PIN"
                            } else {
                                if (isHindi) "बैंक अलर्ट, नकली स्क्रीनशॉट व कॉल सुरक्षा चालू है"
                                else "Real-time UPI screenshot, SMS & call shield ready"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }

                // Live OS telemetry chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroSignalPill(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Call,
                        label = if (deviceContext.isOnAnyCall) {
                            if (isHindi) "कॉल चालू!" else "Call Active!"
                        } else {
                            if (isHindi) "कोई कॉल नहीं" else "No Call"
                        },
                        isWarning = deviceContext.isOnAnyCall
                    )
                    HeroSignalPill(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.PhonelinkLock,
                        label = if (deviceContext.detectedRemoteApps.isNotEmpty()) {
                            "${deviceContext.detectedRemoteApps.first().displayName}!"
                        } else {
                            if (isHindi) "स्क्रीन सुरक्षित" else "No Remote App"
                        },
                        isWarning = deviceContext.detectedRemoteApps.isNotEmpty()
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSignalPill(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    isWarning: Boolean
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isWarning) Color(0xFFFEE2E2) else Color.White.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isWarning) Color(0xFFB91C1C) else Color(0xFFA7F3D0),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isWarning) Color(0xFF991B1B) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PermissionSetupCard(
    isHindi: Boolean,
    notifGranted: Boolean,
    phoneGranted: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onRequestPhonePermission: () -> Unit
) {
    val semantic = LocalVeriPayColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = semantic.cautionContainer),
        border = BorderStroke(1.dp, semantic.caution.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = semantic.onCautionContainer
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isHindi) "ऑटो बैंक अलर्ट व कॉल सुरक्षा चालू करें" else "Enable Live OS Protection",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.onCautionContainer
                )
            }
            Text(
                text = if (isHindi) {
                    "असली बैंक SMS ऑटो-पढ़ने और कॉल के समय धोखाधड़ी रोकने के लिए अनुमति दें।"
                } else {
                    "Grant Notification Access to auto-capture bank credits and Phone State to catch live scam calls."
                },
                style = MaterialTheme.typography.bodySmall,
                color = semantic.onCautionContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!notifGranted) {
                    Button(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("enable_notification_access_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = semantic.caution)
                    ) {
                        Text(
                            text = if (isHindi) "नोटिफिकेशन चालू करें" else "Notification Access",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!phoneGranted) {
                    OutlinedButton(
                        onClick = onRequestPhonePermission,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("enable_phone_state_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, semantic.onCautionContainer)
                    ) {
                        Text(
                            text = if (isHindi) "कॉल जांच अनुमति" else "Call Check",
                            color = semantic.onCautionContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DualModeSwitcher(
    isHindi: Boolean,
    activeMode: ShieldMode,
    onModeSelected: (ShieldMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ModeTabItem(
                modifier = Modifier.weight(1f),
                title = if (isHindi) "दुकानदार मोड" else "Merchant Mode",
                subtitle = if (isHindi) "Dukaandar" else "Shopkeepers",
                icon = Icons.Filled.Storefront,
                selected = activeMode == ShieldMode.MERCHANT,
                testTag = "mode_merchant_tab",
                onClick = { onModeSelected(ShieldMode.MERCHANT) }
            )
            ModeTabItem(
                modifier = Modifier.weight(1f),
                title = if (isHindi) "बुजुर्ग सुरक्षा" else "Elderly Shield",
                subtitle = if (isHindi) "Buzurg Suraksha" else "Senior Guard",
                icon = Icons.Filled.Elderly,
                selected = activeMode == ShieldMode.ELDERLY,
                testTag = "mode_elderly_tab",
                onClick = { onModeSelected(ShieldMode.ELDERLY) }
            )
        }
    }
}

@Composable
private fun ModeTabItem(
    modifier: Modifier,
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(15.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BigActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    onContainerColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = onContainerColor
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainerColor.copy(alpha = 0.85f)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = accentColor
            )
        }
    }
}

@Composable
private fun SecondaryToolButton(
    modifier: Modifier,
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .height(56.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BankAlertRowCard(
    alert: BankAlertEntity,
    isHindi: Boolean,
    onSpeak: () -> Unit
) {
    val semantic = LocalVeriPayColors.current
    val timeText = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(alert.receivedAt))
    val amountText = if (alert.amount == alert.amount.toLong().toDouble()) {
        "₹${alert.amount.toLong()}"
    } else {
        "₹${String.format("%.2f", alert.amount)}"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(semantic.safeContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = semantic.safe
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = amountText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = semantic.safe
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = alert.senderHeader,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${alert.payerName} · $timeText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "UTR: ${alert.utrNumber}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onSpeak,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isHindi) "भुगतान सुनें" else "Announce credit",
                    tint = semantic.safe
                )
            }
        }
    }
}

@Composable
private fun RiskEventCard(
    event: RiskEventEntity,
    isHindi: Boolean
) {
    val semantic = LocalVeriPayColors.current
    val isCritical = event.riskLevel.equals("CRITICAL", ignoreCase = true)
    val isMedium = event.riskLevel.equals("MEDIUM", ignoreCase = true)
    val badgeBg = when {
        isCritical -> semantic.dangerContainer
        isMedium -> semantic.cautionContainer
        else -> semantic.safeContainer
    }
    val badgeFg = when {
        isCritical -> semantic.onDangerContainer
        isMedium -> semantic.onCautionContainer
        else -> semantic.onSafeContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = "${event.riskLevel} · ${event.eventType.replace('_', ' ')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (event.latencyMs > 0L) {
                    Text(
                        text = "${event.latencyMs} ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = if (isHindi) event.hindiWarning else event.englishWarning,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
