package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import com.example.R
import com.example.data.AssistantSettings
import com.example.data.CharacterAvatar
import com.example.data.CharacterBackground
import com.example.data.TasfiaPose
import com.example.tools.AssistantPhase
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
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

private data class BlinkOverlaySpec(
    val overlayRes: Int,
    val cropXNorm: Float, // left offset / 1024
    val cropYNorm: Float, // top offset / 1536
    val cropWNorm: Float, // width / 1024
    val cropHNorm: Float  // height / 1536
)

/**
 * Exact feathered closed-eye portrait patch coordinates matching each 1024x1536 portrait
 * so blinking preserves every wispy hair strand, blush tone, eyeshadow, and eyelash.
 */
private fun blinkOverlayFor(avatar: CharacterAvatar): BlinkOverlaySpec = when (avatar) {
    CharacterAvatar.MAIN_HERO -> BlinkOverlaySpec(
        overlayRes = R.drawable.blink_overlay_hero,
        cropXNorm = 300f / 1024f,
        cropYNorm = 0f / 1536f,
        cropWNorm = 360f / 1024f,
        cropHNorm = 360f / 1536f
    )
    CharacterAvatar.GAMER_GIRL -> BlinkOverlaySpec(
        overlayRes = R.drawable.blink_overlay_gamer_girl,
        cropXNorm = 320f / 1024f,
        cropYNorm = 0f / 1536f,
        cropWNorm = 360f / 1024f,
        cropHNorm = 360f / 1536f
    )
    CharacterAvatar.GAMING_LOVE -> BlinkOverlaySpec(
        overlayRes = R.drawable.blink_overlay_gaming_love,
        cropXNorm = 295f / 1024f,
        cropYNorm = 270f / 1536f,
        cropWNorm = 360f / 1024f,
        cropHNorm = 360f / 1536f
    )
    CharacterAvatar.GAMING_ZONE -> BlinkOverlaySpec(
        overlayRes = R.drawable.blink_overlay_gaming_zone,
        cropXNorm = 280f / 1024f,
        cropYNorm = 90f / 1536f,
        cropWNorm = 360f / 1024f,
        cropHNorm = 360f / 1536f
    )
}

private data class HairZone(
    val cx: Float, // normalized 0..1 on 1024x1536 portrait
    val cy: Float,
    val rx: Float,
    val ry: Float,
    val dirBias: Float,   // +1 blows gently right, -1 blows gently left
    val ampPx: Float,     // subtle breeze sway in 1024px portrait units (~6..11px ≈ 2..4dp on screen)
    val freqMul: Float,   // gentle ripple variance per strand region
    val phaseOffset: Float
)

private data class HairBreezeSpec(
    // Strict face/head/lips lock oval where displacement is ALWAYS 0.0f
    val lockCx: Float,
    val lockCy: Float,
    val lockRx: Float,
    val lockRy: Float,
    val zones: List<HairZone>
)

private fun hairBreezeSpecFor(avatar: CharacterAvatar): HairBreezeSpec = when (avatar) {
    CharacterAvatar.MAIN_HERO -> HairBreezeSpec(
        lockCx = 0.47f, lockCy = 0.115f, lockRx = 0.105f, lockRy = 0.085f,
        zones = listOf(
            // Left long curly hair cascading over shoulder & arm
            HairZone(cx = 0.34f, cy = 0.30f, rx = 0.095f, ry = 0.18f, dirBias = -1f, ampPx = 10f, freqMul = 1.0f, phaseOffset = 0.0f),
            // Right wavy hair cascading over right shoulder
            HairZone(cx = 0.62f, cy = 0.19f, rx = 0.085f, ry = 0.12f, dirBias = 1f, ampPx = 9f, freqMul = 1.15f, phaseOffset = 1.1f),
            // Lower wispy hair ends near chest/left sleeve
            HairZone(cx = 0.37f, cy = 0.43f, rx = 0.080f, ry = 0.09f, dirBias = -1f, ampPx = 8f, freqMul = 0.85f, phaseOffset = 2.0f)
        )
    )
    CharacterAvatar.GAMER_GIRL -> HairBreezeSpec(
        lockCx = 0.50f, lockCy = 0.125f, lockRx = 0.095f, lockRy = 0.080f,
        zones = listOf(
            // Left flowing long hair down past shoulder & torso
            HairZone(cx = 0.37f, cy = 0.27f, rx = 0.085f, ry = 0.16f, dirBias = -1f, ampPx = 9.5f, freqMul = 1.0f, phaseOffset = 0.3f),
            // Right sweeping strands beside shoulder & hand
            HairZone(cx = 0.64f, cy = 0.21f, rx = 0.085f, ry = 0.12f, dirBias = 1f, ampPx = 9.5f, freqMul = 1.2f, phaseOffset = 1.4f),
            // Subtle upper-right fluttering lock
            HairZone(cx = 0.62f, cy = 0.12f, rx = 0.065f, ry = 0.055f, dirBias = 1f, ampPx = 6f, freqMul = 1.3f, phaseOffset = 0.7f)
        )
    )
    CharacterAvatar.GAMING_LOVE -> HairBreezeSpec(
        lockCx = 0.47f, lockCy = 0.305f, lockRx = 0.105f, lockRy = 0.090f,
        zones = listOf(
            // Left wispy strands fluttering beside face & knee
            HairZone(cx = 0.33f, cy = 0.39f, rx = 0.080f, ry = 0.17f, dirBias = -1f, ampPx = 9.5f, freqMul = 1.05f, phaseOffset = 0.0f),
            // Right flowing ponytail waves behind shoulder & back
            HairZone(cx = 0.68f, cy = 0.31f, rx = 0.125f, ry = 0.16f, dirBias = 1f, ampPx = 11.5f, freqMul = 0.95f, phaseOffset = 1.0f),
            // Long lower tail tips behind elbow
            HairZone(cx = 0.74f, cy = 0.50f, rx = 0.095f, ry = 0.13f, dirBias = 1f, ampPx = 10f, freqMul = 1.15f, phaseOffset = 2.2f)
        )
    )
    CharacterAvatar.GAMING_ZONE -> HairBreezeSpec(
        lockCx = 0.46f, lockCy = 0.180f, lockRx = 0.098f, lockRy = 0.080f,
        zones = listOf(
            // Left long curly waterfall beside arm
            HairZone(cx = 0.33f, cy = 0.34f, rx = 0.085f, ry = 0.20f, dirBias = -1f, ampPx = 10.5f, freqMul = 1.0f, phaseOffset = 0.2f),
            // Right airy hair strands sweeping past shoulder
            HairZone(cx = 0.62f, cy = 0.22f, rx = 0.090f, ry = 0.11f, dirBias = 1f, ampPx = 9.5f, freqMul = 1.2f, phaseOffset = 1.3f),
            // Lower curls near waist/bed edge
            HairZone(cx = 0.32f, cy = 0.49f, rx = 0.065f, ry = 0.09f, dirBias = -1f, ampPx = 8f, freqMul = 0.9f, phaseOffset = 2.1f)
        )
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
 * - ZERO body bobbing, swaying, lip movement, or jumping when idle or tapping mic.
 * - All 4 portraits share exact 1024x1536 ContentScale.Fit full-body framing.
 * - True transparent eye-only blink patches (~1.9% alpha area) so ONLY eyelids & lashes move.
 * - Silky native drawBitmapMesh breeze animation strictly on the left & right flowing hair strands.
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val accent = poseAccentColor(pose)
    val heroRes = avatarDrawableRes(settings.characterAvatar)
    val blinkSpec = remember(settings.characterAvatar) { blinkOverlayFor(settings.characterAvatar) }
    val hairSpec = remember(settings.characterAvatar) { hairBreezeSpecFor(settings.characterAvatar) }
    val blinkBitmap = ImageBitmap.imageResource(id = blinkSpec.overlayRes)
    val heroBitmap = remember(heroRes) {
        val opts = android.graphics.BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        android.graphics.BitmapFactory.decodeResource(context.resources, heroRes, opts)
    }
    val fixedScale = settings.characterScale.coerceIn(0.75f, 1.25f)

    // Pre-allocated mesh arrays for zero-GC 60fps drawBitmapMesh hair breeze
    val meshCols = 24
    val meshRows = 36
    val meshVerts = remember { FloatArray((meshCols + 1) * (meshRows + 1) * 2) }
    val meshPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG) }

    // Natural human-like blink timing (crisp close -> brief full shut -> smooth open, occasional double blink)
    val blinkProgress = remember { Animatable(0f) }
    LaunchedEffect(settings.characterAvatar) {
        blinkProgress.snapTo(0f)
        while (true) {
            delay(Random.nextLong(2900L, 5400L))
            blinkProgress.animateTo(1f, tween(durationMillis = 65, easing = FastOutLinearInEasing))
            delay(50L)
            blinkProgress.animateTo(0f, tween(durationMillis = 85, easing = LinearOutSlowInEasing))
            if (Random.nextFloat() < 0.22f) {
                delay(130L)
                blinkProgress.animateTo(1f, tween(durationMillis = 60, easing = FastOutLinearInEasing))
                delay(45L)
                blinkProgress.animateTo(0f, tween(durationMillis = 80, easing = LinearOutSlowInEasing))
            }
        }
    }

    // Gentle ambient phase driving BOTH hair breeze waves & butterflies/bubbles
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
        // Soft static radial mood glow behind character (zero movement/shake!)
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
                        // 100% STILL body & head — zero bobbing, swaying, or jumping!
                        translationY = 0f
                        rotationZ = 0f
                        scaleX = fixedScale
                        scaleY = fixedScale
                    }
                    .alpha(settings.characterOpacity.coerceIn(0.35f, 1.0f))
                    .clickable(onClick = onCharacterTap)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val bmp = heroBitmap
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

                    if (bmp != null) {
                        val tau = (kotlin.math.PI * 2.0).toFloat()
                        val scaleFactor = drawW / 1024f
                        val slowGust = sin(ambientTime * tau * 3f) * 0.65f + 0.35f * sin(ambientTime * tau * 5f + 0.8f)

                        var idx = 0
                        for (row in 0..meshRows) {
                            val v = row.toFloat() / meshRows.toFloat()
                            val edgeY = (v / 0.04f).coerceIn(0f, 1f) * ((1f - v) / 0.04f).coerceIn(0f, 1f)
                            for (col in 0..meshCols) {
                                val u = col.toFloat() / meshCols.toFloat()
                                val edgeX = (u / 0.04f).coerceIn(0f, 1f) * ((1f - u) / 0.04f).coerceIn(0f, 1f)
                                val borderFade = edgeX * edgeY

                                // 100% LOCKED center face, eyes, eyebrows, nose, lips, mouth, chin & neck
                                val fdx = (u - hairSpec.lockCx) / hairSpec.lockRx
                                val fdy = (v - hairSpec.lockCy) / hairSpec.lockRy
                                val faceDistSq = fdx * fdx + fdy * fdy
                                val faceLock = ((faceDistSq - 0.92f) / 0.55f).coerceIn(0f, 1f)

                                var totalDx = 0f
                                var totalDy = 0f
                                if (borderFade > 0.001f && faceLock > 0.001f) {
                                    for (z in hairSpec.zones) {
                                        val dxn = (u - z.cx) / z.rx
                                        val dyn = (v - z.cy) / z.ry
                                        val d2 = dxn * dxn + dyn * dyn
                                        if (d2 < 1.0f) {
                                            // Smooth cosine bell falloff inside each hair curtain
                                            val w = (0.5f + 0.5f * cos(kotlin.math.PI.toFloat() * d2)).let { it * it }
                                            // Travelling vertical breeze ripple flowing downward along the strands
                                            val strandWave = sin(
                                                ambientTime * tau * 4f * z.freqMul - v * 11f + z.phaseOffset
                                            )
                                            val sway = (0.55f * strandWave + 0.45f * slowGust) * z.dirBias
                                            totalDx += z.ampPx * scaleFactor * sway * w
                                            totalDy += z.ampPx * 0.18f * scaleFactor * cos(ambientTime * tau * 3f + v * 9f + z.phaseOffset) * w
                                        }
                                    }
                                    totalDx *= borderFade * faceLock
                                    totalDy *= borderFade * faceLock
                                }

                                meshVerts[idx++] = left + u * drawW + totalDx
                                meshVerts[idx++] = top + v * drawH + totalDy
                            }
                        }

                        drawContext.canvas.nativeCanvas.drawBitmapMesh(
                            bmp,
                            meshCols,
                            meshRows,
                            meshVerts,
                            0,
                            null,
                            0,
                            meshPaint
                        )
                    }

                    // Pixel-locked TRUE eye-only blink patch (~1.9% alpha area — ZERO lip/mouth/hair/body shift!)
                    val closeAlpha = blinkProgress.value.coerceIn(0f, 1f)
                    if (closeAlpha > 0.01f) {
                        val dstX = (left + blinkSpec.cropXNorm * drawW).roundToInt()
                        val dstY = (top + blinkSpec.cropYNorm * drawH).roundToInt()
                        val dstW = (blinkSpec.cropWNorm * drawW).roundToInt().coerceAtLeast(1)
                        val dstH = (blinkSpec.cropHNorm * drawH).roundToInt().coerceAtLeast(1)

                        drawImage(
                            image = blinkBitmap,
                            dstOffset = IntOffset(dstX, dstY),
                            dstSize = IntSize(dstW, dstH),
                            alpha = closeAlpha
                        )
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
        val tau = (kotlin.math.PI * 2.0).toFloat()

        // 1. Soft translucent glowing bubbles drifting upward gently
        for (b in bubbles) {
            val progress = (b.yOffset + phase * b.speed) % 1f
            val y = h * (1.06f - progress * 1.16f)
            val x = w * b.xSeed + sin(progress * tau * 1.5f + b.xSeed * 12f) * b.wobble.dp.toPx()
            val edgeFade = sin(progress * kotlin.math.PI.toFloat()).coerceIn(0f, 1f)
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
            val alpha = (0.38f + 0.28f * sin(t * kotlin.math.PI.toFloat())).coerceIn(0.18f, 0.66f)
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
