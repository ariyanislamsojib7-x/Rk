package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenElement(
    val label: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val boundsCenterX: Int,
    val boundsCenterY: Int
)

data class ScreenSnapshot(
    val packageName: String,
    val visibleTexts: List<String>,
    val interactiveElements: List<ScreenElement>,
    val hasProtectedFields: Boolean,
    val capturedAtMillis: Long = System.currentTimeMillis()
) {
    fun toPromptSummary(): String = buildString {
        appendLine("Active app package: $packageName")
        if (hasProtectedFields) {
            appendLine("Note: Protected password/credential fields were detected and masked for security.")
        }
        appendLine("Visible text (${visibleTexts.size} items):")
        visibleTexts.take(40).forEach { appendLine("- $it") }
        appendLine("Interactive elements (${interactiveElements.size} items):")
        interactiveElements.take(25).forEach { el ->
            val kind = when {
                el.editable -> "input"
                el.clickable -> "button"
                else -> "item"
            }
            appendLine("- [$kind] ${el.label}")
        }
    }
}

class JarvisAccessibilityService : AccessibilityService() {

    private val sensitiveKeywords = listOf("password", "passcode", "otp", "cvv", "pin code", "secret", "verification code")

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // On-demand reading only: we do not continuously harvest screen content.
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _lastPackageName.value = pkg
        }
    }

    override fun onInterrupt() {
        // No background audio loop here.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
        super.onDestroy()
    }

    fun captureScreenSnapshot(): ScreenSnapshot? {
        val root = rootInActiveWindow ?: return null
        val texts = mutableListOf<String>()
        val elements = mutableListOf<ScreenElement>()
        var hasProtected = false
        val pkg = root.packageName?.toString().orEmpty()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 18 || texts.size > 120) return

            if (node.isPassword) {
                hasProtected = true
                return
            }

            val rawText = node.text?.toString()?.trim().orEmpty()
            val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()
            val hint = node.hintText?.toString()?.trim().orEmpty()
            val combinedLower = "$rawText $rawDesc $hint".lowercase()

            if (sensitiveKeywords.any { combinedLower.contains(it) } && node.isEditable) {
                hasProtected = true
                return
            }

            val label = rawText.ifEmpty { rawDesc }.ifEmpty { hint }
            if (label.isNotEmpty() && label.length <= 240) {
                // Redact standalone 4-8 digit OTP-like values when labeled sensitively
                val safeLabel = if (label.matches(Regex("^\\d{4,8}$")) && hasProtected) {
                    "••••"
                } else {
                    label
                }
                if (texts.none { it == safeLabel }) {
                    texts.add(safeLabel)
                }
            }

            if (node.isClickable || node.isEditable) {
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                val elementLabel = label.ifEmpty { node.viewIdResourceName?.substringAfterLast('/') ?: "Control" }
                elements.add(
                    ScreenElement(
                        label = elementLabel.take(80),
                        className = node.className?.toString()?.substringAfterLast('.') ?: "View",
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        boundsCenterX = rect.centerX(),
                        boundsCenterY = rect.centerY()
                    )
                )
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i), depth + 1)
            }
        }

        traverse(root, 0)
        return ScreenSnapshot(
            packageName = pkg,
            visibleTexts = texts,
            interactiveElements = elements,
            hasProtectedFields = hasProtected
        )
    }

    fun tapElementByLabel(labelQuery: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = labelQuery.trim().lowercase()
        if (target.isEmpty()) return false
        if (sensitiveKeywords.any { target.contains(it) }) return false

        fun findAndClick(node: AccessibilityNodeInfo?): Boolean {
            if (node == null || node.isPassword) return false
            val label = (node.text?.toString() ?: node.contentDescription?.toString() ?: "").lowercase()
            if (label.contains(target)) {
                var current: AccessibilityNodeInfo? = node
                while (current != null) {
                    if (current.isClickable) {
                        return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                    current = current.parent
                }
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    return tapCoordinate(rect.centerX().toFloat(), rect.centerY().toFloat())
                }
            }
            for (i in 0 until node.childCount) {
                if (findAndClick(node.getChild(i))) return true
            }
            return false
        }

        return findAndClick(root)
    }

    fun enterTextInFocusedOrMatchedField(targetLabel: String, textToType: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val query = targetLabel.trim().lowercase()

        fun findEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null || node.isPassword) return null
            if (node.isEditable) {
                val info = "${node.hintText?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()} ${node.text?.toString().orEmpty()}".lowercase()
                if (sensitiveKeywords.any { info.contains(it) }) return null
                if (query.isEmpty() || info.contains(query) || node.isFocused) {
                    return node
                }
            }
            for (i in 0 until node.childCount) {
                findEditable(node.getChild(i))?.let { return it }
            }
            return null
        }

        val editable = findEditable(root) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToType)
        }
        return editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun performScroll(direction: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val action = when (direction.lowercase()) {
            "up", "backward", "prev", "left" -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            else -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }

        fun findScrollable(node: AccessibilityNodeInfo?): Boolean {
            if (node == null) return false
            if (node.isScrollable && node.performAction(action)) return true
            for (i in 0 until node.childCount) {
                if (findScrollable(node.getChild(i))) return true
            }
            return false
        }

        return findScrollable(root)
    }

    fun performSystemAction(action: String): Boolean {
        val globalAction = when (action.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents", "recent", "apps" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return false
        }
        return performGlobalAction(globalAction)
    }

    private fun tapCoordinate(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _lastPackageName = MutableStateFlow("")
        val lastPackageName: StateFlow<String> = _lastPackageName.asStateFlow()
    }
}
