package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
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
import java.util.Locale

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
    var showCameraDenied by remember { mutableStateOf(false) }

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
            showCameraDenied = false
            launchCameraCapture()
        } else {
            showCameraDenied = true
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isHindi) "भुगतान स्क्रीनशॉट जांचें" else "Merchant Screenshot Verifier",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = if (isHindi) {
                            "ऑन-डिवाइस ML Kit OCR (+ वैकल्पिक Gemini / FastAPI) से 12-अंक का UTR निकालकर बैंक अलर्ट से मिलाता है।"
                        } else {
                            "Extracts the 12-digit UTR & amount using on-device ML Kit OCR (with optional Gemini or FastAPI boost) and checks your bank ledger."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Big 60dp Primary Camera + Gallery Pickers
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
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "फ़ोटो खींचें" else "Take Photo",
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
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = semantic.safe)
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "गैलरी से चुनें" else "Pick Image",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            if (showCameraDenied) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = semantic.cautionContainer)
                    ) {
                        Text(
                            text = if (isHindi) {
                                "कैमरा अनुमति अस्वीकार की गई। आप गैलरी या नीचे के नमूना स्क्रीनशॉट से जांच कर सकते हैं।"
                            } else {
                                "Camera permission denied. You can still pick a screenshot from gallery or test the samples below."
                            },
                            color = semantic.onCautionContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Built-in Quick-Test Sample Receipts (Genuine vs Fake)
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
                            text = if (isHindi) "तुरंत परीक्षण (Bundled Sample Receipts)" else "Quick Test with Sample Receipts",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onTestSampleDrawable(R.drawable.img_genuine_upi_proof_1796814818807) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_genuine_sample_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.2.dp, semantic.safe),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.safe)
                            ) {
                                Text(if (isHindi) "असली ₹500" else "Genuine ₹500")
                            }
                            OutlinedButton(
                                onClick = { onTestSampleDrawable(R.drawable.img_fake_upi_proof_1796814817495) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_fake_sample_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.2.dp, semantic.danger),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.danger)
                            ) {
                                Text(if (isHindi) "नकली ₹500" else "Fake ₹500")
                            }
                        }
                    }
                }
            }

            // Verdict Area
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
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = null,
                                    tint = semantic.safe,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = if (isHindi) "कोई भी UPI स्क्रीनशॉट चुनें" else "Ready to Verify Any UPI Proof",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isHindi) {
                                        "हम ग्राहक के स्क्रीनशॉट का UTR नंबर आपके बैंक अलर्ट डेटाबेस से मिलाते हैं और हिंदी में जवाब बोलते हैं।"
                                    } else {
                                        "Supports GPay, PhonePe, Paytm & BHIM layouts with instant spoken Hindi/English verdict."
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
                                Spacer(modifier = Modifier.width(16.dp))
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
                            enter = fadeIn(spring()) + expandVertically(spring())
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
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = semantic.dangerContainer)
                        ) {
                            Text(
                                text = uiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = semantic.onDangerContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }

            // Preview of Selected Screenshot
            if (selectedBitmap != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (isHindi) "जांचा गया स्क्रीनशॉट" else "Scanned Screenshot Preview",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(bottom = 10.dp)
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
    val bannerColor = if (result.verified) semantic.safe else semantic.danger
    val containerColor = if (result.verified) semantic.safeContainer else semantic.dangerContainer
    val onContainer = if (result.verified) semantic.onSafeContainer else semantic.onDangerContainer

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("screenshot_verdict_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(2.dp, bannerColor)
    ) {
        Column {
            // Bold Status Banner Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bannerColor)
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
                            if (isHindi) "भुगतान सत्यापित (VERIFIED)" else "PAYMENT VERIFIED"
                        } else {
                            if (isHindi) "सावधान! नकली / असत्यापित" else "FAKE / UNVERIFIED PAYMENT"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                    Text(
                        text = "${result.engineLabel} · ${result.latencyMs} ms",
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
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = onContainer
                )

                // Extracted Fields Grid
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VerdictDetailRow(
                            label = if (isHindi) "निकाला गया UTR" else "Extracted UTR",
                            value = result.extractedUtr ?: (if (isHindi) "नहीं मिला" else "Not found"),
                            mono = true
                        )
                        VerdictDetailRow(
                            label = if (isHindi) "राशि (Amount)" else "Amount",
                            value = result.extractedAmount?.let { "₹${String.format(Locale.US, "%.2f", it)}" }
                                ?: (if (isHindi) "नहीं मिली" else "Not found"),
                            mono = true
                        )
                        if (!result.payerName.isNullOrBlank()) {
                            VerdictDetailRow(
                                label = if (isHindi) "नाम / ऐप" else "Party / App",
                                value = listOfNotNull(result.payerName, result.paymentApp).joinToString(" · "),
                                mono = false
                            )
                        }
                        VerdictDetailRow(
                            label = if (isHindi) "बैंक लेजर मिलान" else "Bank Ledger Match",
                            value = result.matchedBankSender ?: (if (isHindi) "बैंक अलर्ट में नहीं मिला" else "NOT IN BANK LEDGER"),
                            mono = true
                        )
                    }
                }

                if (result.tamperingFlags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isHindi) "छेड़छाड़ के संकेत:" else "Visual Tampering Cues:",
                            style = MaterialTheme.typography.labelLarge,
                            color = onContainer
                        )
                        result.tamperingFlags.forEach { flag ->
                            Text(
                                text = "• $flag",
                                style = MaterialTheme.typography.bodySmall,
                                color = onContainer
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
                    colors = ButtonDefaults.buttonColors(containerColor = bannerColor)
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
private fun VerdictDetailRow(
    label: String,
    value: String,
    mono: Boolean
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
            style = if (mono) {
                MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                )
            } else {
                MaterialTheme.typography.titleSmall
            }
        )
    }
}
