package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AssistantSettings
import com.example.services.LiveWeather
import com.example.services.WeatherService
import com.example.tools.AssistantPhase
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin

private val GreatVibesFamily = FontFamily(Font(R.font.great_vibes, FontWeight.Normal))

@Composable
fun CompanionHomeScreen(
    settings: AssistantSettings,
    phase: AssistantPhase,
    handsFreeActive: Boolean,
    partialTranscript: String,
    liveWeather: LiveWeather?,
    onOpenDrawer: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenBuilder: () -> Unit,
    onOpenCamera: () -> Unit,
    onToggleMic: () -> Unit,
    onSelectCity: (String, Double, Double) -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showCityDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val timeStr = remember(nowMs) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs)) }
    val dateStr = remember(nowMs) { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMs)) }

    val glowBlue = Color(0xFF38BDF8)
    val deepNavy = Color(0xFF070C1F)
    val activeAccent = if (handsFreeActive) StatusEmerald else glowBlue

    val infinite = rememberInfiniteTransition(label = "taspiya_home_anim")
    val micPulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (handsFreeActive || phase == AssistantPhase.LISTENING || phase == AssistantPhase.SPEAKING) 1.09f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (handsFreeActive) 700 else 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_pulse"
    )
    val sparklePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing)
        ),
        label = "sparkles"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(deepNavy)
    ) {
        // Exact user-provided 2nd image framed faithfully edge-to-edge
        Image(
            painter = painterResource(id = R.drawable.taspiya_home_hero),
            contentDescription = "${settings.assistantName} AI Companion",
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 86.dp, bottom = 74.dp)
        )

        // Subtle glowing purple/white floating sparkles matching Screenshot 1
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val seeds = listOf(
                Triple(0.06f, 0.72f, 9f),
                Triple(0.14f, 0.44f, 5f),
                Triple(0.28f, 0.62f, 4f),
                Triple(0.84f, 0.56f, 6f),
                Triple(0.92f, 0.34f, 5f),
                Triple(0.36f, 0.52f, 4f),
                Triple(0.90f, 0.66f, 7f)
            )
            seeds.forEachIndexed { idx, (fx, fy, r) ->
                val drift = sin(sparklePhase + idx * 1.1f) * 10f
                val alpha = 0.30f + 0.35f * ((sin(sparklePhase * 1.3f + idx * 0.9f) + 1f) * 0.5f)
                drawCircle(
                    color = if (idx % 2 == 0) Color(0xFFE9D5FF).copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                    radius = r * density * 0.45f,
                    center = Offset(w * fx, h * fy + drift)
                )
            }
        }

        // Top & bottom deep-navy vignette matching Screenshot 1
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xFF0A0E24),
                        0.12f to Color(0xFF0A0E24).copy(alpha = 0.92f),
                        0.18f to Color.Transparent,
                        0.72f to Color.Transparent,
                        0.84f to Color(0xFF080D22).copy(alpha = 0.88f),
                        1.0f to Color(0xFF060A19)
                    )
                )
        )

        // Subtle sweeping neon blue arc behind the bottom dock (matching Screenshot 1)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .align(Alignment.BottomCenter)
        ) {
            val arcPath = Path().apply {
                moveTo(0f, size.height * 0.62f)
                quadraticTo(size.width * 0.5f, size.height * 0.08f, size.width, size.height * 0.62f)
            }
            drawPath(
                path = arcPath,
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        activeAccent.copy(alpha = 0.45f),
                        activeAccent.copy(alpha = 0.6f),
                        activeAccent.copy(alpha = 0.45f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        // Foreground UI layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header: [☰] — [Blue Waveform + Taspiya Ai / Your Voice, My World] — [⇄]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0B142C).copy(alpha = 0.82f),
                        border = BorderStroke(1.6.dp, glowBlue.copy(alpha = 0.8f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.fillMaxSize().testTag("home_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open menu",
                                tint = glowBlue,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Custom glowing blue waveform logo matching Screenshot 1
                        Canvas(modifier = Modifier.size(width = 40.dp, height = 34.dp)) {
                            val heights = listOf(0.32f, 0.56f, 0.84f, 1.0f, 0.72f, 0.48f, 0.30f)
                            val count = heights.size
                            val barW = size.width / (count * 1.65f)
                            val gap = (size.width - barW * count) / (count - 1).coerceAtLeast(1)
                            heights.forEachIndexed { i, f ->
                                val bh = size.height * f
                                val x = i * (barW + gap)
                                val y = (size.height - bh) / 2f
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        listOf(Color(0xFF38BDF8), Color(0xFF60A5FA), Color(0xFF2563EB))
                                    ),
                                    topLeft = Offset(x, y),
                                    size = Size(barW, bh),
                                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                )
                            }
                        }

                        Text(
                            text = settings.dashboardTitle,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 28.sp,
                                letterSpacing = 0.2.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0B142C).copy(alpha = 0.82f),
                        border = BorderStroke(1.6.dp, glowBlue.copy(alpha = 0.8f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onOpenBuilder,
                            modifier = Modifier.fillMaxSize().testTag("home_builder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Open Code & Project Builder",
                                tint = glowBlue,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (handsFreeActive) "Listening Hands-Free…" else "Your Voice, My World",
                    fontFamily = if (handsFreeActive) FontFamily.Default else GreatVibesFamily,
                    fontSize = if (handsFreeActive) 13.sp else 23.sp,
                    color = if (handsFreeActive) StatusEmerald else Color.White.copy(alpha = 0.94f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Bottom area: optional live partial speech + frosted Weather/Clock card + glowing 3-orb dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (partialTranscript.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF080E22).copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = partialTranscript,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // Translucent Weather & Clock Glass Bar matching Screenshot 1
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 66.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .clickable { showCityDialog = true }
                        .testTag("home_weather_clock_card"),
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF191B36).copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Icon(
                                imageVector = if ((liveWeather?.condition ?: "").contains("Clear", true))
                                    Icons.Rounded.WbSunny else Icons.Rounded.Cloud,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = if (liveWeather != null) "${liveWeather.tempCelsius}°C • ${liveWeather.city}" else "Weather",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = liveWeather?.condition ?: "Tap to choose a city",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Subtle center divider line from Screenshot 1
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 10.dp)
                                .width(1.dp)
                                .height(34.dp)
                                .background(Color.White.copy(alpha = 0.18f))
                        )

                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Text(
                                text = timeStr,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 21.sp
                                ),
                                color = Color.White
                            )
                            Text(
                                text = dateStr,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Bottom 3-Button Glowing Dock: [Camera] — [Big Glowing Mic] — [Chat]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 34.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0A142E).copy(alpha = 0.88f),
                        border = BorderStroke(1.5.dp, glowBlue.copy(alpha = 0.8f)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        IconButton(
                            onClick = onOpenCamera,
                            modifier = Modifier.fillMaxSize().testTag("home_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = "Camera Vision",
                                tint = glowBlue,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Glowing dark-center Mic Orb matching Screenshot 1
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .scale(micPulse)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        activeAccent.copy(alpha = if (handsFreeActive) 0.55f else 0.34f),
                                        Color(0xFF0A1736),
                                        Color(0xFF060B1D)
                                    )
                                )
                            )
                            .border(2.2.dp, activeAccent, CircleShape)
                            .clickable(onClick = onToggleMic)
                            .testTag("home_mic_orb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = if (handsFreeActive) "Stop hands-free listening" else "Tap to speak",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0A142E).copy(alpha = 0.88f),
                        border = BorderStroke(1.5.dp, glowBlue.copy(alpha = 0.8f)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        IconButton(
                            onClick = onOpenChat,
                            modifier = Modifier.fillMaxSize().testTag("home_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = "Open Chat",
                                tint = glowBlue,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }

                Text(
                    text = when {
                        phase == AssistantPhase.THINKING -> "Thinking…"
                        phase == AssistantPhase.SPEAKING -> "Speaking…"
                        handsFreeActive -> "Hands-free ON • Tap to stop"
                        else -> "Tap to speak"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (handsFreeActive) StatusEmerald else Color.White.copy(alpha = 0.72f)
                )
            }
        }
    }

    if (showCityDialog) {
        AlertDialog(
            onDismissRequest = { showCityDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Choose Weather City") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(WeatherService.PRESET_CITIES) { city ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectCity(city.name, city.lat, city.lon)
                                    showCityDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(city.name, style = MaterialTheme.typography.bodyLarge)
                            if (city.name.equals(settings.weatherCity, ignoreCase = true)) {
                                Text("Active", color = glowBlue, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCityDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Close")
                }
            }
        )
    }
}
