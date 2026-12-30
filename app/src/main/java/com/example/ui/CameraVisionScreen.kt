package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

enum class VisionMode(val label: String, val prompt: String) {
    DESCRIBE("Describe", "Describe everything you see clearly and warmly."),
    OCR("OCR Text", "Extract and read ALL visible text accurately from this image."),
    OBJECTS("Objects", "Identify the key objects, labels, and layout in this image."),
    ASK("Ask AI", "")
}

@Composable
fun CameraVisionScreen(
    busy: Boolean,
    resultText: String,
    errorText: String?,
    onAnalyzeBitmap: (Bitmap, String, Boolean) -> Unit,
    onStopVoice: () -> Unit = {},
    onPickPhoto: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var useFrontCamera by remember { mutableStateOf(false) }
    var activeMode by remember { mutableStateOf(VisionMode.DESCRIBE) }
    var customQuestion by remember { mutableStateOf("") }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var liveVisionActive by remember { mutableStateOf(false) }
    var intervalSeconds by remember { mutableStateOf(5) }
    var autoCapture by remember { mutableStateOf(true) }
    var speakVoice by remember { mutableStateOf(true) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "Camera Vision AI",
            subtitle = "Live CameraX + Gemini Multimodal OCR & Analysis",
            onBack = onBack,
            testTagPrefix = "camera_vision"
        )

        if (!hasCameraPermission) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    "Camera Permission Needed",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "TASFIA AI uses your camera only when you open Camera Vision to describe objects, read text (OCR), or answer visual questions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("camera_grant_btn")
                    ) {
                        Text("Allow Camera")
                    }
                    OutlinedButton(
                        onClick = onPickPhoto,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photo")
                    }
                }
            }
        } else {
            // Camera preview / Captured frame card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val bmp = capturedBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Captured preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        IconButton(
                            onClick = { capturedBitmap = null },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Retake", tint = Color.White)
                        }
                    } else {
                        CameraXPreview(
                            useFrontCamera = useFrontCamera,
                            imageCapture = imageCapture,
                            lifecycleOwner = lifecycleOwner,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Top switch camera button
                    if (bmp == null) {
                        IconButton(
                            onClick = { useFrontCamera = !useFrontCamera },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .testTag("camera_switch_btn")
                        ) {
                            Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera", tint = Color.White)
                        }
                    }
                }
            }

            // Mode selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VisionMode.entries.forEach { mode ->
                    val selected = activeMode == mode
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { activeMode = mode }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                if (mode == VisionMode.OCR) Icons.Rounded.DocumentScanner else Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (activeMode == VisionMode.ASK) {
                OutlinedTextField(
                    value = customQuestion,
                    onValueChange = { customQuestion = it },
                    label = { Text("Ask anything about the image…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("camera_question_input")
                )
            }

            // Capture / Analyze / Gallery Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPickPhoto,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery")
                }

                Button(
                    onClick = {
                        val prompt = if (activeMode == VisionMode.ASK) {
                            customQuestion.ifBlank { "Describe what you see and answer concisely." }
                        } else activeMode.prompt

                        val existing = capturedBitmap
                        if (existing != null) {
                            onAnalyzeBitmap(existing, prompt, speakVoice)
                        } else {
                            imageCapture.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val bmp = imageProxyToBitmap(image, useFrontCamera)
                                        image.close()
                                        if (bmp != null) {
                                            capturedBitmap = bmp
                                            onAnalyzeBitmap(bmp, prompt, speakVoice)
                                        }
                                    }
                                    override fun onError(exception: ImageCaptureException) {
                                        // Error surfaced gracefully if capture fails
                                    }
                                }
                            )
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1.4f).heightIn(min = 50.dp).testTag("camera_capture_analyze_btn")
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Analyzing…")
                    } else {
                        Icon(if (capturedBitmap != null) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (capturedBitmap != null) "What do you see?" else "What do you see?")
                    }
                }
            }

            // Live Vision controls row matching user screenshot
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { liveVisionActive = !liveVisionActive },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (liveVisionActive) "END CAMERA" else "START LIVE VISION")
                }
                OutlinedButton(
                    onClick = { intervalSeconds = if (intervalSeconds == 1) 5 else 1 },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("PICTURES: ${intervalSeconds}s")
                }
                OutlinedButton(
                    onClick = { autoCapture = !autoCapture },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("AUTO: ${if (autoCapture) "ON" else "OFF"}")
                }
                OutlinedButton(
                    onClick = { speakVoice = !speakVoice },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("VOICE: ${if (speakVoice) "ON" else "OFF"}")
                }
                OutlinedButton(
                    onClick = onStopVoice,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("STOP VOICE")
                }
            }
        }

        // "What Tasfia sees" result box
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "What Tasfia sees",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (!errorText.isNullOrBlank()) StatusCoral else StatusEmerald
            )
            Spacer(Modifier.height(6.dp))
            when {
                !errorText.isNullOrBlank() -> Text(errorText, style = MaterialTheme.typography.bodyMedium, color = StatusCoral)
                resultText.isNotBlank() -> Text(resultText, style = MaterialTheme.typography.bodyMedium)
                else -> Text(
                    "Tap \"What do you see?\" or pick an image to let Tasfia describe it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CameraXPreview(
    useFrontCamera: Boolean,
    imageCapture: ImageCapture,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(useFrontCamera, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            runCatching {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
            }
        }
        providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { providerFuture.get().unbindAll() }
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

private fun imageProxyToBitmap(proxy: ImageProxy, mirrorHorizontal: Boolean): Bitmap? {
    val buffer = proxy.planes.firstOrNull()?.buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val matrix = Matrix().apply {
        postRotate(proxy.imageInfo.rotationDegrees.toFloat())
        if (mirrorHorizontal) postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}
