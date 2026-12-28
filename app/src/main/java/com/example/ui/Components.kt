package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tools.AssistantPhase
import com.example.tools.ContactCandidate
import com.example.tools.MemorySuggestion
import com.example.tools.PendingConfirmation
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.adaptiveBodyFont
import kotlin.math.PI
import kotlin.math.sin

fun phaseAccentColor(phase: AssistantPhase): Color = when (phase) {
    AssistantPhase.IDLE -> ElectricCyan
    AssistantPhase.LISTENING -> ElectricCyan
    AssistantPhase.THINKING -> NeonViolet
    AssistantPhase.EXECUTING -> StatusEmerald
    AssistantPhase.SPEAKING -> CobaltBlue
    AssistantPhase.AWAITING_CONFIRMATION -> StatusAmber
    AssistantPhase.ERROR -> StatusCoral
}

fun phaseLabel(phase: AssistantPhase): String = when (phase) {
    AssistantPhase.IDLE -> "STANDBY"
    AssistantPhase.LISTENING -> "LISTENING"
    AssistantPhase.THINKING -> "THINKING"
    AssistantPhase.EXECUTING -> "EXECUTING"
    AssistantPhase.SPEAKING -> "SPEAKING"
    AssistantPhase.AWAITING_CONFIRMATION -> "CONFIRM ACTION"
    AssistantPhase.ERROR -> "ATTENTION"
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun JarvisCoreOrb(
    phase: AssistantPhase,
    amplitude: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: androidx.compose.ui.unit.Dp = 210.dp,
    handsFreeActive: Boolean = false
) {
    val accent = phaseAccentColor(phase)
    val secondary = when (phase) {
        AssistantPhase.THINKING -> ElectricCyan
        AssistantPhase.EXECUTING -> ElectricCyan
        AssistantPhase.ERROR -> NeonViolet
        else -> NeonViolet
    }

    val infinite = rememberInfiniteTransition(label = "core_orb")
    val spinFast by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    phase == AssistantPhase.THINKING -> 2400
                    phase == AssistantPhase.EXECUTING -> 1900
                    phase == AssistantPhase.LISTENING || handsFreeActive -> 3800
                    else -> 14000
                },
                easing = LinearEasing
            )
        ),
        label = "spin_fast"
    )
    val spinSlow by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (handsFreeActive) 9000 else 18000, easing = LinearEasing)
        ),
        label = "spin_slow"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (phase == AssistantPhase.LISTENING || phase == AssistantPhase.SPEAKING || handsFreeActive) 680 else 2200,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 280f),
        label = "smooth_amp"
    )

    val centerIcon = when {
        phase == AssistantPhase.LISTENING -> Icons.Rounded.Mic
        phase == AssistantPhase.THINKING -> Icons.Rounded.Psychology
        phase == AssistantPhase.SPEAKING -> Icons.Rounded.GraphicEq
        phase == AssistantPhase.EXECUTING -> Icons.Rounded.CheckCircle
        phase == AssistantPhase.AWAITING_CONFIRMATION -> Icons.Rounded.Shield
        phase == AssistantPhase.ERROR -> Icons.Rounded.ErrorOutline
        handsFreeActive -> Icons.Rounded.Mic
        else -> Icons.Rounded.AutoAwesome
    }

    val desc = when {
        handsFreeActive -> "Stop hands-free listening"
        phase == AssistantPhase.SPEAKING -> "Stop speaking"
        else -> "Start hands-free listening"
    }

    val iconSize = (sizeDp.value * 0.22f).coerceIn(24f, 40f).dp

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc }
            .testTag("jarvis_core_orb"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.44f
            val dynamicBoost = if (phase == AssistantPhase.LISTENING || handsFreeActive) smoothAmp * (size.minDimension * 0.08f) else 0f

            // Ambient radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = if (phase == AssistantPhase.IDLE && !handsFreeActive) 0.24f else 0.46f),
                        secondary.copy(alpha = if (handsFreeActive) 0.24f else 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * (1.28f * pulse) + dynamicBoost
                ),
                center = center,
                radius = baseRadius * 1.25f + dynamicBoost
            )

            // Outer segmented telemetry ring
            val outerDiameter = baseRadius * 2f + dynamicBoost * 0.6f
            val outerTopLeft = Offset(center.x - outerDiameter / 2f, center.y - outerDiameter / 2f)
            val outerSize = Size(outerDiameter, outerDiameter)
            val ringCount = 4
            for (i in 0 until ringCount) {
                drawArc(
                    color = if (i % 2 == 0) accent.copy(alpha = 0.85f) else secondary.copy(alpha = 0.72f),
                    startAngle = spinSlow + (i * 90f),
                    sweepAngle = 62f,
                    useCenter = false,
                    topLeft = outerTopLeft,
                    size = outerSize,
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Middle counter-rotating arc ring
            val midDiameter = baseRadius * 1.62f + dynamicBoost * 0.4f
            val midTopLeft = Offset(center.x - midDiameter / 2f, center.y - midDiameter / 2f)
            val midSize = Size(midDiameter, midDiameter)
            for (i in 0 until 3) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(accent, CobaltBlue, secondary, accent)),
                    startAngle = spinFast + (i * 120f),
                    sweepAngle = 82f,
                    useCenter = false,
                    topLeft = midTopLeft,
                    size = midSize,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Inner glowing glass core
            val coreRadius = baseRadius * 0.56f * (if (phase == AssistantPhase.SPEAKING) pulse else 1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.48f),
                        CobaltBlue.copy(alpha = 0.30f),
                        Color(0xFF071329)
                    ),
                    center = center,
                    radius = coreRadius
                ),
                center = center,
                radius = coreRadius
            )
            drawCircle(
                color = accent.copy(alpha = 0.9f),
                center = center,
                radius = coreRadius,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        Icon(
            imageVector = centerIcon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun AudioWaveformVisualizer(
    phase: AssistantPhase,
    amplitude: Float,
    modifier: Modifier = Modifier
) {
    val accent = phaseAccentColor(phase)
    val infinite = rememberInfiniteTransition(label = "waveform")
    val waveClock by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing)
        ),
        label = "wave_clock"
    )
    val barCount = 24
    val active = phase == AssistantPhase.LISTENING ||
        phase == AssistantPhase.SPEAKING ||
        phase == AssistantPhase.THINKING ||
        phase == AssistantPhase.EXECUTING

    Canvas(modifier = modifier.height(34.dp).fillMaxWidth()) {
        val totalSpacing = size.width / barCount
        val barWidth = (totalSpacing * 0.48f).coerceAtLeast(3.dp.toPx())
        val midY = size.height / 2f

        for (i in 0 until barCount) {
            val centerFactor = 1f - kotlin.math.abs((i - (barCount - 1) / 2f) / (barCount / 2f))
            val energy = if (!active) {
                0.14f + 0.08f * sin(waveClock + i * 0.4f).toFloat()
            } else {
                val base = when (phase) {
                    AssistantPhase.LISTENING -> 0.25f + (amplitude.coerceIn(0f, 1f) * 0.72f)
                    AssistantPhase.SPEAKING -> 0.58f
                    AssistantPhase.THINKING -> 0.44f
                    else -> 0.36f
                }
                val ripple = (sin(waveClock * 1.4f + i * 0.55f).toFloat() * 0.5f + 0.5f)
                (0.18f + base * ripple * (0.4f + centerFactor * 0.6f)).coerceIn(0.12f, 1f)
            }
            val barHeight = (size.height * energy).coerceAtLeast(4.dp.toPx())
            val x = i * totalSpacing + (totalSpacing - barWidth) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(accent, NeonViolet.copy(alpha = 0.85f)),
                    startY = midY - barHeight / 2f,
                    endY = midY + barHeight / 2f
                ),
                topLeft = Offset(x, midY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun StatusBadge(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MemoryApprovalBanner(
    suggestion: MemorySuggestion,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = NeonViolet.copy(alpha = 0.55f),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
        contentPadding = PaddingValues(14.dp)
    ) {
        Text(
            text = "Save to long-term memory? (${suggestion.category})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = suggestion.content,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = adaptiveBodyFont(suggestion.content)),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onApprove,
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_approve_button"),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Text("Remember")
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_dismiss_button"),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Text("Dismiss")
            }
        }
    }
}

@Composable
fun JarvisConfirmationDialog(
    confirmation: PendingConfirmation,
    onApprove: (ContactCandidate?) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = StatusAmber)
                Text(
                    text = confirmation.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = confirmation.summary,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = adaptiveBodyFont(confirmation.summary)),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!confirmation.warningNote.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusAmber.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = confirmation.warningNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (confirmation.disambiguationOptions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        confirmation.disambiguationOptions.forEach { contact ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onApprove(contact) }
                                    .testTag("confirm_contact_${contact.id}"),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = contact.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${contact.phoneNumber} • ${contact.label}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text("Select", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (confirmation.disambiguationOptions.isEmpty()) {
                Button(
                    onClick = { onApprove(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF040812)),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_dialog_approve")
                ) {
                    Text("Approve")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_dialog_cancel")
            ) {
                Text("Cancel")
            }
        }
    )
}
