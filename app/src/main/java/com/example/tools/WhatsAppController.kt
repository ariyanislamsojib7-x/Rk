package com.example.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

class WhatsAppController(private val context: Context) {

    fun isWhatsAppInstalled(): Boolean {
        val pm = context.packageManager
        return pm.getLaunchIntentForPackage("com.whatsapp") != null ||
            pm.getLaunchIntentForPackage("com.whatsapp.w4b") != null
    }

    fun openChatPrepared(
        phoneNumber: String?,
        message: String,
        recipientName: String? = null
    ): ToolExecutionResult {
        val encodedMessage = URLEncoder.encode(message, "UTF-8")
        val cleanedDigits = phoneNumber?.replace(Regex("[^0-9]"), "").orEmpty()

        return try {
            val intent = if (cleanedDigits.isNotEmpty()) {
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://api.whatsapp.com/send?phone=$cleanedDigits&text=$encodedMessage")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (context.packageManager.getLaunchIntentForPackage("com.whatsapp") != null) {
                        setPackage("com.whatsapp")
                    } else if (context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b") != null) {
                        setPackage("com.whatsapp.w4b")
                    }
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (context.packageManager.getLaunchIntentForPackage("com.whatsapp") != null) {
                        setPackage("com.whatsapp")
                    } else if (context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b") != null) {
                        setPackage("com.whatsapp.w4b")
                    }
                }
            }
            context.startActivity(intent)
            val targetLabel = recipientName?.takeIf { it.isNotBlank() }
                ?: phoneNumber?.takeIf { it.isNotBlank() }
                ?: "WhatsApp"
            ToolExecutionResult(
                toolName = "prepare_whatsapp",
                status = ExecutionStatus.OPENED,
                message = "Opened WhatsApp for $targetLabel with your draft message ready for review and sending.",
                detail = "Not yet sent — please tap Send inside WhatsApp."
            )
        } catch (e: Exception) {
            // Safe web fallback if WhatsApp package isn't installed
            runCatching {
                val url = if (cleanedDigits.isNotEmpty()) {
                    "https://api.whatsapp.com/send?phone=$cleanedDigits&text=$encodedMessage"
                } else {
                    "https://web.whatsapp.com/"
                }
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }.fold(
                onSuccess = {
                    ToolExecutionResult(
                        toolName = "prepare_whatsapp",
                        status = ExecutionStatus.OPENED,
                        message = "WhatsApp app is not installed; opened the WhatsApp link in your browser with the draft message.",
                        detail = "Review and send manually."
                    )
                },
                onFailure = {
                    ToolExecutionResult(
                        toolName = "prepare_whatsapp",
                        status = ExecutionStatus.FAILED,
                        message = "Could not open WhatsApp: ${e.localizedMessage ?: "app not available"}"
                    )
                }
            )
        }
    }
}
