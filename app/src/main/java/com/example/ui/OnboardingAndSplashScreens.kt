package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AssistantSettings
import com.example.tools.AssistantPhase
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1350L)
        onFinished()
    }
    val infinite = rememberInfiniteTransition(label = "splash_glow")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "splash_pulse"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF09061C), Color(0xFF14103B), Color(0xFF060B1E))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Image(
                painter = painterResource(id = R.drawable.tasfiya_logo),
                contentDescription = "Tasfiya Ai logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(180.dp)
                    .scale(pulse)
                    .clip(RoundedCornerShape(36.dp))
                    .background(Color(0xFF240176))
                    .border(2.5.dp, Color(0xFFA855F7), RoundedCornerShape(36.dp))
                    .padding(4.dp)
            )
            Text(
                text = "Tasfiya Ai",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp),
                color = Color.White
            )
            Text(
                text = "Your Intelligent Virtual Companion",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFA78BFA)
            )
        }
    }
}

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    onSetupPermissions: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val slides = listOf(
        Triple(
            R.drawable.tasfiya_logo,
            "Meet Tasfiya Ai",
            "Your friendly animated female companion supporting Bengali, English, and Hindi voice & chat."
        ),
        Triple(
            R.drawable.tasfiya_char_gamer_girl,
            "4 Realistic Blinking Characters",
            "Choose from 4 matching full-body companions with natural eye blinking, gentle butterflies, and 3 room scenes."
        ),
        Triple(
            R.drawable.taspiya_home_hero,
            "Vision, Voice & Phone Helper",
            "Use live CameraX Vision, wake/sleep commands (\"Hey Tasfiya\" / \"Sleep Tasfiya\"), reminders, memory, and official Android controls."
        )
    )
    val (imgRes, title, body) = slides[step]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
    ) {
        TextButton(
            onClick = onComplete,
            modifier = Modifier.align(Alignment.TopEnd).testTag("onboarding_skip_btn")
        ) {
            Text("Skip")
        }

        Column(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Image(
                painter = painterResource(id = imgRes),
                contentDescription = title,
                contentScale = if (step == 0) ContentScale.Fit else ContentScale.Crop,
                alignment = if (step == 0) Alignment.Center else Alignment.TopCenter,
                modifier = Modifier
                    .size(216.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFF240176))
                    .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(32.dp))
                    .padding(if (step == 0) 4.dp else 0.dp)
            )
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(slides.size) { i ->
                    Box(
                        modifier = Modifier
                            .size(width = if (i == step) 24.dp else 8.dp, height = 8.dp)
                            .background(
                                if (i == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                CircleShape
                            )
                    )
                }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (step < slides.lastIndex) step++ else onComplete()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("onboarding_next_btn")
            ) {
                Text(if (step < slides.lastIndex) "Next" else "Start Using Tasfiya Ai")
            }
            if (step == slides.lastIndex) {
                OutlinedButton(
                    onClick = {
                        onComplete()
                        onSetupPermissions()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Configure Permissions First")
                }
            }
        }
    }
}

@Composable
fun VoiceAssistantScreen(
    settings: AssistantSettings,
    phase: AssistantPhase,
    handsFreeActive: Boolean,
    isSpeaking: Boolean,
    partialTranscript: String,
    activeVoiceLabel: String,
    onToggleMic: () -> Unit,
    onStopSpeech: () -> Unit,
    onTestVoice: () -> Unit,
    onBack: () -> Unit
) {
    val s = LocalAppStrings.current
    val livePose = resolveLivePose(settings.characterPoseIndex, phase, handsFreeActive, false)
    val accent = if (handsFreeActive) StatusEmerald else MaterialTheme.colorScheme.primary

    Box(modifier = Modifier.fillMaxSize()) {
        TasfiaAnimatedBackdrop(background = settings.characterBackground)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xFF060A1D).copy(alpha = 0.55f),
                        0.5f to Color.Transparent,
                        1.0f to Color(0xFF060A1D).copy(alpha = 0.80f)
                    )
                )
        )
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            ScreenTopHeader(
                title = s.voiceStudioTitle,
                subtitle = "${settings.voiceProvider.label} • $activeVoiceLabel",
                onBack = onBack,
                testTagPrefix = "voice_studio"
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                TasfiaCharacterStage(settings = settings, pose = livePose, showMoodChip = true)
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0A1026).copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = when {
                            partialTranscript.isNotBlank() -> partialTranscript
                            isSpeaking -> "${settings.assistantName} ${s.voiceSpeakingSuffix}"
                            handsFreeActive -> "${s.voiceListeningHintPrefix} \"${settings.sleepWord}\""
                            else -> "${s.voiceTapMicHintPrefix} \"${settings.wakeWord}\""
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onTestVoice,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.testVoice)
                    }

                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.25f))
                            .border(2.dp, accent, CircleShape)
                            .clickable(onClick = if (isSpeaking) onStopSpeech else onToggleMic)
                            .testTag("voice_studio_mic_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isSpeaking -> Icons.Rounded.Stop
                                handsFreeActive -> Icons.Rounded.GraphicEq
                                else -> Icons.Rounded.Mic
                            },
                            contentDescription = if (isSpeaking) "Stop speaking" else "Toggle voice",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = onStopSpeech,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(s.stop)
                    }
                }
            }
        }
    }
}
