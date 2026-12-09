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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmsFailed
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.BankAlertEntity
import com.example.data.local.RiskEventEntity
import com.example.domain.AppLanguage
import com.example.domain.DeviceContextSnapshot
import com.example.domain.MainDestination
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

    val phonePermissionLauncher = rememberLauncherForActivityResult(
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Suraksha Active Hero Banner
            item {
                SurakshaHeroBanner(
                    isHindi = isHindi,
                    deviceContext = deviceContext,
                    shieldMode = shieldMode
                )
            }

            // 2. Native OS Permission Setup Card (when Notification Access or Call State needs setup)
            if (!deviceContext.isNotificationAccessGranted || !deviceContext.isPhoneStatePermissionGranted) {
                item {
                    PermissionSetupCard(
                        isHindi = isHindi,
                        isNotifGranted = deviceContext.isNotificationAccessGranted,
                        isPhoneGranted = deviceContext.isPhoneStatePermissionGranted,
                        onOpenNotificationSettings = {
                            context.startActivity(DeviceContextHelper.createNotificationAccessIntent())
                        },
                        onRequestPhonePermission = {
                            phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                        }
                    )
                }
            }

            // 3. Dual Mode Switcher (Merchant Mode vs Elderly Shield Mode)
            item {
                DualModeSwitcher(
                    isHindi = isHindi,
                    selectedMode = shieldMode,
                    onModeSelected = onModeSelected
                )
            }

            // 4. Primary High-Contrast Tool Cards tailored to active mode
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isHindi) {
                            if (shieldMode == ShieldMode.MERCHANT) "दुकानदार सुरक्षा उपकरण" else "बुजुर्ग सुरक्षा कवच"
                        } else {
                            if (shieldMode == ShieldMode.MERCHANT) "Merchant Verification Tools" else "Elderly Protection Tools"
                        },
                        style = MaterialTheme.typography.titleLarge
                    )

                    if (shieldMode == ShieldMode.MERCHANT) {
                        BigActionCard(
                            title = if (isHindi) "स्क्रीनशॉट जांचें (Verify Payment)" else "Verify Payment Screenshot",
                            subtitle = if (isHindi) {
                                "ग्राहक के GPay / PhonePe स्क्रीनशॉट का UTR बैंक अलर्ट से तुरंत मिलाएं"
                            } else {
                                "Match customer GPay / PhonePe receipt UTR against real bank alerts"
                            },
                            icon = Icons.Filled.DocumentScanner,
                            accentColor = semantic.safe,
                            testTag = "home_verify_screenshot_card",
                            onClick = { onNavigate(MainDestination.VERIFY_SCREENSHOT) }
                        )
                        BigActionCard(
                            title = if (isHindi) "संदिग्ध SMS जांचें" else "Analyze Suspicious SMS",
                            subtitle = if (isHindi) {
                                "फर्जी KYC, लॉटरी व बिजली बिल लिंक को Gemini AI से पकड़ें"
                            } else {
                                "Detect fake bank KYC links, DLT sender spoofing & urgency traps"
                            },
                            icon = Icons.Filled.SmsFailed,
                            accentColor = MaterialTheme.colorScheme.primary,
                            testTag = "home_check_sms_card",
                            onClick = { onNavigate(MainDestination.CHECK_SMS) }
                        )
                    } else {
                        BigActionCard(
                            title = if (isHindi) "कॉल + स्क्रीन शेयर सुरक्षा जांचें" else "Call & Remote-App Risk Shield",
                            subtitle = if (isHindi) {
                                "कॉल पर रहते हुए UPI Collect या AnyDesk धोखाधड़ी से तुरंत बचाव"
                            } else {
                                "Real-time protection against live call + AnyDesk / UPI Collect scams"
                            },
                            icon = Icons.Filled.PhonelinkLock,
                            accentColor = semantic.danger,
                            testTag = "home_risk_shield_card",
                            onClick = { onNavigate(MainDestination.RISK_SHIELD) }
                        )
                        BigActionCard(
                            title = if (isHindi) "संदिग्ध SMS / लिंक जांचें" else "Check Suspicious SMS / Link",
                            subtitle = if (isHindi) {
                                "किसी भी अज्ञात मैसेज पर क्लिक करने से पहले बोलकर जांचें"
                            } else {
                                "Verify unknown bank alerts before tapping any link or calling back"
                            },
                            icon = Icons.Filled.SmsFailed,
                            accentColor = MaterialTheme.colorScheme.primary,
                            testTag = "home_check_sms_card",
                            onClick = { onNavigate(MainDestination.CHECK_SMS) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SecondaryToolButton(
                            modifier = Modifier.weight(1f),
                            label = if (isHindi) "बोलकर पूछें" else "Voice Ask",
                            icon = Icons.Filled.Mic,
                            testTag = "home_voice_ask_button",
                            onClick = onOpenVoiceAssistant
                        )
                        SecondaryToolButton(
                            modifier = Modifier.weight(1f),
                            label = if (isHindi) "विवा डेमो मोड" else "Viva Demo Mode",
                            icon = Icons.Filled.Science,
                            testTag = "home_viva_demo_button",
                            onClick = { onNavigate(MainDestination.VIVA_DEMO) }
                        )
                    }
                }
            }

            // 5. Verified Bank Credit Ledger (Merchant Mode)
            if (shieldMode == ShieldMode.MERCHANT) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "सत्यापित बैंक अलर्ट (Verified UTRs)" else "Verified Bank Credit Ledger",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = semantic.safeContainer
                        ) {
                            Text(
                                text = "${bankAlerts.size}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                color = semantic.onSafeContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                items(bankAlerts.take(6), key = { "bank_alert_${it.id}" }) { alert ->
                    BankAlertRowCard(
                        alert = alert,
                        isHindi = isHindi,
                        onSpeak = {
                            val spoken = if (isHindi) {
                                "${formatWholeAmount(alert.amount)} रुपये ${alert.payerName} से आपके खाते में आ गए हैं।"
                            } else {
                                "₹${formatWholeAmount(alert.amount)} received from ${alert.payerName}, UTR ${alert.utrNumber}."
                            }
                            onSpeakAlert(spoken)
                        }
                    )
                }
            }

            // 6. Live Security Audit Feed
            item {
                Text(
                    text = if (isHindi) "हाल की सुरक्षा जांच (Live Activity)" else "Recent Security Activity",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            if (riskEvents.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text(
                            text = if (isHindi) {
                                "अभी कोई संदिग्ध गतिविधि दर्ज नहीं है। ऊपर से स्क्रीनशॉट या SMS जांचें।"
                            } else {
                                "No threats logged yet. Verify a screenshot, scan an SMS, or open Viva Demo Mode."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(riskEvents.take(6), key = { "risk_event_${it.id}" }) { event ->
                    RiskEventCard(event = event, isHindi = isHindi)
                }
            }

            item {
                Spacer(modifier = Modifier.height(76.dp))
            }
        }
    }
}

@Composable
private fun SurakshaHeroBanner(
    isHindi: Boolean,
    deviceContext: DeviceContextSnapshot,
    shieldMode: ShieldMode
) {
    val semantic = LocalVeriPayColors.current
    val hasActiveDanger = deviceContext.isOnAnyCall || deviceContext.detectedRemoteApps.isNotEmpty()

    val pulseTransition = rememberInfiniteTransition(label = "shield_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_ring"
    )

    val gradientColors = if (hasActiveDanger) {
        listOf(Color(0xFF7F1D1D), Color(0xFFB91C1C))
    } else {
        listOf(semantic.heroStart, semantic.heroEnd, Color(0xFF0B6E52))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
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
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = pulseAlpha * 0.32f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (hasActiveDanger) Icons.Filled.Warning else Icons.Filled.Shield,
                                contentDescription = stringResource(R.string.cd_app_shield_logo),
                                tint = if (hasActiveDanger) Color(0xFFFDE047) else Color(0xFF6EE7B7),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = if (hasActiveDanger) {
                                    if (isHindi) "सतर्क रहें! जोखिम संकेत मिला" else "CAUTION: Active Risk Signal"
                                } else {
                                    if (isHindi) "सुरक्षा सक्रिय (Suraksha Active)" else "Suraksha Active"
                                },
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = if (isHindi) {
                                    if (shieldMode == ShieldMode.MERCHANT) "दुकानदार UTR व वॉइस कवच चालू"
                                    else "बुजुर्ग कॉल व धोखाधड़ी कवच चालू"
                                } else {
                                    if (shieldMode == ShieldMode.MERCHANT) "Merchant UTR & Voice Guard On"
                                    else "Elderly Call & Screen-Share Shield On"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                // Live OS Signal Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroSignalPill(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Call,
                        label = if (deviceContext.isOnAnyCall) {
                            if (isHindi) "कॉल सक्रिय" else "Call Active"
                        } else {
                            if (isHindi) "कोई कॉल नहीं" else "No Active Call"
                        },
                        isWarning = deviceContext.isOnAnyCall
                    )
                    HeroSignalPill(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.PhonelinkLock,
                        label = if (deviceContext.detectedRemoteApps.isNotEmpty()) {
                            deviceContext.primaryRemoteApp?.displayName ?: "Remote App"
                        } else {
                            if (isHindi) "कोई रिमोट ऐप नहीं" else "No Remote App"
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
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    isWarning: Boolean
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isWarning) Color(0xFFFEE2E2).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isWarning) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.22f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isWarning) Color(0xFFFDE047) else Color(0xFF6EE7B7),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PermissionSetupCard(
    isHindi: Boolean,
    isNotifGranted: Boolean,
    isPhoneGranted: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onRequestPhonePermission: () -> Unit
) {
    val semantic = LocalVeriPayColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("permission_setup_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = semantic.cautionContainer),
        border = BorderStroke(1.dp, semantic.caution.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = semantic.caution,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isHindi) "रीयल-टाइम बैंक अलर्ट और कॉल सुरक्षा चालू करें" else "Enable Real-Time Bank & Call Protection",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.onCautionContainer
                )
            }
            Text(
                text = if (isHindi) {
                    "असली बैंक SMS और कॉल के दौरान होने वाली धोखाधड़ी पकड़ने के लिए एक टैप में अनुमति दें।"
                } else {
                    "Grant Notification Access to auto-capture genuine UPI bank credits, and Phone State to detect live scam calls."
                },
                style = MaterialTheme.typography.bodySmall,
                color = semantic.onCautionContainer.copy(alpha = 0.9f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isNotifGranted) {
                    Button(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("grant_notification_access_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = semantic.caution)
                    ) {
                        Text(
                            text = if (isHindi) "नोटिफिकेशन चालू करें" else "Notification Access",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!isPhoneGranted) {
                    OutlinedButton(
                        onClick = onRequestPhonePermission,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("grant_phone_state_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, semantic.onCautionContainer.copy(alpha = 0.4f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.onCautionContainer)
                    ) {
                        Text(
                            text = if (isHindi) "कॉल जांच अनुमति" else "Call Check",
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
    selectedMode: ShieldMode,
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
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_merchant_tab"),
                selected = selectedMode == ShieldMode.MERCHANT,
                icon = Icons.Filled.Storefront,
                title = if (isHindi) "दुकानदार मोड" else "Merchant Mode",
                subtitle = if (isHindi) "Dukaandar" else "Dukaandar",
                onClick = { onModeSelected(ShieldMode.MERCHANT) }
            )
            ModeTabItem(
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_elderly_tab"),
                selected = selectedMode == ShieldMode.ELDERLY,
                icon = Icons.Filled.Elderly,
                title = if (isHindi) "बुजुर्ग सुरक्षा" else "Elderly Shield",
                subtitle = if (isHindi) "Buzurg Suraksha" else "Buzurg Suraksha",
                onClick = { onModeSelected(ShieldMode.ELDERLY) }
            )
        }
    }
}

@Composable
private fun ModeTabItem(
    modifier: Modifier = Modifier,
    selected: Boolean,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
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
                modifier = Modifier.size(22.dp)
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
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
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
    modifier: Modifier = Modifier,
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
                    .clip(CircleShape)
                    .background(semantic.safeContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = semantic.safe,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "₹${formatWholeAmount(alert.amount)}",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = semantic.safe
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = alert.senderHeader,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${alert.payerName} · UTR ${alert.utrNumber}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onSpeak,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isHindi) "भुगतान सुनें" else "Announce payment",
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
    val (badgeBg, badgeFg) = when (event.riskLevel) {
        "CRITICAL" -> semantic.dangerContainer to semantic.onDangerContainer
        "MEDIUM" -> semantic.cautionContainer to semantic.onCautionContainer
        else -> semantic.safeContainer to semantic.onSafeContainer
    }
    val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(event.createdAt))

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
                        text = "${event.riskLevel} · ${event.riskScore}/100",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = if (event.latencyMs > 0) "${event.latencyMs} ms · $timeText" else timeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (isHindi) event.hindiWarning else event.englishWarning,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatWholeAmount(amount: Double): String {
    val whole = amount.toLong()
    return if (amount == whole.toDouble()) whole.toString() else String.format(Locale.US, "%.2f", amount)
}
