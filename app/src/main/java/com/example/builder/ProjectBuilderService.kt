package com.example.builder

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import java.util.zip.ZipInputStream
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

    /**
     * Safely imports any uploaded `.zip` project (Android, Flutter, Web HTML/CSS/JS, Python, Node, or other code),
     * detects its language, wraps Web/general code into a GitHub-buildable Android APK template when needed,
     * and attaches the matching GitHub Actions APK build workflow.
     */
    suspend fun importZipForApkBuild(
        uri: Uri,
        displayName: String,
        onProgress: (String) -> Unit
    ): Result<Pair<SavedProject, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseName = displayName.substringBeforeLast('.').ifBlank { "imported_app" }
            val slug = slugify(baseName)
            val stamp = SimpleDateFormat("MMdd_HHmm", Locale.US).format(Date())
            val rawDir = File(projectsRoot, "${slug}_$stamp").apply { mkdirs() }
            val canonicalRoot = rawDir.canonicalPath + File.separator

            onProgress("Extracting $displayName safely…")
            var fileCount = 0
            var totalBytes = 0L
            val maxFiles = 180
            val maxBytes = 15L * 1024L * 1024L

            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/')
                        val skip = entry.isDirectory ||
                            name.startsWith("__MACOSX") ||
                            name.contains("/.git/") ||
                            name.contains("/node_modules/") ||
                            name.contains("/build/")
                        if (!skip && fileCount < maxFiles && totalBytes < maxBytes) {
                            val outFile = File(rawDir, name.trimStart('/'))
                            if (outFile.canonicalPath.startsWith(canonicalRoot)) {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    val buffer = ByteArray(8192)
                                    var read = zis.read(buffer)
                                    while (read > 0 && totalBytes < maxBytes) {
                                        fos.write(buffer, 0, read)
                                        totalBytes += read
                                        read = zis.read(buffer)
                                    }
                                }
                                fileCount++
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Could not read selected ZIP file.")

            require(fileCount > 0) { "The ZIP archive contained no importable source files." }

            // Unwrap single top-level wrapper folder if present
            val topEntries = rawDir.listFiles()?.toList().orEmpty()
            val effectiveRoot = if (topEntries.size == 1 && topEntries.first().isDirectory) {
                topEntries.first()
            } else {
                rawDir
            }

            val allPaths = listRelativeFiles(effectiveRoot)
            val lowerPaths = allPaths.map { it.lowercase(Locale.US) }

            val isAndroid = lowerPaths.any { it.endsWith("build.gradle") || it.endsWith("build.gradle.kts") } &&
                lowerPaths.any { it.endsWith("androidmanifest.xml") }
            val isFlutter = lowerPaths.any { it.endsWith("pubspec.yaml") }
            val isWeb = lowerPaths.any { it.endsWith("index.html") || it.endsWith(".html") }
            val isPython = lowerPaths.any { it.endsWith(".py") }
            val isNode = lowerPaths.any { it.endsWith("package.json") || it.endsWith(".js") }

            val detectedLabel = when {
                isAndroid -> "Android (Gradle)"
                isFlutter -> "Flutter"
                isWeb -> "Web (HTML/CSS/JS) → Wrapped as Android WebView APK"
                isPython -> "Python → Termux + WebView Launcher APK"
                isNode -> "Node.js/JS → Wrapped as Android APK"
                else -> "General Source Code → GitHub APK Scaffold"
            }

            onProgress("Detected: $detectedLabel. Preparing APK workflow…")

            // Ensure target directory has ready GitHub Actions workflow
            val wfDir = File(effectiveRoot, ".github/workflows").apply { mkdirs() }
            when {
                isAndroid -> {
                    val wf = File(wfDir, "build-apk.yml")
                    if (!wf.exists()) wf.writeText(DEFAULT_GITHUB_APK_WORKFLOW)
                }
                isFlutter -> {
                    File(wfDir, "build-apk.yml").writeText(FLUTTER_GITHUB_APK_WORKFLOW)
                }
                isWeb -> {
                    wrapWebProjectAsAndroidApk(effectiveRoot, baseName)
                    File(wfDir, "build-apk.yml").writeText(DEFAULT_GITHUB_APK_WORKFLOW)
                }
                else -> {
                    wrapGenericSourceInfoAsApk(effectiveRoot, baseName, detectedLabel, allPaths.take(40))
                    File(wfDir, "build-apk.yml").writeText(DEFAULT_GITHUB_APK_WORKFLOW)
                }
            }

            val saved = SavedProject(
                id = rawDir.name,
                title = baseName.replace('_', ' ').replace('-', ' ').replaceFirstChar { it.uppercase() },
                dir = effectiveRoot,
                files = listRelativeFiles(effectiveRoot),
                modifiedAt = System.currentTimeMillis()
            )
            saved to detectedLabel
        }
    }

    private fun wrapWebProjectAsAndroidApk(root: File, appTitle: String) {
        val webAssetsDir = File(root, "app/src/main/assets/www").apply { mkdirs() }
        root.listFiles()?.forEach { child ->
            val name = child.name.lowercase(Locale.US)
            if (name != "app" && name != ".github" && name != "build.gradle.kts" && name != "settings.gradle.kts") {
                val dest = File(webAssetsDir, child.name)
                if (child.isDirectory) child.copyRecursively(dest, overwrite = true)
                else child.copyTo(dest, overwrite = true)
            }
        }
        writeMinimalWebViewAndroidShell(root, appTitle)
    }

    private fun wrapGenericSourceInfoAsApk(root: File, appTitle: String, detected: String, files: List<String>) {
        val webAssetsDir = File(root, "app/src/main/assets/www").apply { mkdirs() }
        val fileItems = files.joinToString("\n") { "<li><code>$it</code></li>" }
        File(webAssetsDir, "index.html").writeText(
            """
            <!doctype html>
            <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>$appTitle</title>
            <style>body{background:#090d1f;color:#eef4ff;font-family:sans-serif;padding:20px}
            .card{background:#141b36;border:1px solid #2b3f75;border-radius:16px;padding:16px;margin-top:12px}
            code{color:#38bdf8}</style></head>
            <body><h2>$appTitle</h2>
            <div class="card"><b>Detected:</b> $detected<br><p>Imported by <b>Taspiya Ai</b>. Push this repo to GitHub to build an installable Android APK via Actions.</p></div>
            <div class="card"><b>Source Files:</b><ul>$fileItems</ul></div></body></html>
            """.trimIndent()
        )
        writeMinimalWebViewAndroidShell(root, appTitle)
    }

    private fun writeMinimalWebViewAndroidShell(root: File, appTitle: String) {
        val safeTitle = appTitle.replace("\"", "").take(28).ifBlank { "Taspiya App" }
        File(root, "settings.gradle.kts").writeText(
            """
            pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
            dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
            rootProject.name = "$safeTitle"
            include(":app")
            """.trimIndent()
        )
        File(root, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application") version "8.7.2" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
            }
            """.trimIndent()
        )
        File(root, "app/build.gradle.kts").apply { parentFile?.mkdirs() }.writeText(
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
            }
            android {
                namespace = "com.taspiya.webview"
                compileSdk = 35
                defaultConfig {
                    applicationId = "com.taspiya.app.${slugify(safeTitle).take(14).ifBlank { "web" }}"
                    minSdk = 24
                    targetSdk = 35
                    versionCode = 1
                    versionName = "1.0"
                }
                compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
                kotlinOptions { jvmTarget = "17" }
            }
            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.appcompat:appcompat:1.7.0")
            }
            """.trimIndent()
        )
        File(root, "app/src/main/AndroidManifest.xml").apply { parentFile?.mkdirs() }.writeText(
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.INTERNET" />
                <application android:label="$safeTitle" android:theme="@style/Theme.AppCompat.DayNight.NoActionBar" android:usesCleartextTraffic="true">
                    <activity android:name=".MainActivity" android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent()
        )
        File(root, "app/src/main/java/com/taspiya/webview/MainActivity.kt").apply { parentFile?.mkdirs() }.writeText(
            """
            package com.taspiya.webview
            import android.annotation.SuppressLint
            import android.os.Bundle
            import android.webkit.WebView
            import android.webkit.WebViewClient
            import androidx.appcompat.app.AppCompatActivity
            class MainActivity : AppCompatActivity() {
                @SuppressLint("SetJavaScriptEnabled")
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    val wv = WebView(this)
                    wv.settings.javaScriptEnabled = true
                    wv.settings.domStorageEnabled = true
                    wv.webViewClient = WebViewClient()
                    wv.loadUrl("file:///android_asset/www/index.html")
                    setContentView(wv)
                }
            }
            """.trimIndent()
        )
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

        private val FLUTTER_GITHUB_APK_WORKFLOW = """
            name: Build Flutter APK
            on:
              push:
                branches: [ main, master ]
              workflow_dispatch:
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: subosito/flutter-action@v2
                    with:
                      channel: 'stable'
                  - run: flutter pub get
                  - run: flutter build apk --debug
                  - uses: actions/upload-artifact@v4
                    with:
                      name: taspiya-flutter-apk
                      path: build/app/outputs/flutter-apk/*.apk
        """.trimIndent()
    }
}
