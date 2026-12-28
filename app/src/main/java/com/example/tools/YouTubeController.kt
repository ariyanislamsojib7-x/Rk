package com.example.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

class YouTubeController(private val context: Context) {

    fun searchYouTube(query: String): ToolExecutionResult {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) {
            return openYouTubeHome()
        }
        return try {
            val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", cleaned)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (ytIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(ytIntent)
                ToolExecutionResult(
                    toolName = "search_youtube",
                    status = ExecutionStatus.OPENED,
                    message = "Searching YouTube for \"$cleaned\"."
                )
            } else {
                val encoded = URLEncoder.encode(cleaned, "UTF-8")
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(webIntent)
                ToolExecutionResult(
                    toolName = "search_youtube",
                    status = ExecutionStatus.OPENED,
                    message = "Opened YouTube search results for \"$cleaned\" in browser."
                )
            }
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "search_youtube",
                status = ExecutionStatus.FAILED,
                message = "Could not open YouTube: ${e.localizedMessage ?: "unknown error"}"
            )
        }
    }

    private fun openYouTubeHome(): ToolExecutionResult {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = "search_youtube",
                status = ExecutionStatus.OPENED,
                message = "Opened YouTube."
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "search_youtube",
                status = ExecutionStatus.FAILED,
                message = "Could not launch YouTube."
            )
        }
    }
}
