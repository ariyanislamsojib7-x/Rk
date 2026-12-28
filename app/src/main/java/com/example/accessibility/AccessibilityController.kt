package com.example.accessibility

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.tools.ExecutionStatus
import com.example.tools.ToolExecutionResult
import kotlinx.coroutines.flow.StateFlow

class AccessibilityController(private val context: Context) {

    val isConnected: StateFlow<Boolean> = JarvisAccessibilityService.isConnected

    fun openAccessibilitySettings(): ToolExecutionResult {
        return try {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
            ToolExecutionResult(
                toolName = "open_accessibility_settings",
                status = ExecutionStatus.OPENED,
                message = "Opened Android Accessibility Settings. Enable \"Jarvis Screen & Control Assistant\" explicitly if you want screen control."
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "open_accessibility_settings",
                status = ExecutionStatus.FAILED,
                message = "Unable to open Accessibility Settings: ${e.localizedMessage ?: "unknown error"}"
            )
        }
    }

    fun getScreenSnapshot(): ScreenSnapshot? =
        JarvisAccessibilityService.instance?.captureScreenSnapshot()

    fun scroll(direction: String): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("screen_scroll")
        val ok = service.performScroll(direction)
        return if (ok) {
            ToolExecutionResult(
                toolName = "screen_scroll",
                status = ExecutionStatus.SUCCESS,
                message = "Scrolled $direction on the current screen."
            )
        } else {
            ToolExecutionResult(
                toolName = "screen_scroll",
                status = ExecutionStatus.FAILED,
                message = "No scrollable view responded to scroll $direction."
            )
        }
    }

    fun tapControl(label: String): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("screen_tap")
        val ok = service.tapElementByLabel(label)
        return if (ok) {
            ToolExecutionResult(
                toolName = "screen_tap",
                status = ExecutionStatus.SUCCESS,
                message = "Tapped visible control \"$label\"."
            )
        } else {
            ToolExecutionResult(
                toolName = "screen_tap",
                status = ExecutionStatus.FAILED,
                message = "Could not find a safe clickable control matching \"$label\"."
            )
        }
    }

    fun enterText(fieldLabel: String, text: String): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("screen_type")
        val ok = service.enterTextInFocusedOrMatchedField(fieldLabel, text)
        return if (ok) {
            ToolExecutionResult(
                toolName = "screen_type",
                status = ExecutionStatus.SUCCESS,
                message = "Entered text into the requested non-sensitive input field."
            )
        } else {
            ToolExecutionResult(
                toolName = "screen_type",
                status = ExecutionStatus.FAILED,
                message = "No matching non-password editable field was found on screen."
            )
        }
    }

    fun systemNav(action: String): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("system_nav")
        val ok = service.performSystemAction(action)
        return if (ok) {
            ToolExecutionResult(
                toolName = "system_nav",
                status = ExecutionStatus.SUCCESS,
                message = "Performed system navigation action: $action."
            )
        } else {
            ToolExecutionResult(
                toolName = "system_nav",
                status = ExecutionStatus.FAILED,
                message = "System navigation action \"$action\" was rejected by Android."
            )
        }
    }

    private fun notEnabledResult(toolName: String): ToolExecutionResult = ToolExecutionResult(
        toolName = toolName,
        status = ExecutionStatus.NEEDS_PERMISSION,
        message = "Accessibility control is not enabled. Enable \"Jarvis Screen & Control Assistant\" in Settings > Accessibility first.",
        requiredPermission = "ACCESSIBILITY_SERVICE"
    )
}
