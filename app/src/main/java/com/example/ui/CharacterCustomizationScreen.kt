package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AssistantSettings
import com.example.data.CharacterAvatar
import com.example.data.CharacterBackground
import com.example.data.TasfiaPose
import com.example.ui.theme.StatusEmerald

@Composable
fun CharacterShowcaseScreen(
    settings: AssistantSettings,
    livePose: TasfiaPose,
    onSelectPose: (Int) -> Unit,
    onOpenCustomize: () -> Unit,
    onBack: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        TasfiaAnimatedBackdrop(background = settings.characterBackground)
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ScreenTopHeader(
                    title = "${settings.assistantName} Character",
                    subtitle = "Tap her to cycle through all 8 animated poses",
                    onBack = onBack,
                    testTagPrefix = "char_showcase"
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                TasfiaCharacterStage(
                    settings = settings,
                    pose = livePose,
                    showMoodChip = true,
                    onCharacterTap = {
                        onSelectPose((settings.characterPoseIndex + 1) % TasfiaPose.entries.size)
                    }
                )
            }
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Pose ${livePose.index}: ${livePose.label}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            livePose.moodTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenCustomize)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text("Customize", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CharacterCustomizationScreen(
    settings: AssistantSettings,
    onSelectPose: (Int) -> Unit,
    onSelectBackground: (CharacterBackground) -> Unit,
    onSelectAvatar: (CharacterAvatar) -> Unit,
    onAnimSpeedChange: (Float) -> Unit,
    onScaleChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onToggleIdle: (Boolean) -> Unit,
    onToggleGreeting: (Boolean) -> Unit,
    onToggleVisible: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "Character Studio",
            subtitle = "8 Poses • 4 Characters • 3 Room Scenes",
            onBack = onBack,
            testTagPrefix = "char_studio"
        )

        // Live preview frame
        Surface(
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(24.dp))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                TasfiaAnimatedBackdrop(background = settings.characterBackground)
                TasfiaCharacterStage(
                    settings = settings,
                    pose = TasfiaPose.fromIndex(settings.characterPoseIndex),
                    showMoodChip = true,
                    onCharacterTap = { onSelectPose((settings.characterPoseIndex + 1) % TasfiaPose.entries.size) }
                )
            }
        }

        // 4 Full-Body Character Thumbnails
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Character Style (4 Options)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CharacterAvatar.entries.chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowItems.forEach { av ->
                            val selected = settings.characterAvatar == av
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectAvatar(av) }
                                    .testTag("avatar_option_${av.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(116.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                ) {
                                    Image(
                                        painter = painterResource(id = avatarDrawableRes(av)),
                                        contentDescription = av.label,
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = StatusEmerald,
                                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    av.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3 Room Background Thumbnails
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Home Background (3 Scenes)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CharacterBackground.entries.forEach { bg ->
                    val selected = settings.characterBackground == bg
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectBackground(bg) }
                            .testTag("bg_option_${bg.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(94.dp)
                                .clip(RoundedCornerShape(16.dp))
                        ) {
                            Image(
                                painter = painterResource(id = backgroundDrawableRes(bg)),
                                contentDescription = bg.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (selected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = StatusEmerald,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            bg.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 8 Character Poses Selector Grid
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Default Pose (8 Animated Poses)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TasfiaPose.entries.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { pose ->
                            val selected = settings.characterPoseIndex == pose.index
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectPose(pose.index) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(poseIcon(pose), contentDescription = null, tint = poseAccentColor(pose), modifier = Modifier.size(16.dp))
                                    Text(
                                        "${pose.index}. ${pose.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sliders & Toggles
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Animation & Display", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(8.dp))
            Text("Animation Speed: ${"%.1f".format(settings.characterAnimSpeed)}x", style = MaterialTheme.typography.labelMedium)
            Slider(value = settings.characterAnimSpeed, onValueChange = onAnimSpeedChange, valueRange = 0.4f..2.0f)

            Text("Character Size: ${(settings.characterScale * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(value = settings.characterScale, onValueChange = onScaleChange, valueRange = 0.75f..1.25f)

            Text("Opacity: ${(settings.characterOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(value = settings.characterOpacity, onValueChange = onOpacityChange, valueRange = 0.35f..1.0f)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Idle Breathing Animation", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.characterIdleAnim, onCheckedChange = onToggleIdle)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Greeting Wave Animation", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.characterGreetingAnim, onCheckedChange = onToggleGreeting)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Show Character on Home", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = settings.characterVisible, onCheckedChange = onToggleVisible)
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
