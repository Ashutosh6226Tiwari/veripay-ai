package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.domain.AppLanguage
import com.example.domain.ScreenshotUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalVeriPayColors
import java.io.File

@Composable
fun MerchantScanScreen(
    language: AppLanguage,
    selectedBitmap: Bitmap?,
    uiState: ScreenshotUiState,
    onPickScreenshotUri: (Uri) -> Unit,
    onTestSampleDrawable: (Int) -> Unit,
    onSpeakText: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalVeriPayColors.current
    val isHindi = language == AppLanguage.HINDI
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var cameraPermissionMessage by remember { mutableStateOf<String?>(null) }

    // Play-policy compliant zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickScreenshotUri(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onPickScreenshotUri(uri)
        }
    }

    fun launchCameraCapture() {
        val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
        val photoFile = File(capturesDir, "upi_proof_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile
        )
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionMessage = null
            launchCameraCapture()
        } else {
            cameraPermissionMessage = if (isHindi) {
                "कैमरा अनुमति आवश्यक है। आप नीचे गैलरी से स्क्रीनशॉट चुन सकते हैं।"
            } else {
                "Camera permission is required to capture receipts. You can pick from gallery instead."
            }
        }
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isHindi) "पेमेंट स्क्रीनशॉट सत्यापन" else "Merchant Screenshot Verifier",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = if (isHindi) {
                            "ग्राहक के फोन की फोटो लें या स्क्रीनशॉट चुनें — VeriPay-AI असली बैंक UTR लेजर से मिलान करेगा।"
                        } else {
                            "Snap a customer's payment screen or pick a screenshot to verify UTR & amount against your genuine bank alerts."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Large 56dp+ Capture & Gallery Buttons
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                launchCameraCapture()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp)
                            .testTag("capture_camera_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "फोटो लें" else "Take Photo",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp)
                            .testTag("pick_gallery_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = semantic.safe)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "गैलरी चुनें" else "Pick Image",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            if (cameraPermissionMessage != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = semantic.cautionContainer)
                    ) {
                        Text(
                            text = cameraPermissionMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onCautionContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Quick-Test Bundled Sample Receipts (Genuine vs Fake)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isHindi) "त्वरित सैंपल रसीद टेस्ट करें:" else "Quick-Test Sample UPI Receipts:",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onTestSampleDrawable(R.drawable.img_genuine_upi_proof_1796814818807)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("test_genuine_sample_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, semantic.safe)
                            ) {
                                Text(
                                    text = if (isHindi) "असली ₹500" else "Genuine ₹500",
                                    color = semantic.safe,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    onTestSampleDrawable(R.drawable.img_fake_upi_proof_1796814817495)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("test_fake_sample_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, semantic.danger)
                            ) {
                                Text(
                                    text = if (isHindi) "नकली ₹500" else "Fake ₹500",
                                    color = semantic.danger,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Verdict Banner (Full-Impact Green / Red Card)
            item {
                when (uiState) {
                    ScreenshotUiState.Idle -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = null,
                                    tint = semantic.safe,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = if (isHindi) "स्क्रीनशॉट जांचने के लिए तैयार" else "Ready to Verify Payment Proof",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isHindi) {
                                        "ऊपर फोटो लें, गैलरी चुनें, या सैंपल रसीद पर टैप करें।"
                                    } else {
                                        "Capture a customer's payment screen, pick an image, or tap a sample proof above."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    is ScreenshotUiState.Analyzing -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 3.dp
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = uiState.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    is ScreenshotUiState.Result -> {
                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn() + scaleIn(
                                initialScale = 0.94f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )
                        ) {
                            ScreenshotVerdictCard(
                                result = uiState,
                                isHindi = isHindi,
                                onSpeakAgain = {
                                    onSpeakText(if (isHindi) uiState.reasonHindi else uiState.reasonEnglish)
                                }
                            )
                        }
                    }
                    is ScreenshotUiState.Error -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = semantic.dangerContainer),
                            border = BorderStroke(1.5.dp, semantic.danger)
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
                                Spacer(modifier = Modifier.width(12.dp))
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

            // Selected Screenshot Preview
            if (selectedBitmap != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = if (isHindi) "जांचा गया स्क्रीनशॉट:" else "Scanned Payment Screenshot:",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            Image(
                                bitmap = selectedBitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.cd_payment_screenshot),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(320.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Fit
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
private fun ScreenshotVerdictCard(
    result: ScreenshotUiState.Result,
    isHindi: Boolean,
    onSpeakAgain: () -> Unit
) {
    val semantic = LocalVeriPayColors.current
    val bannerBg = if (result.verified) semantic.safe else semantic.danger
    val surfaceBg = if (result.verified) semantic.safeContainer else semantic.dangerContainer
    val onSurfaceFg = if (result.verified) semantic.onSafeContainer else semantic.onDangerContainer

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("screenshot_verdict_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = surfaceBg),
        border = BorderStroke(2.5.dp, bannerBg)
    ) {
        Column {
            // Bold Status Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bannerBg)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (result.verified) Icons.Filled.CheckCircle else Icons.Filled.GppBad,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (result.verified) {
                            if (isHindi) "भुगतान सत्यापित ✓" else "PAYMENT VERIFIED ✓"
                        } else {
                            if (isHindi) "नकली / असत्यापित भुगतान!" else "FAKE / UNVERIFIED PAYMENT!"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Gemini Vision + Local UTR Ledger · ${result.latencyMs} ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isHindi) result.reasonHindi else result.reasonEnglish,
                    style = MaterialTheme.typography.titleMedium,
                    color = onSurfaceFg
                )

                // Key Extracted Fields
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExtractedDetailRow(
                            label = if (isHindi) "निकाला गया UTR नंबर" else "Extracted UTR",
                            value = result.extractedUtr ?: "Not Found",
                            isMono = true
                        )
                        ExtractedDetailRow(
                            label = if (isHindi) "राशि (Amount)" else "Amount",
                            value = result.extractedAmount?.let { "₹${String.format("%.2f", it)}" } ?: "Not Found",
                            isMono = true
                        )
                        if (!result.payerName.isNullOrBlank()) {
                            ExtractedDetailRow(
                                label = if (isHindi) "नाम / व्यापारी" else "Party Name",
                                value = result.payerName,
                                isMono = false
                            )
                        }
                        ExtractedDetailRow(
                            label = if (isHindi) "बैंक अलर्ट मिलान" else "Bank Ledger Match",
                            value = result.matchedBankSender ?: if (isHindi) "कोई मिलान नहीं" else "NOT IN LEDGER",
                            isMono = true
                        )
                    }
                }

                if (result.tamperingFlags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isHindi) "संदिग्ध छेड़छाड़ संकेत:" else "Visual Tampering Cues:",
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.danger
                        )
                        result.tamperingFlags.forEach { flag ->
                            Text(
                                text = "• $flag",
                                style = MaterialTheme.typography.bodySmall,
                                color = onSurfaceFg
                            )
                        }
                    }
                }

                Button(
                    onClick = onSpeakAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("screenshot_speak_again_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = bannerBg)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.cd_speak_again)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "आवाज़ में फिर से सुनें" else "Speak Result Again",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtractedDetailRow(
    label: String,
    value: String,
    isMono: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (isMono) {
                MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                )
            } else {
                MaterialTheme.typography.titleSmall
            },
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
