package com.example.builder

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val TAG = "ProjectBuilderService"

enum class ProjectTemplate(val label: String, val hint: String) {
    ANDROID_COMPOSE("Android App", "Kotlin + Jetpack Compose + GitHub APK workflow"),
    WEB_APP("Web App", "HTML + CSS + JavaScript responsive site"),
    PYTHON_TOOL("Python Tool", "Complete Python script / CLI / bot"),
    TERMUX_SCRIPT("Termux Script", "Bash automation script for Termux"),
    NODE_API("Node.js API", "Express / REST API backend"),
    CUSTOM_CODE("Any Code", "Single or multi-file code in any language")
}

data class GeneratedFileEntry(
    val relativePath: String,
    val content: String
)

data class SavedProject(
    val id: String,
    val title: String,
    val dir: File,
    val files: List<String>,
    val modifiedAt: Long
)

class ProjectBuilderService(private val context: Context) {

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    private val aiClient by lazy {
        Firebase.ai(
            backend = GenerativeBackend.googleAI(),
            useLimitedUseAppCheckTokens = true
        )
    }

    private val primaryBuilderModel by lazy {
        aiClient.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackBuilderModel by lazy {
        aiClient.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    suspend fun generateProject(
        prompt: String,
        template: ProjectTemplate,
        projectName: String,
        onProgress: (String) -> Unit
    ): Result<SavedProject> = withContext(Dispatchers.IO) {
        try {
            val cleanPrompt = prompt.trim()
            if (cleanPrompt.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Please describe the project or code you want."))
            }

            val fullInstruction = buildString {
                appendLine("You are Taspiya Ai Senior Software Architect & Code Generator.")
                appendLine("Target project type: ${template.label} (${template.hint}).")
                appendLine("Project name: ${projectName.ifBlank { "taspiya_project" }}.")
                appendLine()
                appendLine("Output format rules (STRICT — follow exactly):")
                appendLine("1. Output every file wrapped EXACTLY as:")
                appendLine("===FILE: relative/path/filename.ext===")
                appendLine("<complete working source code — NO placeholders, NO TODOs, NO markdown fences inside file blocks>")
                appendLine("===END_FILE===")
                appendLine("2. Include a clear README.md with exact run/build instructions (Termux and/or GitHub Actions).")
                if (template == ProjectTemplate.ANDROID_COMPOSE) {
                    appendLine("3. For Android Compose apps, include build.gradle.kts, app/build.gradle.kts, AndroidManifest.xml, MainActivity.kt, Theme.kt, and .github/workflows/build-apk.yml so the user can push to GitHub and build a real APK from phone.")
                }
                if (template == ProjectTemplate.TERMUX_SCRIPT) {
                    appendLine("3. Make scripts Termux-ready (#!/data/data/com.termux/files/usr/bin/bash) with pkg install steps.")
                }
                appendLine("4. Never truncate code. Write real, clean, production-ready code.")
                appendLine()
                appendLine("USER SPECIFICATION:")
                appendLine(cleanPrompt)
            }

            val rawOutput = try {
                withTimeout(45_000L) {
                    val buf = StringBuilder()
                    primaryBuilderModel.generateContentStream(fullInstruction).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buf.append(delta)
                            onProgress("Generating (${buf.length} chars)…")
                        }
                    }
                    buf.toString()
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Builder primary timed out; switching to fast fallback")
                onProgress("Switching to fast fallback model…")
                withTimeout(40_000L) {
                    val buf = StringBuilder()
                    fallbackBuilderModel.generateContentStream(fullInstruction).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buf.append(delta)
                            onProgress("Generating (${buf.length} chars)…")
                        }
                    }
                    buf.toString()
                }
            }

            if (rawOutput.isBlank()) {
                return@withContext Result.failure(IllegalStateException("AI returned empty code output."))
            }

            val parsedFiles = parseFilesFromOutput(rawOutput, template).toMutableList()
            if (template == ProjectTemplate.ANDROID_COMPOSE && parsedFiles.none { it.relativePath.contains("workflows/") }) {
                parsedFiles.add(
                    GeneratedFileEntry(
                        relativePath = ".github/workflows/build-apk.yml",
                        content = DEFAULT_GITHUB_APK_WORKFLOW
                    )
                )
            }
            if (parsedFiles.none { it.relativePath.endsWith(".sh") }) {
                parsedFiles.add(
                    GeneratedFileEntry(
                        relativePath = "run_in_termux.sh",
                        content = buildTermuxHelperScript(template)
                    )
                )
            }

            val slug = slugify(projectName.ifBlank { cleanPrompt.take(28) })
            val stamp = SimpleDateFormat("MMdd_HHmm", Locale.US).format(Date())
            val dir = File(projectsRoot, "${slug}_$stamp").apply { mkdirs() }

            parsedFiles.forEach { entry ->
                val safeRel = entry.relativePath.replace("..", "").trimStart('/')
                if (safeRel.isBlank()) return@forEach
                val outFile = File(dir, safeRel)
                outFile.parentFile?.mkdirs()
                outFile.writeText(entry.content)
            }

            val saved = SavedProject(
                id = dir.name,
                title = projectName.ifBlank { slug.replace('_', ' ').replaceFirstChar { it.uppercase() } },
                dir = dir,
                files = listRelativeFiles(dir),
                modifiedAt = dir.lastModified()
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Project generation failed", e)
            Result.failure(e)
        }
    }

    fun listSavedProjects(): List<SavedProject> {
        val dirs = projectsRoot.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs
            .sortedByDescending { it.lastModified() }
            .map { dir ->
                SavedProject(
                    id = dir.name,
                    title = dir.name.substringBeforeLast("_").replace('_', ' ').ifBlank { dir.name },
                    dir = dir,
                    files = listRelativeFiles(dir),
                    modifiedAt = dir.lastModified()
                )
            }
    }

    fun readFile(project: SavedProject, relativePath: String): String {
        val safe = File(project.dir, relativePath)
        return if (safe.exists() && safe.canonicalPath.startsWith(project.dir.canonicalPath)) {
            safe.readText()
        } else {
            ""
        }
    }

    fun deleteProject(project: SavedProject) {
        runCatching { project.dir.deleteRecursively() }
    }

    fun exportAndShareZip(project: SavedProject): Result<Unit> = runCatching {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val zipFile = File(exportDir, "${project.id}.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            project.dir.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(project.dir).path
                zos.putNextEntry(ZipEntry(rel))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zipFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${project.title} — Built by Taspiya Ai")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share ${project.title} ZIP").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun parseFilesFromOutput(raw: String, template: ProjectTemplate): List<GeneratedFileEntry> {
        val regex = Regex("===FILE:\\s*(.+?)===\\s*\\n([\\s\\S]*?)\\n===END_FILE===")
        val matches = regex.findAll(raw).map { m ->
            GeneratedFileEntry(
                relativePath = m.groupValues[1].trim(),
                content = m.groupValues[2].trimEnd()
            )
        }.filter { it.relativePath.isNotBlank() && it.content.isNotBlank() }.toList()

        if (matches.isNotEmpty()) return matches

        val fallbackName = when (template) {
            ProjectTemplate.WEB_APP -> "index.html"
            ProjectTemplate.PYTHON_TOOL -> "main.py"
            ProjectTemplate.TERMUX_SCRIPT -> "script.sh"
            ProjectTemplate.NODE_API -> "server.js"
            ProjectTemplate.ANDROID_COMPOSE -> "MainActivity.kt"
            ProjectTemplate.CUSTOM_CODE -> "solution.txt"
        }
        return listOf(GeneratedFileEntry(fallbackName, raw.trim()))
    }

    private fun listRelativeFiles(dir: File): List<String> =
        dir.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(dir).path }
            .sorted()
            .toList()

    private fun slugify(input: String): String =
        input.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifEmpty { "project" }

    private fun buildTermuxHelperScript(template: ProjectTemplate): String = when (template) {
        ProjectTemplate.PYTHON_TOOL -> "#!/data/data/com.termux/files/usr/bin/bash\npkg update -y && pkg install -y python\npython3 main.py\n"
        ProjectTemplate.NODE_API -> "#!/data/data/com.termux/files/usr/bin/bash\npkg update -y && pkg install -y nodejs\nnpm install && node server.js\n"
        ProjectTemplate.ANDROID_COMPOSE -> "#!/data/data/com.termux/files/usr/bin/bash\necho 'Push this folder to GitHub to build APK via .github/workflows/build-apk.yml'\n"
        else -> "#!/data/data/com.termux/files/usr/bin/bash\nls -la\n"
    }

    companion object {
        private val DEFAULT_GITHUB_APK_WORKFLOW = """
            name: Build Android APK
            on:
              push:
                branches: [ main, master ]
              workflow_dispatch:
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: actions/setup-java@v4
                    with:
                      distribution: 'temurin'
                      java-version: '17'
                  - uses: android-actions/setup-android@v3
                  - name: Build Debug APK
                    run: |
                      chmod +x gradlew || true
                      ./gradlew --no-daemon assembleDebug
                  - name: Upload APK
                    uses: actions/upload-artifact@v4
                    with:
                      name: taspiya-generated-apk
                      path: app/build/outputs/apk/debug/*.apk
        """.trimIndent()
    }
}
