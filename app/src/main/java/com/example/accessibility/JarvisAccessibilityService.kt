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

    private val labelSynonyms: Map<String, List<String>> = mapOf(
        "ওয়াইফাই" to listOf("wi-fi", "wifi", "internet", "network & internet", "connections"),
        "ওয়াইফাই" to listOf("wi-fi", "wifi", "internet", "network & internet", "connections"),
        "ব্লুটুথ" to listOf("bluetooth", "connected devices", "connections"),
        "ব্যাটারি" to listOf("battery", "power"),
        "ডিসপ্লে" to listOf("display", "brightness", "screen"),
        "সাউন্ড" to listOf("sound", "vibration", "volume", "audio"),
        "স্টোরেজ" to listOf("storage", "device care"),
        "সিকিউরিটি" to listOf("security", "privacy", "lock screen"),
        "লোকেশন" to listOf("location", "gps"),
        "হটস্পট" to listOf("hotspot", "tethering", "mobile hotspot"),
        "মোবাইল ডাটা" to listOf("mobile data", "cellular", "data", "sim"),
        "ফ্লাইট মোড" to listOf("airplane mode", "flight mode", "aeroplane"),
        "এয়ারপ্লেন" to listOf("airplane mode", "flight mode", "aeroplane"),
        "অ্যাবাউট" to listOf("about phone", "about device", "device info"),
        "অ্যাবাউট ফোন" to listOf("about phone", "about device", "device info"),
        "ডার্ক মোড" to listOf("dark mode", "dark theme"),
        "অটো রোটেট" to listOf("auto-rotate", "auto rotate", "rotation"),
        "ফ্ল্যাশলাইট" to listOf("flashlight", "torch"),
        "টর্চ" to listOf("flashlight", "torch"),
        "সার্চ" to listOf("search", "find"),
        "ইন্সটল" to listOf("install", "confirm"),
        "অনুমতি" to listOf("allow", "grant", "permit"),
        "ঠিক আছে" to listOf("ok", "done", "confirm"),
        "ডাউনলোড" to listOf("download", "downloads"),
        "অ্যাপস" to listOf("apps", "applications", "app management"),
        "অ্যাপ" to listOf("apps", "applications", "app management"),
        "হোম" to listOf("home"),
        "ব্যাক" to listOf("back", "navigate up"),
        "সেন্ড" to listOf("send", "পাঠান"),
        "পাঠান" to listOf("send"),
        "নেটওয়ার্ক" to listOf("network", "network & internet", "connections", "mobile network"),
        "নেটওয়ার্ক" to listOf("network", "network & internet", "connections", "mobile network"),
        "কানেকশন" to listOf("connections", "connected devices", "network & internet"),
        "নোটিফিকেশন" to listOf("notifications", "apps & notifications", "notification"),
        "সিস্টেম" to listOf("system", "system settings", "general management"),
        "আপডেট" to listOf("system update", "software update", "update"),
        "অ্যাকাউন্ট" to listOf("accounts", "passwords & accounts", "users & accounts"),
        "প্রাইভেসি" to listOf("privacy", "security & privacy"),
        "পারমিশন" to listOf("permissions", "app permissions", "permission manager"),
        "ফাইল" to listOf("files", "file manager", "my files", "storage"),
        "ফাইলস" to listOf("files", "file manager", "my files", "storage"),
        "মেমোরি" to listOf("memory", "ram", "storage"),
        "ভাষা" to listOf("languages", "language", "languages & input"),
        "ডেভেলপার" to listOf("developer options", "developer"),
        "অ্যাক্সেসিবিলিটি" to listOf("accessibility"),
        "এক্সেসিবিলিটি" to listOf("accessibility"),
        "স্ক্রিন" to listOf("display", "screen", "lock screen"),
        "অ্যাপ ইনফো" to listOf("app info", "app details"),
        "ভলিউম" to listOf("volume", "sound", "sound & vibration"),
        "সিম" to listOf("sim", "sim cards", "mobile network"),
        "কল" to listOf("call", "phone", "dialer"),
        "মেসেজ" to listOf("messages", "messaging", "sms"),
        "ক্যামেরা" to listOf("camera"),
        "গ্যালারি" to listOf("gallery", "photos"),
        "লাইট" to listOf("flashlight", "torch", "light"),
        "ফ্ল্যাশ" to listOf("flashlight", "torch"),
        "নাইট মোড" to listOf("night light", "dark mode", "dark theme", "eye comfort"),
        "রোটেশন" to listOf("auto-rotate", "auto rotate", "rotation"),
        "ব্রাইটনেস" to listOf("brightness", "display"),
        "ইউটিউব" to listOf("youtube"),
        "ফেসবুক" to listOf("facebook"),
        "হোয়াটসঅ্যাপ" to listOf("whatsapp"),
        "হোয়াটসঅ্যাপ" to listOf("whatsapp"),
        "ইনস্টাগ্রাম" to listOf("instagram"),
        "টিকটক" to listOf("tiktok")
    )

    private fun expandQueryTerms(labelQuery: String): List<String> {
        val clean = labelQuery.trim().lowercase()
        val out = linkedSetOf(clean)
        labelSynonyms[clean]?.let { out.addAll(it) }
        labelSynonyms.forEach { (key, values) ->
            if (clean.contains(key)) out.addAll(values)
        }
        return out.toList()
    }

    private fun nodeLabelText(node: AccessibilityNodeInfo): String {
        val t = node.text?.toString()?.trim().orEmpty()
        val d = node.contentDescription?.toString()?.trim().orEmpty()
        val h = node.hintText?.toString()?.trim().orEmpty()
        return "$t $d $h".trim().lowercase()
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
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
        return false
    }

    fun tapElementByLabel(labelQuery: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val terms = expandQueryTerms(labelQuery)
        if (terms.isEmpty() || terms.all { it.isBlank() }) return false
        if (terms.any { term -> sensitiveKeywords.any { term.contains(it) } }) return false

        var fallbackMatch: AccessibilityNodeInfo? = null

        fun findExactFirst(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null || node.isPassword) return null
            val rawText = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val rawDesc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (terms.any { t -> rawText == t || rawDesc == t }) {
                return node
            }
            if (fallbackMatch == null) {
                val combined = nodeLabelText(node)
                if (combined.isNotEmpty() && terms.any { t -> combined.contains(t) }) {
                    fallbackMatch = node
                }
            }
            for (i in 0 until node.childCount) {
                findExactFirst(node.getChild(i))?.let { return it }
            }
            return null
        }

        val targetNode = findExactFirst(root) ?: fallbackMatch ?: return false
        return clickNodeOrParent(targetNode)
    }

    fun toggleSwitchByLabel(labelQuery: String, desiredOn: Boolean?): Boolean {
        val root = rootInActiveWindow ?: return false
        val terms = expandQueryTerms(labelQuery)
        if (terms.isEmpty() || terms.any { term -> sensitiveKeywords.any { term.contains(it) } }) return false

        fun findToggleInBranch(branch: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (branch == null) return null
            if (branch.isCheckable) return branch
            for (i in 0 until branch.childCount) {
                findToggleInBranch(branch.getChild(i))?.let { return it }
            }
            return null
        }

        fun findRowAndToggle(node: AccessibilityNodeInfo?): Boolean {
            if (node == null || node.isPassword) return false
            val combined = nodeLabelText(node)
            if (combined.isNotEmpty() && terms.any { t -> combined.contains(t) }) {
                // Check sibling/parent container for a Switch or CheckBox
                val toggle = findToggleInBranch(node)
                    ?: findToggleInBranch(node.parent)
                    ?: findToggleInBranch(node.parent?.parent)
                if (toggle != null) {
                    if (desiredOn != null && toggle.isChecked == desiredOn) {
                        return true // Already in requested state
                    }
                    return clickNodeOrParent(toggle)
                }
                // Fallback for Quick Settings tiles which use selected/contentDescription instead of isCheckable
                val descLower = (node.contentDescription?.toString() ?: node.text?.toString() ?: "").lowercase()
                if (desiredOn != null) {
                    val looksOn = node.isSelected || descLower.contains(" on") || descLower.endsWith("on")
                    val looksOff = descLower.contains(" off") || descLower.endsWith("off")
                    if ((desiredOn && looksOn && !looksOff) || (!desiredOn && looksOff)) {
                        return true
                    }
                }
                return clickNodeOrParent(node)
            }
            for (i in 0 until node.childCount) {
                if (findRowAndToggle(node.getChild(i))) return true
            }
            return false
        }

        return findRowAndToggle(root)
    }

    fun readConciseScreenText(maxItems: Int = 35): String {
        val snap = captureScreenSnapshot() ?: return "Screen text unavailable."
        return snap.toPromptSummary().lines().take(maxItems).joinToString("\n")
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
            "power_dialog", "power" -> GLOBAL_ACTION_POWER_DIALOG
            "split_screen", "split" -> GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            "lock_screen", "lock" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                GLOBAL_ACTION_LOCK_SCREEN
            } else return false
            "screenshot", "capture" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                GLOBAL_ACTION_TAKE_SCREENSHOT
            } else return false
            else -> return false
        }
        return performGlobalAction(globalAction)
    }

    fun performSwipe(direction: String): Boolean {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat().coerceAtLeast(300f)
        val h = metrics.heightPixels.toFloat().coerceAtLeast(500f)
        val (sx, sy, ex, ey) = when (direction.lowercase()) {
            "up", "next" -> arrayOf(w * 0.5f, h * 0.78f, w * 0.5f, h * 0.24f)
            "down", "prev", "previous" -> arrayOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.80f)
            "left" -> arrayOf(w * 0.84f, h * 0.5f, w * 0.16f, h * 0.5f)
            "right" -> arrayOf(w * 0.16f, h * 0.5f, w * 0.84f, h * 0.5f)
            else -> arrayOf(w * 0.5f, h * 0.78f, w * 0.5f, h * 0.24f)
        }
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 160L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun tapByPercent(xPercent: Float, yPercent: Float): Boolean {
        val metrics = resources.displayMetrics
        val x = (xPercent.coerceIn(0f, 100f) / 100f) * metrics.widthPixels.toFloat()
        val y = (yPercent.coerceIn(0f, 100f) / 100f) * metrics.heightPixels.toFloat()
        return tapCoordinate(x, y)
    }

    fun longPressElementByLabel(labelQuery: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = labelQuery.trim().lowercase()
        if (target.isEmpty() || sensitiveKeywords.any { target.contains(it) }) return false

        fun findAndLongPress(node: AccessibilityNodeInfo?): Boolean {
            if (node == null || node.isPassword) return false
            val label = (node.text?.toString() ?: node.contentDescription?.toString() ?: "").lowercase()
            if (label.contains(target)) {
                var current: AccessibilityNodeInfo? = node
                while (current != null) {
                    if (current.isLongClickable) {
                        return current.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
                    }
                    current = current.parent
                }
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    val path = Path().apply { moveTo(rect.centerX().toFloat(), rect.centerY().toFloat()) }
                    val stroke = GestureDescription.StrokeDescription(path, 0L, 520L)
                    return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
                }
            }
            for (i in 0 until node.childCount) {
                if (findAndLongPress(node.getChild(i))) return true
            }
            return false
        }

        return findAndLongPress(root)
    }

    fun pressEnterOrSend(): Boolean {
        val root = rootInActiveWindow ?: return false
        // Try IME Enter on focused editable field first
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            if (focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
                return true
            }
        }
        // Fallback: click common Send / Search / Submit labels
        for (keyword in listOf("send", "search", "submit", "পাঠান", "খুঁজুন")) {
            if (tapElementByLabel(keyword)) return true
        }
        return false
    }

    private fun tapCoordinate(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 25L)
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
