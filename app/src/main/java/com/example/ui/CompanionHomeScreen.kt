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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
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
    onSelectCity: (WeatherCityPreset) -> Unit,
    screenSharing: Boolean = false,
    onRequestStartScreenShare: () -> Unit = {},
    onStopScreenShare: () -> Unit = {}
) {
    val s = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val currentOnToggleMic by rememberUpdatedState(onToggleMic)
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showCityDialog by remember { mutableStateOf(false) }
    var showScreenShareDialog by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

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
        SimpleDateFormat("hh:mm a", Locale.US).apply { timeZone = activeTz }.format(Date(nowMs))
    }
    val dateStr = remember(nowMs, activeTzId) {
        SimpleDateFormat("EEE, MMM d", Locale.US).apply { timeZone = activeTz }.format(Date(nowMs))
    }
    val tzShort = remember(nowMs, activeTzId) {
        activeTz.getDisplayName(activeTz.inDaylightTime(Date(nowMs)), TimeZone.SHORT, Locale.US)
    }

    val themeAccent = MaterialTheme.colorScheme.primary
    val themeSecondary = MaterialTheme.colorScheme.secondary
    val themeTertiary = MaterialTheme.colorScheme.tertiary
    val themeDarkBg = MaterialTheme.colorScheme.background
    val activeAccent = if (handsFreeActive) StatusEmerald else themeAccent
    val crispShadow = Shadow(color = Color.Black.copy(alpha = 0.78f), offset = Offset(0f, 3f), blurRadius = 10f)

    val infinite = rememberInfiniteTransition(label = "taspiya_home_anim")
    val micPulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (handsFreeActive || phase == AssistantPhase.LISTENING || phase == AssistantPhase.SPEAKING) 1.05f else 1.015f,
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
            .background(themeDarkBg)
    ) {
        // Layer 1: Dynamic room backdrop selected in Character Studio (fills behind status & nav bars seamlessly!)
        TasfiaAnimatedBackdrop(background = settings.characterBackground)

        // Subtle atmospheric veil over the blurred outer room backdrop only
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to themeDarkBg.copy(alpha = 0.44f),
                        0.16f to themeDarkBg.copy(alpha = 0.16f),
                        0.82f to themeDarkBg.copy(alpha = 0.18f),
                        1.0f to themeDarkBg.copy(alpha = 0.50f)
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
                        color = themeDarkBg.copy(alpha = 0.70f),
                        border = BorderStroke(1.6.dp, themeAccent.copy(alpha = 0.88f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.fillMaxSize().testTag("home_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open menu",
                                tint = themeAccent,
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
                                        listOf(themeAccent, themeSecondary, themeTertiary)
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
                        color = themeDarkBg.copy(alpha = 0.70f),
                        border = BorderStroke(1.6.dp, themeAccent.copy(alpha = 0.88f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onOpenBuilder,
                            modifier = Modifier.fillMaxSize().testTag("home_builder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Open Code & Project Builder",
                                tint = themeAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Keep subtitle ALWAYS mounted so the character stage never jumps up on mic tap!
                Spacer(Modifier.height(1.dp))
                Text(
                    text = s.homeSubtitleIdle,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = GreatVibesFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Normal,
                        shadow = crispShadow
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Middle Slot: Sharp animated 8-pose character (head directly below subtitle, white sneakers cleanly above mic!)
            val livePose = resolveLivePose(
                defaultPoseIndex = settings.characterPoseIndex,
                phase = phase,
                handsFreeActive = handsFreeActive,
                isSleeping = false
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                TasfiaCharacterStage(
                    settings = settings,
                    pose = livePose,
                    showMoodChip = true,
                    onCharacterTap = null
                )

                if (screenSharing) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = themeDarkBg.copy(alpha = 0.86f),
                        border = BorderStroke(1.2.dp, themeAccent),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp, top = 8.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onStopScreenShare)
                            .testTag("home_live_screen_stop_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                            )
                            Text(
                                text = "LIVE SCREEN • বন্ধ করুন",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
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
                                0.0f to themeDarkBg.copy(alpha = 0.34f),
                                0.55f to themeDarkBg.copy(alpha = 0.12f),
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
                                0.45f to themeDarkBg.copy(alpha = 0.12f),
                                1.0f to themeDarkBg.copy(alpha = 0.36f)
                            )
                        )
                )

                // Slim translucent Weather/World-Clock pill floating just above the sneakers
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = 58.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                modifier = Modifier.weight(1.18f)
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
                                            s.homeTapSearchCountry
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
                                modifier = Modifier.weight(1.10f)
                            ) {
                                Text(
                                text = timeStr,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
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
                        color = themeDarkBg.copy(alpha = 0.72f),
                        border = BorderStroke(1.6.dp, themeAccent.copy(alpha = 0.88f)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        IconButton(
                            onClick = onOpenCamera,
                            modifier = Modifier.fillMaxSize().testTag("home_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = "Camera Vision",
                                tint = themeAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .scale(micPulse)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var triggeredLongPress = false
                                    holdProgress = 0f
                                    val timerJob = coroutineScope.launch {
                                        val holdDurationMs = 2000L
                                        val stepMs = 25L
                                        var elapsed = 0L
                                        while (elapsed < holdDurationMs) {
                                            delay(stepMs)
                                            elapsed += stepMs
                                            holdProgress = (elapsed.toFloat() / holdDurationMs.toFloat()).coerceIn(0f, 1f)
                                        }
                                        triggeredLongPress = true
                                        holdProgress = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        showScreenShareDialog = true
                                    }
                                    val up = waitForUpOrCancellation()
                                    timerJob.cancel()
                                    holdProgress = 0f
                                    if (!triggeredLongPress && up != null) {
                                        currentOnToggleMic()
                                    }
                                }
                            }
                            .testTag("home_mic_orb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            activeAccent.copy(alpha = if (handsFreeActive) 0.56f else 0.34f),
                                            themeDarkBg.copy(alpha = 0.88f),
                                            themeDarkBg.copy(alpha = 0.94f)
                                        )
                                    )
                                )
                                .border(2.2.dp, activeAccent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (screenSharing) Icons.Rounded.ScreenShare else Icons.Rounded.Mic,
                                contentDescription = if (handsFreeActive) "Stop listening (hold 2s for screen share)" else "Tap to speak (hold 2s for screen share)",
                                tint = Color.White,
                                modifier = Modifier.size(35.dp)
                            )
                        }

                        if (holdProgress > 0f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokePx = 4.dp.toPx()
                                drawArc(
                                    color = themeAccent,
                                    startAngle = -90f,
                                    sweepAngle = holdProgress * 360f,
                                    useCenter = false,
                                    topLeft = Offset(strokePx / 2f, strokePx / 2f),
                                    size = Size(size.width - strokePx, size.height - strokePx),
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = themeDarkBg.copy(alpha = 0.72f),
                        border = BorderStroke(1.6.dp, themeAccent.copy(alpha = 0.88f)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        IconButton(
                            onClick = onOpenChat,
                            modifier = Modifier.fillMaxSize().testTag("home_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = "Open Chat",
                                tint = themeAccent,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }

                Text(
                    text = when {
                        phase == AssistantPhase.THINKING -> s.homeThinking
                        phase == AssistantPhase.SPEAKING -> s.homeSpeaking
                        handsFreeActive -> s.homeHandsFreeOn
                        else -> s.homeTapToSpeak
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

    if (showScreenShareDialog) {
        ScreenShareOptionsDialog(
            screenSharing = screenSharing,
            onStartScreenShare = {
                showScreenShareDialog = false
                onRequestStartScreenShare()
            },
            onStopScreenShare = {
                showScreenShareDialog = false
                onStopScreenShare()
            },
            onDismiss = { showScreenShareDialog = false }
        )
    }
}

@Composable
private fun ScreenShareOptionsDialog(
    screenSharing: Boolean,
    onStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = if (screenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                contentDescription = null,
                tint = if (screenSharing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (screenSharing) "লাইভ স্ক্রিন শেয়ার চালু আছে" else "স্ক্রিন শেয়ার অপশন",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Text(
                text = if (screenSharing) {
                    "Tasfiya Ai এখন আপনার ফোনের স্ক্রিন লাইভ দেখতে পাচ্ছে এবং আপনার কথা অনুযায়ী উত্তর ও কন্ট্রোল করতে পারবে। আপনি কি স্ক্রিন শেয়ার বন্ধ করতে চান?"
                } else {
                    "স্ক্রিন শেয়ার চালু করলে Tasfiya Ai আপনার স্ক্রিনে কী হচ্ছে তা লাইভ দেখতে পারবে, প্রশ্ন করলে সাথে সাথে উত্তর দেবে এবং আপনার কথা অনুযায়ী স্ক্রিন নিয়ন্ত্রণ করতে পারবে।"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = if (screenSharing) onStopScreenShare else onStartScreenShare,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (screenSharing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    contentColor = if (screenSharing) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("screen_share_dialog_action_btn")
            ) {
                Text(
                    text = if (screenSharing) "স্ক্রিন শেয়ার বন্ধ করুন" else "স্ক্রিন শেয়ার চালু করুন",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("screen_share_dialog_cancel_btn")
            ) {
                Text("বাতিল", color = Color.White.copy(alpha = 0.8f))
            }
        }
    )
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

    val s = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(s.worldWeatherTitle) },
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
                    label = { Text(s.searchCityHint) },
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
                            SimpleDateFormat("hh:mm a", Locale.US).apply {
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
                Text(s.close)
            }
        }
    )
}
