package com.example.builder

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class GitHubUser(
    val login: String,
    val name: String,
    val avatarUrl: String,
    val htmlUrl: String
)

data class GitHubRepo(
    val name: String,
    val fullName: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val htmlUrl: String
)

data class GitHubWorkflowRun(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String,
    val htmlUrl: String,
    val createdAt: String
)

data class GitHubDeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val intervalSeconds: Int,
    val expiresInSeconds: Int
)

/**
 * Direct HTTPS client for GitHub REST API v2022-11-28.
 * Tokens are supplied by the user and persisted only in local DataStore (never hardcoded).
 */
class GitHubBridge {

    private fun openConnection(endpoint: String, token: String, method: String = "GET"): HttpURLConnection {
        val url = URL("https://api.github.com$endpoint")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        conn.setRequestProperty("User-Agent", "Taspiya-Ai-Android")
        if (token.isNotBlank()) {
            conn.setRequestProperty("Authorization", "Bearer ${token.trim()}")
        }
        return conn
    }

    private fun readBody(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    }

    suspend fun verifyAccount(token: String): Result<GitHubUser> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = token.trim()
            require(clean.isNotEmpty()) { "Please enter your GitHub Personal Access Token." }
            val conn = openConnection("/user", clean, "GET")
            try {
                val code = conn.responseCode
                val body = readBody(conn)
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
                    throw IllegalStateException(msg.ifBlank { "GitHub authentication failed (HTTP $code)." })
                }
                val json = JSONObject(body)
                GitHubUser(
                    login = json.getString("login"),
                    name = json.optString("name", "").ifBlank { json.getString("login") },
                    avatarUrl = json.optString("avatar_url", ""),
                    htmlUrl = json.optString("html_url", "https://github.com/${json.getString("login")}")
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun listRepos(token: String): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openConnection("/user/repos?sort=updated&per_page=30&affiliation=owner,collaborator", token, "GET")
            try {
                val code = conn.responseCode
                val body = readBody(conn)
                if (code !in 200..299) {
                    throw IllegalStateException("Could not load repositories (HTTP $code).")
                }
                val arr = JSONArray(body)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            GitHubRepo(
                                name = obj.getString("name"),
                                fullName = obj.getString("full_name"),
                                defaultBranch = obj.optString("default_branch", "main").ifBlank { "main" },
                                isPrivate = obj.optBoolean("private", false),
                                htmlUrl = obj.optString("html_url", "")
                            )
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun createRepo(token: String, repoName: String, isPrivate: Boolean): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = repoName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "-")
            require(clean.isNotEmpty()) { "Enter a valid repository name." }
            val conn = openConnection("/user/repos", token, "POST")
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            try {
                val payload = JSONObject().apply {
                    put("name", clean)
                    put("private", isPrivate)
                    put("auto_init", true)
                    put("description", "Created by Taspiya Ai Code & Project Builder")
                }
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = readBody(conn)
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
                    throw IllegalStateException(msg.ifBlank { "Repo creation failed (HTTP $code)." })
                }
                val obj = JSONObject(body)
                GitHubRepo(
                    name = obj.getString("name"),
                    fullName = obj.getString("full_name"),
                    defaultBranch = obj.optString("default_branch", "main").ifBlank { "main" },
                    isPrivate = obj.optBoolean("private", isPrivate),
                    htmlUrl = obj.optString("html_url", "")
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun pushProject(
        token: String,
        repoFullName: String,
        project: SavedProject,
        onProgress: (String) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(repoFullName.contains("/")) { "Select a GitHub repository first." }
            val files = project.files
            require(files.isNotEmpty()) { "No files found in project." }

            var uploaded = 0
            files.forEachIndexed { idx, relPath ->
                val file = File(project.dir, relPath)
                if (!file.exists() || !file.isFile) return@forEachIndexed
                onProgress("Uploading ${idx + 1}/${files.size}: $relPath")

                val safeRel = relPath.trimStart('/')
                val existingSha = fetchExistingFileSha(token, repoFullName, safeRel)
                val base64Content = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)

                val conn = openConnection("/repos/$repoFullName/contents/$safeRel", token, "PUT")
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                try {
                    val payload = JSONObject().apply {
                        put("message", "Taspiya Ai: update $safeRel")
                        put("content", base64Content)
                        if (!existingSha.isNullOrBlank()) {
                            put("sha", existingSha)
                        }
                    }
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        val errBody = readBody(conn)
                        val msg = runCatching { JSONObject(errBody).optString("message") }.getOrNull().orEmpty()
                        throw IllegalStateException("Upload failed for $safeRel: ${msg.ifBlank { "HTTP $code" }}")
                    }
                    uploaded++
                } finally {
                    conn.disconnect()
                }
            }
            uploaded
        }
    }

    private fun fetchExistingFileSha(token: String, repoFullName: String, relPath: String): String? {
        val conn = openConnection("/repos/$repoFullName/contents/$relPath", token, "GET")
        return try {
            if (conn.responseCode == 200) {
                val json = JSONObject(readBody(conn))
                json.optString("sha", "").takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun listWorkflowRuns(token: String, repoFullName: String): Result<List<GitHubWorkflowRun>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openConnection("/repos/$repoFullName/actions/runs?per_page=6", token, "GET")
            try {
                val code = conn.responseCode
                val body = readBody(conn)
                if (code !in 200..299) {
                    throw IllegalStateException("Could not fetch GitHub Actions runs (HTTP $code).")
                }
                val arr = JSONObject(body).optJSONArray("workflow_runs") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            GitHubWorkflowRun(
                                id = obj.optLong("id", i.toLong()),
                                name = obj.optString("name", "Build Workflow"),
                                status = obj.optString("status", "unknown"),
                                conclusion = obj.optString("conclusion", ""),
                                htmlUrl = obj.optString("html_url", ""),
                                createdAt = obj.optString("created_at", "").take(16).replace("T", " ")
                            )
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
    }
}
