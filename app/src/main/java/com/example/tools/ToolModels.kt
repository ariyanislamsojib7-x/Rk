package com.example.tools

import android.graphics.Bitmap

enum class AssistantPhase {
    IDLE,
    LISTENING,
    THINKING,
    EXECUTING,
    SPEAKING,
    AWAITING_CONFIRMATION,
    ERROR
}

enum class ToolCategory(val label: String) {
    APPS("Apps"),
    CAMERA_MEDIA("Camera & Media"),
    COMMUNICATION("Communication"),
    INTERNET("Internet & Search"),
    SETTINGS("Device Settings"),
    PRODUCTIVITY("Productivity"),
    ACCESSIBILITY("Accessibility"),
    SCREEN("Screen AI"),
    MEMORY("Memory & Notes")
}

enum class ExecutionStatus {
    SUCCESS,
    OPENED,
    FAILED,
    NEEDS_PERMISSION,
    NEEDS_CONFIRMATION,
    CANCELLED,
    UNSUPPORTED
}

data class ToolParameter(
    val name: String,
    val description: String,
    val required: Boolean = false
)

data class ToolExecutionResult(
    val toolName: String,
    val status: ExecutionStatus,
    val message: String,
    val detail: String? = null,
    val requiredPermission: String? = null,
    val matchingContacts: List<ContactCandidate> = emptyList()
)

data class ContactCandidate(
    val id: String,
    val name: String,
    val phoneNumber: String,
    val label: String = "Mobile"
)

data class PendingConfirmation(
    val title: String,
    val summary: String,
    val warningNote: String? = null,
    val actionType: String,
    val recipientName: String? = null,
    val recipientPhone: String? = null,
    val messageBody: String? = null,
    val toolCall: PlannedToolCall,
    val disambiguationOptions: List<ContactCandidate> = emptyList()
)

data class MemorySuggestion(
    val category: String,
    val content: String
)

data class PlannedToolCall(
    val toolName: String,
    val parameters: Map<String, String> = emptyMap(),
    val requiresConfirmation: Boolean = false
)

data class AiPlanResponse(
    val spokenReply: String,
    val displayReply: String,
    val detectedLanguage: String,
    val toolCalls: List<PlannedToolCall>,
    val clarificationNeeded: Boolean,
    val memorySuggestion: MemorySuggestion?
)

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempC: Float,
    val networkType: String,
    val availableStorageGb: Float,
    val totalStorageGb: Float,
    val availableRamGb: Float,
    val totalRamGb: Float,
    val installedAppCount: Int,
    val mediaActive: Boolean,
    val androidVersion: String
)

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

data class AttachedMedia(
    val label: String,
    val mimeType: String,
    val bitmap: Bitmap? = null,
    val uriString: String? = null
)

data class JarvisTool(
    val name: String,
    val description: String,
    val category: ToolCategory,
    val requiredPermission: String? = null,
    val isSensitive: Boolean = false,
    val parameters: List<ToolParameter> = emptyList(),
    val execute: suspend (Map<String, String>) -> ToolExecutionResult
)
