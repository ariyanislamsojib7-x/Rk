package com.example.builder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "TermuxBridge"
private const val TERMUX_PACKAGE = "com.termux"

data class TermuxCommandPlan(
    val command: String,
    val explanation: String,
    val isPotentiallyDestructive: Boolean
)

sealed interface TermuxLaunchResult {
    data class Executed(val message: String) : TermuxLaunchResult
    data class CopiedAndOpened(val message: String) : TermuxLaunchResult
    data class CopiedOnly(val message: String) : TermuxLaunchResult
}

class TermuxBridge(private val context: Context) {

    private val aiClient by lazy {
        Firebase.ai(
            backend = GenerativeBackend.googleAI(),
            useLimitedUseAppCheckTokens = true
        )
    }

    private val termuxModel by lazy {
        aiClient.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    fun isTermuxInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: Exception) {
        false
    }

    suspend fun generateCommand(userGoal: String): Result<TermuxCommandPlan> = withContext(Dispatchers.IO) {
        try {
            val prompt = """
                Convert this user request into a safe, working Termux bash command sequence.
                Return ONLY valid JSON:
                {"command": "...", "explanation": "short explanation in user language (bn/en)", "isPotentiallyDestructive": false}
                User request: $userGoal
            """.trimIndent()
            val text = withTimeout(18_000L) {
                termuxModel.generateContent(prompt).text.orEmpty()
            }
            val json = JSONObject(text)
            val cmd = json.optString("command", "").trim()
            if (cmd.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Empty Termux command generated."))
            }
            Result.success(
                TermuxCommandPlan(
                    command = cmd,
                    explanation = json.optString("explanation", "Ready to run in Termux."),
                    isPotentiallyDestructive = json.optBoolean("isPotentiallyDestructive", false)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Termux command generation failed", e)
            Result.failure(e)
        }
    }

    fun openTermuxApp(): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun copyToClipboard(command: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Termux command", command))
    }

    /**
     * Attempts direct Termux RUN_COMMAND execution first. If Termux external apps
     * permission isn't enabled in ~/.termux/termux.properties, safely copies command
     * and opens Termux app directly so the user can paste & run immediately.
     */
    fun runOrOpenInTermux(command: String): TermuxLaunchResult {
        copyToClipboard(command)
        if (!isTermuxInstalled()) {
            return TermuxLaunchResult.CopiedOnly(
                "Command copied! Install Termux (from F-Droid or GitHub) to run commands on your phone."
            )
        }

        val runAttempt = runCatching {
            val intent = Intent().apply {
                setClassName(TERMUX_PACKAGE, "com.termux.app.RunCommandService")
                action = "com.termux.RUN_COMMAND"
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", command))
                putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
            }
            context.startService(intent)
        }
        return if (runAttempt.isSuccess) {
            TermuxLaunchResult.Executed("Sent command to Termux (also copied to clipboard).")
        } else {
            openTermuxApp()
            TermuxLaunchResult.CopiedAndOpened(
                "Command copied & Termux opened — paste and press Enter. (To auto-run, enable allow-external-apps=true in ~/.termux/termux.properties)"
            )
        }
    }
}
