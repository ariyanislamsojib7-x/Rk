package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.builder.ProjectTemplate
import com.example.builder.SavedProject
import com.example.builder.TermuxCommandPlan
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.adaptiveBodyFont

@Composable
fun BuilderScreen(
    initialTab: Int = 0,
    savedProjects: List<SavedProject>,
    builderBusy: Boolean,
    builderStatus: String,
    builderError: String?,
    termuxInstalled: Boolean,
    termuxBusy: Boolean,
    termuxStatus: String,
    termuxPlan: TermuxCommandPlan?,
    onBack: () -> Unit,
    onGenerateProject: (String, ProjectTemplate, String) -> Unit,
    onReadProjectFile: (SavedProject, String) -> String,
    onShareProjectZip: (SavedProject) -> Unit,
    onDeleteProject: (SavedProject) -> Unit,
    onUploadZipForApk: () -> Unit,
    onPushProjectToGitHub: (SavedProject) -> Unit,
    onGenerateTermuxCmd: (String) -> Unit,
    onRunTermuxCmd: (String) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var promptText by remember { mutableStateOf("") }
    var projectName by remember { mutableStateOf("") }
    var selectedTemplate by remember { mutableStateOf(ProjectTemplate.ANDROID_COMPOSE) }
    var inspectingProject by remember { mutableStateOf<SavedProject?>(null) }
    var inspectingFile by remember { mutableStateOf<String?>(null) }
    var termuxGoal by remember { mutableStateOf("") }
    var customBash by remember { mutableStateOf("") }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("builder_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selectedTab == 0) "Code & Project Builder" else "Termux & Shell Lab",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = if (selectedTab == 0) "Build complete apps, scripts & ZIPs from any prompt" else
                        if (termuxInstalled) "Termux detected • Ready" else "Termux not installed (copy mode ready)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selectedTab == 1 && !termuxInstalled) StatusAmber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Project Builder") },
                icon = { Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Termux Lab") },
                icon = { Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "upload_zip_apk") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Upload ANY Code ZIP → Build APK",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Supports Android, Flutter, Web HTML/CSS/JS, Python & Node. Auto-wraps & prepares GitHub Actions APK workflow.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onUploadZipForApk,
                            enabled = !builderBusy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("builder_upload_zip_btn")
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Select .ZIP File & Prepare APK")
                        }
                    }
                }

                item(key = "generator_form") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "1. Choose target type",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProjectTemplate.entries.forEach { tpl ->
                                FilterChip(
                                    selected = selectedTemplate == tpl,
                                    onClick = { selectedTemplate = tpl },
                                    label = { Text(tpl.label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = projectName,
                            onValueChange = { projectName = it },
                            label = { Text("Project name (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("builder_project_name")
                        )

                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            label = { Text("Write your full prompt (বাংলা / English — any length)") },
                            placeholder = { Text("e.g., Create a complete Android expense tracker app with Material 3 dark theme, Room DB, and APK GitHub Actions workflow…") },
                            minLines = 5,
                            maxLines = 14,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = adaptiveBodyFont(promptText)
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("builder_prompt_input")
                        )

                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onGenerateProject(promptText, selectedTemplate, projectName) },
                            enabled = !builderBusy && promptText.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("builder_generate_button")
                        ) {
                            if (builderBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(builderStatus.ifBlank { "Generating…" })
                            } else {
                                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Generate Complete Project")
                            }
                        }

                        if (!builderBusy && builderStatus.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(builderStatus, color = StatusEmerald, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!builderError.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(builderError, color = StatusCoral, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                item(key = "saved_header") {
                    Text(
                        text = "Saved Projects (${savedProjects.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (savedProjects.isEmpty()) {
                    item(key = "empty_projects") {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No generated projects yet. Write any specification above to build real multi-file code + GitHub APK workflow + ZIP export.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(savedProjects, key = { it.id }) { proj ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.FolderZip,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        proj.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${proj.files.size} files ready",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onShareProjectZip(proj) }) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share ZIP", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onDeleteProject(proj) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete project", tint = StatusCoral)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        inspectingProject = proj
                                        inspectingFile = proj.files.firstOrNull()
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("View Code")
                                }
                                Button(
                                    onClick = { onPushProjectToGitHub(proj) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Build APK")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Termux & Shell Lab Tab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    StatusBadge(
                        label = if (termuxInstalled) "TERMUX INSTALLED" else "TERMUX NOT FOUND",
                        color = if (termuxInstalled) StatusEmerald else StatusAmber
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Ask Tasfiya Ai to generate any Termux command (Python, Git, Node.js, ffmpeg, automation scripts, APK prep) in বাংলা or English.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = termuxGoal,
                        onValueChange = { termuxGoal = it },
                        label = { Text("What should Termux do?") },
                        placeholder = { Text("e.g., Install python and git, clone repo, and start server") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("termux_goal_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { onGenerateTermuxCmd(termuxGoal) },
                        enabled = !termuxBusy && termuxGoal.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("termux_generate_btn")
                    ) {
                        if (termuxBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Generating…")
                        } else {
                            Text("Generate Command")
                        }
                    }
                }

                val activeCmd = customBash.ifBlank { termuxPlan?.command.orEmpty() }
                if (termuxPlan != null || customBash.isNotBlank()) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = if (termuxPlan?.isPotentiallyDestructive == true) StatusCoral else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    ) {
                        Text(
                            if (termuxPlan?.isPotentiallyDestructive == true) "⚠ Review Carefully Before Running" else "Ready Command",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (termuxPlan?.isPotentiallyDestructive == true) StatusCoral else StatusEmerald
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = if (customBash.isNotBlank()) customBash else termuxPlan?.command.orEmpty(),
                            onValueChange = { customBash = it },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (termuxPlan != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(termuxPlan.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cb.setPrimaryClip(ClipData.newPlainText("Termux", activeCmd))
                                    Toast.makeText(context, "Command copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy")
                            }
                            Button(
                                onClick = { onRunTermuxCmd(activeCmd) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("termux_run_btn")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Run in Termux")
                            }
                        }
                    }
                }

                if (termuxStatus.isNotBlank()) {
                    Text(termuxStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                // Quick preset Termux snippets
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Quick Termux Recipes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    val presets = listOf(
                        "Update packages" to "pkg update -y && pkg upgrade -y",
                        "Install Python + Git" to "pkg install -y python git",
                        "Install Node.js" to "pkg install -y nodejs-lts",
                        "Enable external apps" to "mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings"
                    )
                    presets.forEach { (title, cmd) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { customBash = cmd }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("Load", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    // File Viewer Dialog for inspecting & copying generated multi-file code
    val proj = inspectingProject
    if (proj != null) {
        val activeFile = inspectingFile ?: proj.files.firstOrNull().orEmpty()
        val fileContent = remember(proj.id, activeFile) {
            if (activeFile.isNotBlank()) onReadProjectFile(proj, activeFile) else ""
        }
        AlertDialog(
            onDismissRequest = { inspectingProject = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(proj.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        proj.files.forEach { f ->
                            FilterChip(
                                selected = f == activeFile,
                                onClick = { inspectingFile = f },
                                label = { Text(f.substringAfterLast("/")) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Text(activeFile, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0A0D14),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = fileContent,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFFD6E4FF),
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText(activeFile, fileContent))
                        Toast.makeText(context, "Copied $activeFile", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Copy File")
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectingProject = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Close")
                }
            }
        )
    }
}
