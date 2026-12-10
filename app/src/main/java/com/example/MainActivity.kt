package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmsFailed
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material.icons.outlined.SmsFailed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.domain.AppLanguage
import com.example.domain.MainDestination
import com.example.ui.VeriPayViewModel
import com.example.ui.VeriPayViewModelFactory
import com.example.ui.components.EmergencyRiskOverlay
import com.example.ui.components.VoiceAssistantDialog
import com.example.ui.screens.HomeShieldScreen
import com.example.ui.screens.MerchantScanScreen
import com.example.ui.screens.RiskShieldScreen
import com.example.ui.screens.SmsCheckScreen
import com.example.ui.screens.VivaDemoScreen
import com.example.ui.theme.LocalVeriPayColors
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.VeriPayTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val viewModel: VeriPayViewModel = viewModel(
                factory = remember(context) { VeriPayViewModelFactory(context) }
            )
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()

            VeriPayTheme(isHindi = preferences.language == AppLanguage.HINDI) {
                VeriPayAppShell(viewModel = viewModel)
            }
        }
    }
}

private data class NavTabItem(
    val destination: MainDestination,
    val labelEn: String,
    val labelHi: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VeriPayAppShell(viewModel: VeriPayViewModel) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val destination by viewModel.currentDestination.collectAsStateWithLifecycle()
    val deviceContext by viewModel.deviceContext.collectAsStateWithLifecycle()
    val bankAlerts by viewModel.bankAlerts.collectAsStateWithLifecycle()
    val scamVpas by viewModel.scamVpas.collectAsStateWithLifecycle()
    val riskEvents by viewModel.riskEvents.collectAsStateWithLifecycle()
    val selectedBitmap by viewModel.selectedScreenshotBitmap.collectAsStateWithLifecycle()
    val screenshotState by viewModel.screenshotState.collectAsStateWithLifecycle()
    val smsState by viewModel.smsState.collectAsStateWithLifecycle()
    val smsSender by viewModel.smsSenderInput.collectAsStateWithLifecycle()
    val smsBody by viewModel.smsBodyInput.collectAsStateWithLifecycle()
    val capturedSms by viewModel.capturedSmsList.collectAsStateWithLifecycle()
    val contextRiskResult by viewModel.contextRiskResult.collectAsStateWithLifecycle()
    val emergencyAlert by viewModel.emergencyAlert.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val demoMetrics by viewModel.demoMetrics.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBannerMessage.collectAsStateWithLifecycle()
    val serverHealthState by viewModel.serverHealthState.collectAsStateWithLifecycle()

    val isHindi = preferences.language == AppLanguage.HINDI
    val semantic = LocalVeriPayColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showVoiceDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDeviceContext()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    BackHandler(enabled = destination != MainDestination.HOME) {
        viewModel.navigateHome()
    }

    val navItems = remember {
        listOf(
            NavTabItem(
                destination = MainDestination.HOME,
                labelEn = "Shield",
                labelHi = "कवच",
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_home"
            ),
            NavTabItem(
                destination = MainDestination.VERIFY_SCREENSHOT,
                labelEn = "Scan",
                labelHi = "स्कैन",
                selectedIcon = Icons.Filled.DocumentScanner,
                unselectedIcon = Icons.Outlined.DocumentScanner,
                testTag = "nav_scan"
            ),
            NavTabItem(
                destination = MainDestination.CHECK_SMS,
                labelEn = "SMS",
                labelHi = "SMS",
                selectedIcon = Icons.Filled.SmsFailed,
                unselectedIcon = Icons.Outlined.SmsFailed,
                testTag = "nav_sms"
            ),
            NavTabItem(
                destination = MainDestination.RISK_SHIELD,
                labelEn = "Guard",
                labelHi = "सुरक्षा",
                selectedIcon = Icons.Filled.PhonelinkLock,
                unselectedIcon = Icons.Outlined.PhonelinkLock,
                testTag = "nav_guard"
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(semantic.safe),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = stringResource(R.string.cd_app_shield_logo),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "VERIPAY-AI",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = PlusJakartaSansFamily,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                        }
                    },
                    actions = {
                        // Global Hindi / English Toggle Pill
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { viewModel.toggleLanguage() }
                                .testTag("language_toggle_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Language,
                                    contentDescription = stringResource(R.string.cd_language_toggle),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isHindi) "हिंदी | EN" else "EN | हिंदी",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        // Viva Demo Mode Icon Button
                        IconButton(
                            onClick = {
                                if (destination == MainDestination.VIVA_DEMO) {
                                    viewModel.navigateHome()
                                } else {
                                    viewModel.navigateTo(MainDestination.VIVA_DEMO)
                                }
                            },
                            modifier = Modifier.testTag("viva_demo_topbar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = stringResource(R.string.cd_viva_demo),
                                tint = if (destination == MainDestination.VIVA_DEMO) {
                                    semantic.safe
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            val selected = destination == item.destination
                            val label = if (isHindi) item.labelHi else item.labelEn
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showVoiceDialog = true },
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = stringResource(R.string.cd_voice_mic)
                        )
                    },
                    text = {
                        Text(
                            text = if (isHindi) "बोलकर पूछें" else "Voice Shield",
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    containerColor = semantic.safe,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("voice_shield_fab")
                )
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Spacer(modifier = Modifier.weight(0.2f))
                        navItems.forEach { item ->
                            val selected = destination == item.destination
                            val label = if (isHindi) item.labelHi else item.labelEn
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (destination) {
                        MainDestination.HOME -> HomeShieldScreen(
                            language = preferences.language,
                            shieldMode = preferences.shieldMode,
                            deviceContext = deviceContext,
                            bankAlerts = bankAlerts,
                            riskEvents = riskEvents,
                            onModeSelected = { viewModel.setShieldMode(it) },
                            onNavigate = { viewModel.navigateTo(it) },
                            onOpenVoiceAssistant = { showVoiceDialog = true },
                            onRefreshContext = { viewModel.refreshDeviceContext() },
                            onSpeakAlert = { viewModel.speakText(it) }
                        )
                        MainDestination.VERIFY_SCREENSHOT -> MerchantScanScreen(
                            language = preferences.language,
                            selectedBitmap = selectedBitmap,
                            uiState = screenshotState,
                            onPickScreenshotUri = { viewModel.verifyScreenshotUri(it) },
                            onTestSampleDrawable = { viewModel.verifyBundledSampleScreenshot(it) },
                            onSpeakText = { viewModel.speakText(it) }
                        )
                        MainDestination.CHECK_SMS -> SmsCheckScreen(
                            language = preferences.language,
                            senderInput = smsSender,
                            bodyInput = smsBody,
                            capturedSmsList = capturedSms,
                            uiState = smsState,
                            onInputsChanged = { s, b -> viewModel.updateSmsInputs(s, b) },
                            onAnalyzeClick = { viewModel.analyzeSms() },
                            onSpeakText = { viewModel.speakText(it) }
                        )
                        MainDestination.RISK_SHIELD -> RiskShieldScreen(
                            language = preferences.language,
                            deviceContext = deviceContext,
                            latestRiskResult = contextRiskResult,
                            scamVpas = scamVpas,
                            onRefreshDeviceContext = { viewModel.refreshDeviceContext() },
                            onEvaluateRisk = { call, app, action, amount, vpa ->
                                viewModel.evaluateContextRisk(call, app, action, amount, vpa)
                            },
                            onReportNewScamVpa = { viewModel.reportAndBlockScamVpa(it) }
                        )
                        MainDestination.VIVA_DEMO -> VivaDemoScreen(
                            language = preferences.language,
                            demoMetrics = demoMetrics,
                            riskEvents = riskEvents,
                            verifiedCreditsCount = bankAlerts.size,
                            onSimulateGenuineCredit = { viewModel.demoSimulateGenuineMerchantCredit() },
                            onSimulateFakeScreenshot = { viewModel.demoSimulateFakeScreenshotAttack() },
                            onSimulateCallCollectScam = { viewModel.demoSimulateActiveCallCollectScam() },
                            onSimulatePhishingSms = { viewModel.demoSimulatePhishingKycSms() },
                            engineMode = preferences.engineMode,
                            fastApiBaseUrl = preferences.fastApiBaseUrl,
                            mlModelMetadata = viewModel.mlModelMetadata,
                            serverHealthState = serverHealthState,
                            onEngineModeSelected = { viewModel.setEngineMode(it) },
                            onFastApiBaseUrlSaved = { viewModel.setFastApiBaseUrl(it) },
                            onTestServerConnection = { viewModel.testFastApiConnection(it) }
                        )
                    }
                }
            }
        }
    }

    if (showVoiceDialog) {
        VoiceAssistantDialog(
            voiceState = voiceState,
            language = preferences.language,
            onStartListening = { viewModel.startVoiceListening() },
            onAskText = { viewModel.askVoiceAssistant(it) },
            onSpeakText = { viewModel.speakText(it) },
            onDismiss = {
                viewModel.resetVoiceState()
                showVoiceDialog = false
            }
        )
    }

    emergencyAlert?.let { alert ->
        EmergencyRiskOverlay(
            alert = alert,
            language = preferences.language,
            onSpeakAgain = {
                viewModel.speakText(if (isHindi) alert.warningHindi else alert.warningEnglish)
            },
            onBlockVpa = { vpa ->
                viewModel.reportAndBlockScamVpa(vpa)
            },
            onDismiss = { viewModel.dismissEmergencyAlert() }
        )
    }
}
