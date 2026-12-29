package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.builder.GitHubRepo
import com.example.builder.GitHubWorkflowRun
import com.example.builder.SavedProject
import com.example.data.AssistantSettings
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun GitHubScreen(
    settings: AssistantSettings,
    repos: List<GitHubRepo>,
    workflowRuns: List<GitHubWorkflowRun>,
    savedProjects: List<SavedProject>,
    busy: Boolean,
    statusText: String,
    errorText: String?,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshRepos: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onCreateRepo: (name: String, isPrivate: Boolean) -> Unit,
    onPushProject: (SavedProject) -> Unit,
    onRefreshRuns: () -> Unit,
    onInstallApk: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var tokenInput by remember { mutableStateOf(settings.githubToken) }
    var showToken by remember { mutableStateOf(false) }
    var newRepoName by remember { mutableStateOf("") }
    var newRepoPrivate by remember { mutableStateOf(false) }
    val connected = settings.githubToken.isNotBlank() && settings.githubUsername.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "GitHub Connect",
            subtitle = if (connected) "Connected as @${settings.githubUsername}" else "Link your GitHub account & repositories",
            onBack = onBack,
            testTagPrefix = "github"
        )

        if (!connected) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Connect Your GitHub Account",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Sign into GitHub using Google or your browser, then authorize a repo + workflow token. It stays privately on your phone only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/login"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("github_google_signin_btn")
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign in to GitHub (Google / Browser)")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/settings/tokens/new?scopes=repo,workflow&description=Taspiya-Ai"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("github_generate_token_btn")
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Step 2: Authorize Token (repo + workflow)")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("GitHub Personal Access Token (ghp_...)") },
                    singleLine = true,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) tokenInput = pasted
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste token from clipboard")
                            }
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle token visibility"
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("github_token_input")
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onConnect(tokenInput) },
                    enabled = !busy && tokenInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("github_connect_btn")
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Connecting…")
                    } else {
                        Text("Connect GitHub Account")
                    }
                }
            }
        } else {
            // Connected Profile Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(
                        model = settings.githubAvatarUrl.ifBlank { null },
                        contentDescription = "GitHub avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "@${settings.githubUsername}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            settings.githubSelectedRepo.ifBlank { "Choose a repository below" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDisconnect, modifier = Modifier.testTag("github_disconnect_btn")) {
                        Icon(Icons.Rounded.Logout, contentDescription = "Disconnect GitHub", tint = StatusCoral)
                    }
                }
            }

            // Create New Repo
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Create New Repository", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newRepoName,
                        onValueChange = { newRepoName = it },
                        label = { Text("Repository name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("github_new_repo_name")
                    )
                    Button(
                        onClick = {
                            if (newRepoName.isNotBlank()) {
                                onCreateRepo(newRepoName, newRepoPrivate)
                                newRepoName = ""
                            }
                        },
                        enabled = !busy && newRepoName.isNotBlank(),
                        modifier = Modifier.heightIn(min = 52.dp).testTag("github_create_repo_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create repo")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = newRepoPrivate, onCheckedChange = { newRepoPrivate = it })
                    Text("Private repository", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Repo Selector List
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Your Repositories (${repos.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    IconButton(onClick = onRefreshRepos) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh repositories")
                    }
                }
                if (repos.isEmpty()) {
                    Text(
                        "Tap refresh to load your repositories.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        repos.take(12).forEach { repo ->
                            val selected = settings.githubSelectedRepo == repo.fullName
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectRepo(repo) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(repo.fullName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (repo.isPrivate) "Private • ${repo.defaultBranch}" else "Public • ${repo.defaultBranch}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (selected) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = StatusEmerald, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // One-tap push generated projects
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Push Generated Projects to GitHub",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                if (savedProjects.isEmpty()) {
                    Text(
                        "Build a project in Code & Project Builder first, then push it straight to ${settings.githubSelectedRepo.ifBlank { "your selected repo" }}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        savedProjects.forEach { proj ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(proj.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${proj.files.size} files ready", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(
                                    onClick = { onPushProject(proj) },
                                    enabled = !busy && settings.githubSelectedRepo.isNotBlank(),
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Push")
                                }
                            }
                        }
                    }
                }
            }

            // Live GitHub Actions Build Status
            if (settings.githubSelectedRepo.isNotBlank()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("GitHub Actions APK Builds", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        IconButton(onClick = onRefreshRuns) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh build runs")
                        }
                    }
                    if (workflowRuns.isEmpty()) {
                        Text("Tap refresh to check recent APK build runs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            workflowRuns.forEach { run ->
                                val badgeColor = when {
                                    run.conclusion == "success" -> StatusEmerald
                                    run.conclusion == "failure" -> StatusCoral
                                    else -> StatusAmber
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (run.htmlUrl.isNotBlank()) {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(run.htmlUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                                }
                                            }
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(run.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(run.createdAt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusBadge(
                                        label = (run.conclusion.ifBlank { run.status }).uppercase(),
                                        color = badgeColor
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onInstallApk,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("github_install_apk_btn")
                    ) {
                        Icon(Icons.Rounded.DownloadDone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Install Downloaded APK from Phone")
                    }
                }
            }
        }

        if (statusText.isNotBlank()) {
            Text(statusText, style = MaterialTheme.typography.bodySmall, color = StatusEmerald)
        }
        if (!errorText.isNullOrBlank()) {
            Text(errorText, style = MaterialTheme.typography.bodySmall, color = StatusCoral)
        }

        Spacer(Modifier.height(16.dp))
    }
}
