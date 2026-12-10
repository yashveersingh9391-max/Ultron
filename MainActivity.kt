package com.ultron.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

data class ChatEntry(val sender: String, val text: String)

class MainActivity : ComponentActivity() {
    private lateinit var config: UltronConfig
    private lateinit var brain: UltronBrain
    private lateinit var voiceManager: UltronVoiceManager

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = UltronConfig(this)
        brain = UltronBrain(config)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            UltronAppScreen()
        }
    }

    @Composable
    private fun UltronAppScreen() {
        val scope = rememberCoroutineScope()
        var isListening by remember { mutableStateOf(false) }
        var liveTranscript by remember { mutableStateOf("Tap the core to speak to ULTRON") }
        var showSettings by remember { mutableStateOf(false) }
        val log = remember { mutableStateListOf(ChatEntry("ULTRON", "Systems online. Waiting for your command.")) }

        DisposableEffect(Unit) {
            voiceManager = UltronVoiceManager(
                context = this@MainActivity,
                config = config,
                onPartialOrFinalResult = { text, isFinal ->
                    liveTranscript = text
                    if (isFinal) {
                        log.add(ChatEntry("YOU", text))
                        scope.launch {
                            val svc = UltronAccessibilityService.instance
                            val screenCtx = svc?.getScreenSummary() ?: "Accessibility not enabled"
                            val decision = brain.processCommand(text, screenCtx)
                            executeDecision(decision)
                            log.add(ChatEntry("ULTRON", "${decision.reply} [${decision.action}]"))
                            voiceManager.speak(decision.reply)
                        }
                    }
                },
                onListeningStateChanged = { listening ->
                    isListening = listening
                }
            )
            onDispose { voiceManager.release() }
        }

        val pulse by rememberInfiniteTransition(label = "core").animateFloat(
            initialValue = 0.94f,
            targetValue = if (isListening) 1.14f else 1.02f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "scale"
        )

        val bg = Color(0xFF090B10)
        val accent = Color(0xFFFF3B30)
        val surface = Color(0xFF121622)

        Surface(modifier = Modifier.fillMaxSize(), color = bg) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("ULTRON", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        val accessEnabled = UltronAccessibilityService.instance != null
                        Text(
                            if (accessEnabled) "Phone Control: ACTIVE" else "Phone Control: TAP SETTINGS TO ENABLE",
                            color = if (accessEnabled) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .scale(pulse)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(accent.copy(alpha = 0.85f), Color(0xFF3A0C12), bg)
                            )
                        )
                        .border(2.dp, accent, CircleShape)
                        .clickable { voiceManager.startListening() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Mic,
                        contentDescription = "Speak",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(liveTranscript, color = Color(0xFFCBD5E1), fontSize = 14.sp)
                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(surface)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(log) { item ->
                        Column {
                            Text(
                                item.sender,
                                color = if (item.sender == "ULTRON") accent else Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(item.text, color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        if (showSettings) {
            SettingsDialog(onDismiss = { showSettings = false })
        }
    }

    private fun executeDecision(decision: UltronDecision) {
        val svc = UltronAccessibilityService.instance
        when (decision.action.uppercase()) {
            "OPEN_APP" -> svc?.launchAppByName(decision.target)
            "TAP_TEXT" -> svc?.clickByText(decision.target)
            "TYPE_TEXT" -> svc?.typeIntoFocusedOrFirstInput(decision.target)
            "SCROLL_DOWN" -> svc?.scroll("DOWN")
            "SCROLL_UP" -> svc?.scroll("UP")
            "HOME" -> svc?.goHome()
            "BACK" -> svc?.goBack()
            "RECENTS" -> svc?.openRecents()
            "NOTIFICATIONS" -> svc?.openNotifications()
            "TORCH_ON" -> svc?.setTorch(true)
            "TORCH_OFF" -> svc?.setTorch(false)
            "VOLUME_UP" -> svc?.adjustVolume("UP")
            "VOLUME_DOWN" -> svc?.adjustVolume("DOWN")
            "VOLUME_MUTE" -> svc?.adjustVolume("MUTE")
            "WEB_SEARCH" -> svc?.openUrlOrSearch(decision.target)
        }
    }

    @Composable
    private fun SettingsDialog(onDismiss: () -> Unit) {
        var apiKey by remember { mutableStateOf(config.apiKey) }
        var llmProvider by remember { mutableStateOf(config.llmProvider) }
        var voiceProvider by remember { mutableStateOf(config.voiceProvider) }
        var customVoiceApiKey by remember { mutableStateOf(config.customVoiceApiKey) }
        var customVoiceId by remember { mutableStateOf(config.customVoiceId) }
        var customVoiceUrl by remember { mutableStateOf(config.customVoiceUrl) }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("ULTRON Configuration") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("LLM API Key (Gemini / OpenAI)") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = llmProvider == "GEMINI",
                            onClick = { llmProvider = "GEMINI" },
                            label = { Text("Gemini") }
                        )
                        FilterChip(
                            selected = llmProvider == "OPENAI",
                            onClick = { llmProvider = "OPENAI" },
                            label = { Text("OpenAI") }
                        )
                    }
                    Text("Voice Engine:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = voiceProvider == "ANDROID_TTS",
                            onClick = { voiceProvider = "ANDROID_TTS" },
                            label = { Text("Local TTS") }
                        )
                        FilterChip(
                            selected = voiceProvider == "ELEVENLABS",
                            onClick = { voiceProvider = "ELEVENLABS" },
                            label = { Text("ElevenLabs") }
                        )
                        FilterChip(
                            selected = voiceProvider == "CUSTOM_URL",
                            onClick = { voiceProvider = "CUSTOM_URL" },
                            label = { Text("Custom API") }
                        )
                    }
                    if (voiceProvider != "ANDROID_TTS") {
                        OutlinedTextField(
                            value = customVoiceApiKey,
                            onValueChange = { customVoiceApiKey = it },
                            label = { Text("Voice API Key") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = customVoiceId,
                            onValueChange = { customVoiceId = it },
                            label = { Text("Voice ID") },
                            singleLine = true
                        )
                    }
                    if (voiceProvider == "CUSTOM_URL") {
                        OutlinedTextField(
                            value = customVoiceUrl,
                            onValueChange = { customVoiceUrl = it },
                            label = { Text("Custom Voice Endpoint URL") },
                            singleLine = true
                        )
                    }
                    Button(onClick = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }) {
                        Text("Open Android Accessibility Settings")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    config.apiKey = apiKey
                    config.llmProvider = llmProvider
                    config.voiceProvider = voiceProvider
                    config.customVoiceApiKey = customVoiceApiKey
                    config.customVoiceId = customVoiceId
                    config.customVoiceUrl = customVoiceUrl
                    onDismiss()
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        )
    }
}
