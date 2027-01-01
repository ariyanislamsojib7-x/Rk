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
                message = "Opened Android Accessibility Settings. Enable \"Tasfiya Ai\" explicitly for full hands-free screen control."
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

    suspend fun tapControlWithScroll(label: String, maxScrolls: Int = 2): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("screen_tap")
        if (service.tapElementByLabel(label)) {
            return ToolExecutionResult(
                toolName = "screen_tap",
                status = ExecutionStatus.SUCCESS,
                message = "Tapped \"$label\"."
            )
        }
        repeat(maxScrolls) {
            if (!service.performScroll("down")) return@repeat
            kotlinx.coroutines.delay(120L)
            if (service.tapElementByLabel(label)) {
                return ToolExecutionResult(
                    toolName = "screen_tap",
                    status = ExecutionStatus.SUCCESS,
                    message = "Scrolled and tapped \"$label\"."
                )
            }
        }
        return ToolExecutionResult(
            toolName = "screen_tap",
            status = ExecutionStatus.FAILED,
            message = "Could not find \"$label\" on screen."
        )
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

    fun swipe(direction: String): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("screen_swipe")
        val ok = service.performSwipe(direction)
        return if (ok) {
            ToolExecutionResult("screen_swipe", ExecutionStatus.SUCCESS, "Swiped $direction on screen.")
        } else {
            ToolExecutionResult("screen_swipe", ExecutionStatus.FAILED, "Could not swipe $direction.")
        }
    }

    fun tapPercent(xPercent: Float, yPercent: Float): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("screen_tap_xy")
        val ok = service.tapByPercent(xPercent, yPercent)
        return if (ok) {
            ToolExecutionResult("screen_tap_xy", ExecutionStatus.SUCCESS, "Tapped screen at (${xPercent.toInt()}%, ${yPercent.toInt()}%).")
        } else {
            ToolExecutionResult("screen_tap_xy", ExecutionStatus.FAILED, "Could not dispatch screen tap.")
        }
    }

    fun longPress(label: String): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("screen_long_press")
        val ok = service.longPressElementByLabel(label)
        return if (ok) {
            ToolExecutionResult("screen_long_press", ExecutionStatus.SUCCESS, "Long-pressed \"$label\".")
        } else {
            ToolExecutionResult("screen_long_press", ExecutionStatus.FAILED, "Could not find \"$label\" to long-press.")
        }
    }

    fun pressEnterOrSend(): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("press_enter_or_send")
        val ok = service.pressEnterOrSend()
        return if (ok) {
            ToolExecutionResult("press_enter_or_send", ExecutionStatus.SUCCESS, "Pressed Enter / Send.")
        } else {
            ToolExecutionResult("press_enter_or_send", ExecutionStatus.FAILED, "No Send/Search action found on screen.")
        }
    }

    suspend fun toggleSwitch(label: String, desiredOn: Boolean? = null): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("screen_toggle_switch")
        if (service.toggleSwitchByLabel(label, desiredOn)) {
            val state = when (desiredOn) {
                true -> "ON"
                false -> "OFF"
                null -> "toggled"
            }
            return ToolExecutionResult("screen_toggle_switch", ExecutionStatus.SUCCESS, "Set \"$label\" $state.")
        }
        repeat(2) {
            if (!service.performScroll("down")) return@repeat
            kotlinx.coroutines.delay(110L)
            if (service.toggleSwitchByLabel(label, desiredOn)) {
                return ToolExecutionResult("screen_toggle_switch", ExecutionStatus.SUCCESS, "Scrolled and toggled \"$label\".")
            }
        }
        return ToolExecutionResult("screen_toggle_switch", ExecutionStatus.FAILED, "Could not find a toggle switch for \"$label\".")
    }

    suspend fun quickSettingsToggle(tileLabel: String, desiredOn: Boolean? = null): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("quick_settings_toggle")
        service.performSystemAction("quick_settings")
        var ok = false
        var waited = 0L
        while (waited < 360L && !ok) {
            kotlinx.coroutines.delay(45L)
            waited += 45L
            if (waited >= 135L) {
                ok = service.toggleSwitchByLabel(tileLabel, desiredOn)
            }
        }
        if (!ok) {
            // Try page 2 of Quick Settings with fast polling
            service.performSwipe("left")
            var page2Waited = 0L
            while (page2Waited < 270L && !ok) {
                kotlinx.coroutines.delay(45L)
                page2Waited += 45L
                if (page2Waited >= 135L) {
                    ok = service.toggleSwitchByLabel(tileLabel, desiredOn)
                }
            }
        }
        kotlinx.coroutines.delay(80L)
        service.performSystemAction("back")
        return if (ok) {
            val state = when (desiredOn) {
                true -> "ON"
                false -> "OFF"
                null -> "toggled"
            }
            ToolExecutionResult("quick_settings_toggle", ExecutionStatus.SUCCESS, "Quick Settings \"$tileLabel\" turned $state.")
        } else {
            ToolExecutionResult("quick_settings_toggle", ExecutionStatus.FAILED, "Could not find Quick Settings tile \"$tileLabel\".")
        }
    }

    fun readScreenText(): ToolExecutionResult {
        val service = JarvisAccessibilityService.instance ?: return notEnabledResult("read_screen_text")
        val text = service.readConciseScreenText()
        return ToolExecutionResult("read_screen_text", ExecutionStatus.SUCCESS, text)
    }

    private fun notEnabledResult(toolName: String): ToolExecutionResult = ToolExecutionResult(
        toolName = toolName,
        status = ExecutionStatus.NEEDS_PERMISSION,
        message = "Accessibility control is off. Enable \"Tasfiya Ai\" in Settings > Accessibility for full hands-free control.",
        requiredPermission = "ACCESSIBILITY_SERVICE"
    )
}
