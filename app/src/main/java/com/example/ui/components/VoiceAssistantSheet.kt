package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.AppLanguage
import com.example.domain.VoiceUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalVeriPayColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantDialog(
    voiceState: VoiceUiState,
    language: AppLanguage,
    onStartListening: () -> Unit,
    onAskText: (String) -> Unit,
    onSpeakText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalVeriPayColors.current
    val isHindi = language == AppLanguage.HINDI
    var typedQuestion by remember { mutableStateOf("") }
    var micPermissionDenied by remember { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            onStartListening()
        } else {
            micPermissionDenied = true
        }
    }

    val quickPrompts = if (isHindi) {
        listOf(
            "क्या 500 रुपये मेरे खाते में आए हैं?",
            "कॉल पर कोई AnyDesk डाउनलोड करने कह रहा है, क्या करूँ?",
            "पैसा पाने के लिए क्या UPI पिन डालना पड़ता है?"
        )
    } else {
        listOf(
            "Did ₹500 arrive in my account?",
            "Someone on call asked me to install AnyDesk, is it safe?",
            "Do I need to enter my UPI PIN to receive money?"
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("voice_assistant_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(semantic.safeContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = semantic.safe
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isHindi) "बोलकर सुरक्षा पूछें" else "Voice Shield Assistant",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = if (isHindi) "Gemini AI · हिंदी व अंग्रेजी आवाज़" else "Gemini AI · Hindi & English Voice",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close voice assistant"
                        )
                    }
                }

                // Big Accessible Mic Button
                Button(
                    onClick = {
                        val hasAudio = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasAudio) {
                            onStartListening()
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("voice_mic_trigger_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (voiceState is VoiceUiState.Listening) semantic.danger else semantic.safe
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.cd_voice_mic),
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = when {
                            voiceState is VoiceUiState.Listening && isHindi -> "सुन रहा है... अभी बोलें"
                            voiceState is VoiceUiState.Listening -> "Listening... Speak now"
                            isHindi -> "माइक दबाएं और बोलें"
                            else -> "Tap Mic & Speak"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                if (micPermissionDenied) {
                    Text(
                        text = if (isHindi) {
                            "माइक की अनुमति नहीं दी गई। आप नीचे सवाल टाइप या चुन सकते हैं।"
                        } else {
                            "Microphone permission was denied. You can tap a quick question or type below."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.caution
                    )
                }

                // Quick Tap Question Chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPrompts.forEach { sample ->
                        AssistChip(
                            onClick = { onAskText(sample) },
                            label = {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        )
                    }
                }

                // Type fallback input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = typedQuestion,
                        onValueChange = { typedQuestion = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_text_question_input"),
                        placeholder = {
                            Text(if (isHindi) "या यहाँ सवाल लिखें..." else "Or type your safety question...")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    IconButton(
                        onClick = {
                            if (typedQuestion.isNotBlank()) {
                                onAskText(typedQuestion)
                                typedQuestion = ""
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("voice_send_question_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Ask question",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

                // Response Area
                when (voiceState) {
                    VoiceUiState.Idle -> Unit
                    VoiceUiState.Listening -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = semantic.cautionContainer)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = semantic.caution
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = if (isHindi) "आपकी आवाज़ सुनी जा रही है..." else "Listening to your voice...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = semantic.onCautionContainer
                                )
                            }
                        }
                    }
                    is VoiceUiState.Thinking -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = if (isHindi) "जवाब तैयार हो रहा है: \"${voiceState.transcript}\""
                                    else "Checking ledger & AI for: \"${voiceState.transcript}\"",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                    is VoiceUiState.Answered -> {
                        val mainAnswer = if (isHindi) voiceState.answerHindi else voiceState.answerEnglish
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = semantic.safeContainer),
                            border = BorderStroke(1.dp, semantic.safe.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "\"${voiceState.transcript}\"",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semantic.onSafeContainer.copy(alpha = 0.75f)
                                )
                                Text(
                                    text = mainAnswer,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = semantic.onSafeContainer
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${voiceState.latencyMs} ms",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = semantic.onSafeContainer.copy(alpha = 0.8f)
                                    )
                                    Button(
                                        onClick = { onSpeakText(mainAnswer) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = semantic.safe)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = stringResource(R.string.cd_speak_again),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isHindi) "फिर सुनें" else "Speak Again")
                                    }
                                }
                            }
                        }
                    }
                    is VoiceUiState.Error -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = semantic.dangerContainer)
                        ) {
                            Text(
                                text = voiceState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = semantic.onDangerContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
