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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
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
import com.example.services.WeatherCityPreset
import com.example.services.WeatherService
import com.example.tools.AssistantPhase
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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
    onSelectCity: (WeatherCityPreset) -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showCityDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(10_000L)
        }
    }

    // Real world clock bound directly to the selected city/country's IANA timezone!
    val activeTzId = liveWeather?.timezone?.takeIf { it.isNotBlank() } ?: settings.weatherTimezone.ifBlank { "Asia/Dhaka" }
    val activeTz = remember(activeTzId) { TimeZone.getTimeZone(activeTzId) }
    val timeStr = remember(nowMs, activeTzId) {
        SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = activeTz }.format(Date(nowMs))
    }
    val dateStr = remember(nowMs, activeTzId) {
        SimpleDateFormat("EEE, MMM d", Locale.US).apply { timeZone = activeTz }.format(Date(nowMs))
    }
    val tzShort = remember(nowMs, activeTzId) {
        activeTz.getDisplayName(activeTz.inDaylightTime(Date(nowMs)), TimeZone.SHORT, Locale.US)
    }

    val glowBlue = Color(0xFF38BDF8)
    val deepNavy = Color(0xFF070C1F)
    val activeAccent = if (handsFreeActive) StatusEmerald else glowBlue
    val crispShadow = Shadow(color = Color.Black.copy(alpha = 0.78f), offset = Offset(0f, 3f), blurRadius = 10f)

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
        // Layer 1: Softly blurred edge-to-edge ambient room backdrop (fills behind status & nav bars seamlessly with NO dark black bars!)
        Image(
            painter = painterResource(id = R.drawable.taspiya_home_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .blur(22.dp)
        )

        // Subtle atmospheric veil over the blurred outer room backdrop only
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xFF0A1026).copy(alpha = 0.42f),
                        0.16f to Color(0xFF141236).copy(alpha = 0.16f),
                        0.82f to Color(0xFF121030).copy(alpha = 0.18f),
                        1.0f to Color(0xFF080D22).copy(alpha = 0.48f)
                    )
                )
        )

        // Subtle sweeping neon blue arc behind the bottom dock
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .align(Alignment.BottomCenter)
        ) {
            val arcPath = Path().apply {
                moveTo(0f, size.height * 0.56f)
                quadraticTo(size.width * 0.5f, size.height * 0.06f, size.width, size.height * 0.56f)
            }
            drawPath(
                path = arcPath,
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        activeAccent.copy(alpha = 0.48f),
                        activeAccent.copy(alpha = 0.72f),
                        activeAccent.copy(alpha = 0.48f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        // Foreground UI layout: Header -> Full uncropped Anime Character (head to white sneakers!) -> Glowing 3-orb Dock
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header: [☰] — [Blue Waveform + Taspiya Ai / Your Voice, My World] — [⇄]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0B142C).copy(alpha = 0.68f),
                        border = BorderStroke(1.6.dp, glowBlue.copy(alpha = 0.85f)),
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
                        Canvas(modifier = Modifier.size(width = 38.dp, height = 32.dp)) {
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
                                letterSpacing = 0.2.sp,
                                shadow = crispShadow
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0B142C).copy(alpha = 0.68f),
                        border = BorderStroke(1.6.dp, glowBlue.copy(alpha = 0.85f)),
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

                Spacer(Modifier.height(1.dp))
                Text(
                    text = if (handsFreeActive) "Listening Hands-Free • Background ON" else "Your Voice, My World",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = if (handsFreeActive) FontFamily.Default else GreatVibesFamily,
                        fontSize = if (handsFreeActive) 13.sp else 24.sp,
                        fontWeight = if (handsFreeActive) FontWeight.SemiBold else FontWeight.Normal,
                        shadow = crispShadow
                    ),
                    color = if (handsFreeActive) StatusEmerald else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Middle Slot: Sharp uncropped hero image (head directly below subtitle, white sneakers cleanly above mic!)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.taspiya_home_hero),
                    contentDescription = "${settings.assistantName} AI Companion",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                )

                // Soft glowing lavender/white floating sparkles
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val seeds = listOf(
                        Triple(0.06f, 0.70f, 8f),
                        Triple(0.14f, 0.44f, 5f),
                        Triple(0.28f, 0.62f, 4f),
                        Triple(0.84f, 0.56f, 6f),
                        Triple(0.92f, 0.34f, 5f),
                        Triple(0.36f, 0.52f, 4f),
                        Triple(0.90f, 0.66f, 6f)
                    )
                    seeds.forEachIndexed { idx, (fx, fy, r) ->
                        val drift = sin(sparklePhase + idx * 1.1f) * 8f
                        val alpha = 0.25f + 0.30f * ((sin(sparklePhase * 1.3f + idx * 0.9f) + 1f) * 0.5f)
                        drawCircle(
                            color = if (idx % 2 == 0) Color(0xFFE9D5FF).copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                            radius = r * density * 0.42f,
                            center = Offset(w * fx, h * fy + drift)
                        )
                    }
                }

                // Light feather shadow right above her head (directly under "Your Voice, My World")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0xFF0A1026).copy(alpha = 0.34f),
                                0.55f to Color(0xFF0A1026).copy(alpha = 0.12f),
                                1.0f to Color.Transparent
                            )
                        )
                )

                // Light feather shadow right below her white shoes (above mic/camera/chat icons)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to Color(0xFF080D22).copy(alpha = 0.12f),
                                1.0f to Color(0xFF080D22).copy(alpha = 0.36f)
                            )
                        )
                )

                // Optional live speech subtitle + slim translucent Weather/World-Clock pill floating just above the sneakers
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = 58.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (partialTranscript.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF080E22).copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = partialTranscript,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // Translucent Weather & EXACT Country Local Time Bar (positioned cleanly above white shoes!)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { showCityDialog = true }
                            .testTag("home_weather_clock_card"),
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF141730).copy(alpha = 0.46f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1.35f)
                            ) {
                                Icon(
                                    imageVector = if ((liveWeather?.condition ?: "").contains("Clear", true))
                                        Icons.Rounded.WbSunny else Icons.Rounded.Cloud,
                                    contentDescription = null,
                                    tint = if ((liveWeather?.condition ?: "").contains("Clear", true)) Color(0xFFFDE047) else Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text(
                                        text = if (liveWeather != null) {
                                            "${liveWeather.tempCelsius}°C • ${liveWeather.city}"
                                        } else {
                                            settings.weatherCity
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            shadow = crispShadow
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (liveWeather != null) {
                                            "${liveWeather.condition} • ${liveWeather.country}"
                                        } else {
                                            "Tap to search country"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(shadow = crispShadow),
                                        color = Color.White.copy(alpha = 0.90f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .width(1.dp)
                                    .height(28.dp)
                                    .background(Color.White.copy(alpha = 0.24f))
                            )

                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.weight(0.95f)
                            ) {
                                Text(
                                text = timeStr,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    shadow = crispShadow
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = "$dateStr • $tzShort",
                                style = MaterialTheme.typography.labelSmall.copy(shadow = crispShadow),
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 1
                            )
                        }
                    }
                }
                }
            }

            // Bottom Dock Area: sits cleanly right below her white sneakers with soft shadow behind it
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Bottom 3-Button Glowing Dock: [Camera] — [Big Glowing Mic] — [Chat]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0A142E).copy(alpha = 0.72f),
                        border = BorderStroke(1.6.dp, glowBlue.copy(alpha = 0.88f)),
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

                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .scale(micPulse)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        activeAccent.copy(alpha = if (handsFreeActive) 0.56f else 0.34f),
                                        Color(0xFF0A1736).copy(alpha = 0.88f),
                                        Color(0xFF060B1D).copy(alpha = 0.92f)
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
                            modifier = Modifier.size(35.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0A142E).copy(alpha = 0.72f),
                        border = BorderStroke(1.6.dp, glowBlue.copy(alpha = 0.88f)),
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
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        shadow = crispShadow
                    ),
                    color = if (handsFreeActive) StatusEmerald else Color.White.copy(alpha = 0.90f)
                )
            }
        }
    }

    if (showCityDialog) {
        GlobalWeatherPickerDialog(
            settings = settings,
            liveWeather = liveWeather,
            localTimeFormatted = "$timeStr ($tzShort)",
            onSelectCity = {
                onSelectCity(it)
                showCityDialog = false
            },
            onDismiss = { showCityDialog = false }
        )
    }
}

@Composable
private fun GlobalWeatherPickerDialog(
    settings: AssistantSettings,
    liveWeather: LiveWeather?,
    localTimeFormatted: String,
    onSelectCity: (WeatherCityPreset) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<WeatherCityPreset>>(emptyList()) }

    val displayList = if (query.trim().length >= 2) {
        searchResults.ifEmpty {
            WeatherService.PRESET_CITIES.filter {
                it.name.contains(query, true) || it.country.contains(query, true)
            }
        }
    } else {
        WeatherService.PRESET_CITIES
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("World Weather & Live Clock") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (liveWeather != null) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "${liveWeather.city}, ${liveWeather.country} • $localTimeFormatted",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Feels ${liveWeather.feelsLikeCelsius}°C", style = MaterialTheme.typography.bodySmall)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(Icons.Rounded.WaterDrop, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("${liveWeather.humidityPercent}%", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(Icons.Rounded.Air, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("${liveWeather.windKmh} km/h", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { input ->
                        query = input
                        if (input.trim().length >= 2) {
                            scope.launch {
                                searching = true
                                val found = WeatherService.searchCities(input)
                                if (query == input) searchResults = found
                                searching = false
                            }
                        } else {
                            searchResults = emptyList()
                        }
                    },
                    label = { Text("Search any country or city…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searching) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("weather_city_search")
                )

                LazyColumn(
                    modifier = Modifier.height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(displayList) { city ->
                        val active = city.name.equals(settings.weatherCity, ignoreCase = true) &&
                            city.country.equals(settings.weatherCountry, ignoreCase = true)
                        val cityTime = remember(city.timezone) {
                            SimpleDateFormat("HH:mm", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone(city.timezone)
                            }.format(Date())
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelectCity(city) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(city.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                                Text(city.country, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = cityTime,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Close")
            }
        }
    )
}
