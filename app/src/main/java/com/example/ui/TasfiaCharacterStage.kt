package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import kotlin.math.cos
import kotlin.math.sin

fun backgroundDrawableRes(bg: CharacterBackground): Int = when (bg) {
    CharacterBackground.PURPLE_ROOM -> R.drawable.taspiya_home_hero
    CharacterBackground.STARLIGHT_BALCONY -> R.drawable.bg_tasfia_starlight
    CharacterBackground.AURORA_STUDIO -> R.drawable.bg_tasfia_aurora
}

fun avatarDrawableRes(avatar: CharacterAvatar): Int = when (avatar) {
    CharacterAvatar.MAIN_HERO -> R.drawable.taspiya_home_hero
    CharacterAvatar.WAVE_PORTRAIT -> R.drawable.tasfia_avatar_wave
    CharacterAvatar.CHIBI_DOLL -> R.drawable.tasfia_pose_chibi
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

/**
 * Full-body animated 8-pose character renderer for TASFIA AI.
 * Supports smooth idle breathing, talking pulse, listening aura, greeting wave tilt,
 * thinking float, custom scale, opacity, animation speed, and 3 room backgrounds.
 */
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

@Composable
fun TasfiaCharacterStage(
    settings: AssistantSettings,
    pose: TasfiaPose,
    modifier: Modifier = Modifier,
    showMoodChip: Boolean = true,
    onCharacterTap: () -> Unit = {}
) {
    val speedFactor = settings.characterAnimSpeed.coerceIn(0.4f, 2.0f)
    val baseDuration = (2800f / speedFactor).toInt().coerceIn(700, 5200)
    val infinite = rememberInfiniteTransition(label = "tasfia_pose_engine")

    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = baseDuration, easing = LinearEasing)
        ),
        label = "breath_phase"
    )
    val talkPulse by infinite.animateFloat(
        initialValue = 0.99f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (260f / speedFactor).toInt().coerceIn(140, 600), easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "talk_pulse"
    )

    val idleOn = settings.characterIdleAnim
    val translationY = when (pose) {
        TasfiaPose.NORMAL, TasfiaPose.RELAXED -> if (idleOn) sin(breathPhase) * 6f else 0f
        TasfiaPose.HAPPY, TasfiaPose.SPECIAL -> sin(breathPhase * 2f) * 10f
        TasfiaPose.TALKING -> sin(breathPhase * 3f) * 4f
        TasfiaPose.LISTENING -> sin(breathPhase * 1.4f) * 3f
        TasfiaPose.GREETING -> sin(breathPhase * 2.2f) * 7f
        TasfiaPose.THINKING -> sin(breathPhase * 0.9f) * 5f
    }
    val rotationZ = when (pose) {
        TasfiaPose.GREETING -> sin(breathPhase * 2.2f) * 2.0f
        TasfiaPose.THINKING -> sin(breathPhase) * 1.2f
        TasfiaPose.HAPPY -> sin(breathPhase * 1.8f) * 1.1f
        TasfiaPose.SPECIAL -> sin(breathPhase * 2.4f) * 1.6f
        else -> 0f
    }
    val poseScale = when (pose) {
        TasfiaPose.TALKING -> talkPulse
        TasfiaPose.LISTENING -> 1.015f
        TasfiaPose.HAPPY, TasfiaPose.SPECIAL -> 1.01f + (sin(breathPhase * 2f) + 1f) * 0.006f
        else -> 1f
    } * settings.characterScale.coerceIn(0.75f, 1.25f)

    val accent = poseAccentColor(pose)
    val heroRes = when {
        pose == TasfiaPose.GREETING && settings.characterAvatar == CharacterAvatar.CHIBI_DOLL -> R.drawable.tasfia_pose_chibi
        settings.characterAvatar == CharacterAvatar.WAVE_PORTRAIT -> R.drawable.tasfia_avatar_wave
        settings.characterAvatar == CharacterAvatar.CHIBI_DOLL -> R.drawable.tasfia_pose_chibi
        else -> R.drawable.taspiya_home_hero
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Atmospheric aura ring for Talking / Listening / Thinking / Special poses
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (pose == TasfiaPose.TALKING || pose == TasfiaPose.LISTENING || pose == TasfiaPose.THINKING || pose == TasfiaPose.SPECIAL) {
                val auraAlpha = when (pose) {
                    TasfiaPose.TALKING -> 0.28f + 0.14f * ((sin(breathPhase * 3f) + 1f) * 0.5f)
                    TasfiaPose.LISTENING -> 0.24f + 0.12f * ((sin(breathPhase * 2f) + 1f) * 0.5f)
                    TasfiaPose.SPECIAL -> 0.30f
                    else -> 0.18f
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = auraAlpha), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.42f),
                        radius = w * 0.55f
                    ),
                    center = Offset(w * 0.5f, h * 0.42f),
                    radius = w * 0.55f
                )
            }
            // Orbiting stars for Thinking / Happy / Greeting / Special
            val dotCount = if (pose == TasfiaPose.SPECIAL || pose == TasfiaPose.HAPPY) 9 else 6
            for (i in 0 until dotCount) {
                val angle = breathPhase + (i * (Math.PI * 2 / dotCount)).toFloat()
                val rx = w * (0.28f + (i % 3) * 0.08f)
                val ry = h * (0.18f + (i % 2) * 0.18f)
                val cx = w * 0.5f + cos(angle) * rx
                val cy = h * 0.44f + sin(angle) * ry
                val alpha = 0.24f + 0.36f * ((sin(breathPhase * 1.4f + i) + 1f) * 0.5f)
                drawCircle(
                    color = if (i % 2 == 0) accent.copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                    radius = (3f + (i % 3) * 1.8f) * density * 0.48f,
                    center = Offset(cx, cy)
                )
            }
        }

        AnimatedVisibility(
            visible = settings.characterVisible,
            enter = fadeIn(tween(420)),
            exit = fadeOut(tween(260)),
            modifier = Modifier.fillMaxSize()
        ) {
            Image(
                painter = painterResource(id = heroRes),
                contentDescription = "${settings.assistantName} — ${pose.label} pose",
                contentScale = if (heroRes == R.drawable.taspiya_home_hero) ContentScale.Fit else ContentScale.Fit,
                alignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(settings.characterOpacity.coerceIn(0.35f, 1.0f))
                    .graphicsLayer {
                        this.translationY = translationY
                        this.rotationZ = rotationZ
                        this.scaleX = poseScale
                        this.scaleY = poseScale
                    }
                    .clickable(onClick = onCharacterTap)
            )
        }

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
