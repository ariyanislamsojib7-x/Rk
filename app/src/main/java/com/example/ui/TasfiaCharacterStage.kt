package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssistantSettings
import com.example.data.CharacterAvatar
import com.example.data.CharacterBackground
import com.example.data.TasfiaPose
import com.example.tools.AssistantPhase
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

fun backgroundDrawableRes(bg: CharacterBackground): Int = when (bg) {
    CharacterBackground.PURPLE_ROOM -> R.drawable.taspiya_home_hero
    CharacterBackground.STARLIGHT_BALCONY -> R.drawable.bg_tasfia_starlight
    CharacterBackground.AURORA_STUDIO -> R.drawable.bg_tasfia_aurora
}

fun avatarDrawableRes(avatar: CharacterAvatar): Int = when (avatar) {
    CharacterAvatar.MAIN_HERO -> R.drawable.taspiya_home_hero
    CharacterAvatar.GAMER_GIRL -> R.drawable.tasfiya_char_gamer_girl
    CharacterAvatar.GAMING_LOVE -> R.drawable.tasfiya_char_gaming_love
    CharacterAvatar.GAMING_ZONE -> R.drawable.tasfiya_char_gaming_zone
}

fun resolveLivePose(
    defaultPoseIndex: Int,
    phase: AssistantPhase,
    handsFreeActive: Boolean,
    isSleeping: Boolean
): TasfiaPose = when {
    isSleeping -> TasfiaPose.RELAXED
    phase == AssistantPhase.SPEAKING -> TasfiaPose.TALKING
    phase == AssistantPhase.LISTENING || handsFreeActive -> TasfiaPose.LISTENING
    phase == AssistantPhase.THINKING || phase == AssistantPhase.EXECUTING -> TasfiaPose.THINKING
    else -> TasfiaPose.fromIndex(defaultPoseIndex)
}

fun poseIcon(pose: TasfiaPose): ImageVector = when (pose) {
    TasfiaPose.NORMAL -> Icons.Rounded.AutoAwesome
    TasfiaPose.HAPPY -> Icons.Rounded.SentimentSatisfiedAlt
    TasfiaPose.TALKING -> Icons.Rounded.GraphicEq
    TasfiaPose.LISTENING -> Icons.Rounded.Hearing
    TasfiaPose.GREETING -> Icons.Rounded.WavingHand
    TasfiaPose.THINKING -> Icons.Rounded.Psychology
    TasfiaPose.RELAXED -> Icons.Rounded.Spa
    TasfiaPose.SPECIAL -> Icons.Rounded.AutoAwesome
}

fun poseAccentColor(pose: TasfiaPose): Color = when (pose) {
    TasfiaPose.NORMAL -> Color(0xFF38BDF8)
    TasfiaPose.HAPPY -> Color(0xFFF472B6)
    TasfiaPose.TALKING -> Color(0xFFA78BFA)
    TasfiaPose.LISTENING -> StatusEmerald
    TasfiaPose.GREETING -> Color(0xFFFBBF24)
    TasfiaPose.THINKING -> StatusAmber
    TasfiaPose.RELAXED -> Color(0xFF818CF8)
    TasfiaPose.SPECIAL -> Color(0xFFE879F9)
}

private data class EyeSpec(
    val cx: Float, // normalized X (0..1) on 1024x1536 portrait
    val cy: Float, // normalized Y (0..1) on 1024x1536 portrait
    val w: Float,  // normalized width
    val h: Float,  // normalized height
    val tiltDeg: Float
)

private data class CharacterEyeProfile(
    val leftEye: EyeSpec,
    val rightEye: EyeSpec,
    val skinLight: Color,
    val skinCrease: Color,
    val lashColor: Color
)

/**
 * Pixel-verified normalized eye coordinates for all four 1024x1536 portraits
 * so natural human eyelid blinking aligns accurately at every screen size.
 */
private fun eyeProfileFor(avatar: CharacterAvatar): CharacterEyeProfile = when (avatar) {
    CharacterAvatar.MAIN_HERO -> CharacterEyeProfile(
        leftEye = EyeSpec(cx = 0.440f, cy = 0.102f, w = 0.048f, h = 0.022f, tiltDeg = -18f),
        rightEye = EyeSpec(cx = 0.502f, cy = 0.087f, w = 0.050f, h = 0.023f, tiltDeg = -18f),
        skinLight = Color(0xFFFBE7EE),
        skinCrease = Color(0xFFE0BEC9),
        lashColor = Color(0xFF220E19)
    )
    CharacterAvatar.GAMER_GIRL -> CharacterEyeProfile(
        leftEye = EyeSpec(cx = 0.467f, cy = 0.105f, w = 0.044f, h = 0.019f, tiltDeg = -19f),
        rightEye = EyeSpec(cx = 0.518f, cy = 0.093f, w = 0.046f, h = 0.019f, tiltDeg = -19f),
        skinLight = Color(0xFFFCEAF2),
        skinCrease = Color(0xFFDDBAC8),
        lashColor = Color(0xFF200D18)
    )
    CharacterAvatar.GAMING_LOVE -> CharacterEyeProfile(
        leftEye = EyeSpec(cx = 0.425f, cy = 0.288f, w = 0.050f, h = 0.022f, tiltDeg = 12f),
        rightEye = EyeSpec(cx = 0.502f, cy = 0.294f, w = 0.054f, h = 0.022f, tiltDeg = 10f),
        skinLight = Color(0xFFFBE7EC),
        skinCrease = Color(0xFFD6B2C0),
        lashColor = Color(0xFF23101B)
    )
    CharacterAvatar.GAMING_ZONE -> CharacterEyeProfile(
        leftEye = EyeSpec(cx = 0.419f, cy = 0.181f, w = 0.049f, h = 0.021f, tiltDeg = -19f),
        rightEye = EyeSpec(cx = 0.488f, cy = 0.167f, w = 0.052f, h = 0.021f, tiltDeg = -19f),
        skinLight = Color(0xFFFCEAF2),
        skinCrease = Color(0xFFDCBAC8),
        lashColor = Color(0xFF22101A)
    )
}

@Composable
fun TasfiaAnimatedBackdrop(
    background: CharacterBackground,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = backgroundDrawableRes(background)),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .blur(if (background == CharacterBackground.PURPLE_ROOM) 22.dp else 4.dp)
    )
}

/**
 * Full-body STILL character stage for Tasfiya Ai:
 * - Zero body bobbing, swaying, or jumping when idle or tapping the mic button.
 * - All 4 portraits share exact 1024x1536 ContentScale.Fit full-body framing.
 * - Realistic human-like eyelid blinking (random intervals + occasional double blink).
 * - Gentle translucent butterflies & glowing bubbles drifting subtly across the screen.
 */
@Composable
fun TasfiaCharacterStage(
    settings: AssistantSettings,
    pose: TasfiaPose,
    modifier: Modifier = Modifier,
    showMoodChip: Boolean = true,
    onCharacterTap: () -> Unit = {}
) {
    val accent = poseAccentColor(pose)
    val heroRes = avatarDrawableRes(settings.characterAvatar)
    val eyeProfile = remember(settings.characterAvatar) { eyeProfileFor(settings.characterAvatar) }
    val fixedScale = settings.characterScale.coerceIn(0.75f, 1.25f)

    // Natural human-like eyelid blink animation (0f = eyes open, 1f = eyes smoothly closed)
    val blinkProgress = remember { Animatable(0f) }
    LaunchedEffect(settings.characterAvatar) {
        blinkProgress.snapTo(0f)
        while (true) {
            delay(Random.nextLong(2600L, 4400L))
            // Natural quick close -> brief rest -> slightly softer open
            blinkProgress.animateTo(1f, tween(durationMillis = 85, easing = FastOutSlowInEasing))
            delay(40L)
            blinkProgress.animateTo(0f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
            // ~22% chance of an authentic human double-blink
            if (Random.nextFloat() < 0.22f) {
                delay(120L)
                blinkProgress.animateTo(1f, tween(durationMillis = 80, easing = FastOutSlowInEasing))
                delay(35L)
                blinkProgress.animateTo(0f, tween(durationMillis = 115, easing = FastOutSlowInEasing))
            }
        }
    }

    // Gentle ambient butterfly & bubble drift phase
    val ambientTransition = rememberInfiniteTransition(label = "tasfiya_ambient")
    val ambientTime by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing)
        ),
        label = "ambient_time"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Soft static radial mood glow behind character (no movement/shake!)
        if (pose == TasfiaPose.TALKING || pose == TasfiaPose.LISTENING || pose == TasfiaPose.THINKING || pose == TasfiaPose.SPECIAL) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.42f),
                        radius = size.width * 0.56f
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = size.width * 0.56f
                )
            }
        }

        AnimatedVisibility(
            visible = settings.characterVisible,
            enter = fadeIn(tween(360)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // 100% STILL — zero bobbing, zero swaying, zero jumping!
                        translationY = 0f
                        rotationZ = 0f
                        scaleX = fixedScale
                        scaleY = fixedScale
                    }
                    .alpha(settings.characterOpacity.coerceIn(0.35f, 1.0f))
            ) {
                Image(
                    painter = painterResource(id = heroRes),
                    contentDescription = "${settings.assistantName} — ${settings.characterAvatar.label}",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onCharacterTap)
                )

                // Realistic eyelid blink overlay locked pixel-for-pixel to the 1024x1536 ContentScale.Fit rect
                val closeFrac = blinkProgress.value
                if (closeFrac > 0.01f) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val imgAspect = 1024f / 1536f
                        val viewAspect = if (size.height > 0f) size.width / size.height else imgAspect
                        val drawW: Float
                        val drawH: Float
                        if (viewAspect > imgAspect) {
                            drawH = size.height
                            drawW = drawH * imgAspect
                        } else {
                            drawW = size.width
                            drawH = drawW / imgAspect
                        }
                        val left = (size.width - drawW) * 0.5f
                        val top = (size.height - drawH) * 0.5f

                        drawRealisticEyelid(left, top, drawW, drawH, eyeProfile.leftEye, eyeProfile, closeFrac)
                        drawRealisticEyelid(left, top, drawW, drawH, eyeProfile.rightEye, eyeProfile, closeFrac)
                    }
                }
            }
        }

        // Gentle floating bubbles & glowing purple butterflies floating softly over the screen
        AmbientButterfliesAndBubblesOverlay(
            phase = ambientTime,
            modifier = Modifier.fillMaxSize()
        )

        if (showMoodChip && settings.characterVisible) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF0A1026).copy(alpha = 0.58f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onCharacterTap)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(accent, CircleShape)
                    )
                    Icon(
                        imageVector = poseIcon(pose),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = pose.moodTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawRealisticEyelid(
    offsetX: Float,
    offsetY: Float,
    drawW: Float,
    drawH: Float,
    eye: EyeSpec,
    profile: CharacterEyeProfile,
    closeFrac: Float
) {
    val cx = offsetX + eye.cx * drawW
    val cy = offsetY + eye.cy * drawH
    val eyeW = eye.w * drawW
    val eyeH = eye.h * drawH
    val lidHeight = eyeH * closeFrac.coerceIn(0f, 1.05f)
    if (lidHeight < 0.5f) return

    rotate(degrees = eye.tiltDeg, pivot = Offset(cx, cy)) {
        val topY = cy - eyeH * 0.56f
        val bottomY = topY + lidHeight * 1.12f

        val lidPath = Path().apply {
            moveTo(cx - eyeW * 0.58f, topY)
            quadraticTo(cx, topY - eyeH * 0.14f, cx + eyeW * 0.58f, topY)
            lineTo(cx + eyeW * 0.56f, bottomY - lidHeight * 0.16f)
            // Soft curved lower eyelid closure edge
            quadraticTo(cx, bottomY + eyeH * 0.16f * closeFrac, cx - eyeW * 0.56f, bottomY - lidHeight * 0.16f)
            close()
        }

        drawPath(
            path = lidPath,
            brush = Brush.verticalGradient(
                colors = listOf(profile.skinCrease.copy(alpha = 0.96f), profile.skinLight.copy(alpha = 0.98f)),
                startY = topY,
                endY = bottomY
            )
        )

        // Subtle dark eyelash sweep moving down with the closing lid
        val lashCurve = Path().apply {
            moveTo(cx - eyeW * 0.54f, bottomY - lidHeight * 0.16f)
            quadraticTo(cx, bottomY + eyeH * 0.18f * closeFrac, cx + eyeW * 0.54f, bottomY - lidHeight * 0.16f)
        }
        drawPath(
            path = lashCurve,
            color = profile.lashColor.copy(alpha = 0.85f * closeFrac.coerceIn(0.2f, 1f)),
            style = Stroke(width = (eyeH * 0.14f).coerceAtLeast(1.8f), cap = StrokeCap.Round)
        )

        // Very faint warm crease line near the top lid
        if (closeFrac > 0.35f) {
            val creasePath = Path().apply {
                moveTo(cx - eyeW * 0.40f, topY + eyeH * 0.18f)
                quadraticTo(cx, topY + eyeH * 0.06f, cx + eyeW * 0.40f, topY + eyeH * 0.18f)
            }
            drawPath(
                path = creasePath,
                color = profile.skinCrease.copy(alpha = 0.45f * closeFrac),
                style = Stroke(width = (eyeH * 0.06f).coerceAtLeast(1f), cap = StrokeCap.Round)
            )
        }
    }
}

private data class AmbientBubble(
    val xSeed: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speed: Float,
    val wobble: Float,
    val tint: Color
)

private data class AmbientButterfly(
    val xStart: Float,
    val yStart: Float,
    val sizeDp: Float,
    val speed: Float,
    val flapFreq: Float,
    val tint: Color,
    val secondary: Color
)

@Composable
private fun AmbientButterfliesAndBubblesOverlay(
    phase: Float,
    modifier: Modifier = Modifier
) {
    val bubbles = remember {
        listOf(
            AmbientBubble(0.11f, 0.10f, 9f, 1.0f, 14f, Color(0xFFC084FC)),
            AmbientBubble(0.22f, 0.55f, 6f, 1.3f, 10f, Color(0xFF93C5FD)),
            AmbientBubble(0.84f, 0.25f, 11f, 0.9f, 16f, Color(0xFFE879F9)),
            AmbientBubble(0.76f, 0.72f, 7f, 1.4f, 12f, Color(0xFFA78BFA)),
            AmbientBubble(0.38f, 0.85f, 5f, 1.2f, 9f, Color(0xFF67E8F9)),
            AmbientBubble(0.64f, 0.42f, 8f, 1.05f, 13f, Color(0xFFC4B5FD)),
            AmbientBubble(0.92f, 0.60f, 6.5f, 1.25f, 11f, Color(0xFFF0ABFC)),
            AmbientBubble(0.08f, 0.78f, 7.5f, 1.15f, 12f, Color(0xFFA5B4FC)),
            AmbientBubble(0.50f, 0.18f, 5.5f, 1.35f, 8f, Color(0xFFD8B4FE))
        )
    }
    val butterflies = remember {
        listOf(
            AmbientButterfly(0.14f, 0.22f, 13f, 1.0f, 16f, Color(0xFFC084FC), Color(0xFFF0ABFC)),
            AmbientButterfly(0.82f, 0.18f, 12f, 1.1f, 19f, Color(0xFFA855F7), Color(0xFF93C5FD)),
            AmbientButterfly(0.10f, 0.62f, 10.5f, 0.9f, 14f, Color(0xFFE879F9), Color(0xFFC4B5FD)),
            AmbientButterfly(0.88f, 0.56f, 11.5f, 1.2f, 18f, Color(0xFF818CF8), Color(0xFFF5D0FE)),
            AmbientButterfly(0.30f, 0.36f, 9.5f, 0.85f, 15f, Color(0xFFD8B4FE), Color(0xFF7DD3FC))
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tau = (PI * 2.0).toFloat()

        // 1. Soft translucent glowing bubbles drifting upward gently
        for (b in bubbles) {
            val progress = (b.yOffset + phase * b.speed) % 1f
            val y = h * (1.06f - progress * 1.16f)
            val x = w * b.xSeed + sin(progress * tau * 1.5f + b.xSeed * 12f) * b.wobble.dp.toPx()
            val edgeFade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
            val r = b.radiusDp.dp.toPx()
            val alpha = 0.24f * edgeFade

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = alpha * 0.6f), b.tint.copy(alpha = alpha * 0.35f), Color.Transparent),
                    center = Offset(x - r * 0.25f, y - r * 0.25f),
                    radius = r * 1.15f
                ),
                center = Offset(x, y),
                radius = r
            )
            drawCircle(
                color = b.tint.copy(alpha = alpha * 1.35f),
                center = Offset(x, y),
                radius = r,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = alpha * 1.6f),
                center = Offset(x - r * 0.32f, y - r * 0.30f),
                radius = r * 0.22f
            )
        }

        // 2. Delicate fluttering violet butterflies drifting softly around the edges
        for ((idx, bf) in butterflies.withIndex()) {
            val t = (phase * bf.speed + idx * 0.21f) % 1f
            val x = w * bf.xStart + sin(t * tau + idx) * (w * 0.08f)
            val y = h * bf.yStart + cos(t * tau * 1.2f + idx * 2f) * (h * 0.045f)
            val wingSpan = bf.sizeDp.dp.toPx()
            val flap = 0.28f + 0.72f * abs(sin(phase * tau * bf.flapFreq + idx * 1.7f))
            val alpha = (0.38f + 0.28f * sin(t * PI.toFloat())).coerceIn(0.18f, 0.66f)
            val tilt = sin(t * tau + idx) * 18f

            rotate(degrees = tilt, pivot = Offset(x, y)) {
                // Soft glow halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(bf.tint.copy(alpha = alpha * 0.42f), Color.Transparent),
                        center = Offset(x, y),
                        radius = wingSpan * 1.35f
                    ),
                    center = Offset(x, y),
                    radius = wingSpan * 1.35f
                )
                // Left upper & lower wings
                val leftUpper = Path().apply {
                    moveTo(x, y)
                    cubicTo(
                        x - wingSpan * 0.65f * flap, y - wingSpan * 0.85f,
                        x - wingSpan * 1.15f * flap, y - wingSpan * 0.25f,
                        x - wingSpan * 0.22f * flap, y + wingSpan * 0.12f
                    )
                    close()
                }
                val rightUpper = Path().apply {
                    moveTo(x, y)
                    cubicTo(
                        x + wingSpan * 0.65f * flap, y - wingSpan * 0.85f,
                        x + wingSpan * 1.15f * flap, y - wingSpan * 0.25f,
                        x + wingSpan * 0.22f * flap, y + wingSpan * 0.12f
                    )
                    close()
                }
                val leftLower = Path().apply {
                    moveTo(x, y + wingSpan * 0.05f)
                    cubicTo(
                        x - wingSpan * 0.68f * flap, y + wingSpan * 0.22f,
                        x - wingSpan * 0.56f * flap, y + wingSpan * 0.78f,
                        x - wingSpan * 0.08f * flap, y + wingSpan * 0.42f
                    )
                    close()
                }
                val rightLower = Path().apply {
                    moveTo(x, y + wingSpan * 0.05f)
                    cubicTo(
                        x + wingSpan * 0.68f * flap, y + wingSpan * 0.22f,
                        x + wingSpan * 0.56f * flap, y + wingSpan * 0.78f,
                        x + wingSpan * 0.08f * flap, y + wingSpan * 0.42f
                    )
                    close()
                }
                drawPath(leftUpper, bf.tint.copy(alpha = alpha))
                drawPath(rightUpper, bf.tint.copy(alpha = alpha))
                drawPath(leftLower, bf.secondary.copy(alpha = alpha * 0.9f))
                drawPath(rightLower, bf.secondary.copy(alpha = alpha * 0.9f))
                // Tiny glowing body
                drawOval(
                    color = Color.White.copy(alpha = alpha * 0.85f),
                    topLeft = Offset(x - 1.2.dp.toPx(), y - wingSpan * 0.22f),
                    size = Size(2.4.dp.toPx(), wingSpan * 0.55f)
                )
            }
        }
    }
}
