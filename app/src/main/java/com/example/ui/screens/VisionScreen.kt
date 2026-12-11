package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.services.JarvisScreenCaptureService
import com.example.services.ScreenCaptureBus
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisionScreen(
    visionAnswer: String,
    isAnalyzing: Boolean,
    activeModelLabel: String,
    onAnalyzeImage: (prompt: String, base64Jpeg: String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val theme = LocalJarvisTheme.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraEnabled by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var questionText by remember { mutableStateOf("Describe everything visible in detail and extract any readable text.") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val screenState by ScreenCaptureBus.state.collectAsStateWithLifecycle()
    LaunchedEffect(screenState.capturedAtMs) {
        screenState.capturedBitmap?.let { bmp ->
            selectedBitmap = bmp
            statusMessage = "Screen frame captured with explicit user consent."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) cameraEnabled = true
        else statusMessage = "Camera permission denied. You can still use Photo Picker or Screen Capture."
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeScaledBitmap(context, uri) }
                if (bmp != null) {
                    selectedBitmap = bmp
                    statusMessage = "Loaded photo from Android Photo Picker."
                } else {
                    statusMessage = "Could not decode selected image."
                }
            }
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (res.resultCode == android.app.Activity.RESULT_OK && data != null) {
            JarvisScreenCaptureService.startSingleCapture(context, res.resultCode, data)
        } else {
            statusMessage = "Screen capture cancelled."
        }
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeonGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("JARVIS Vision & Screen AI", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Model: $activeModelLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primaryNeon
                        )
                    }
                }
                if (screenState.isCapturing) {
                    Text("CAPTURING SCREEN", style = MaterialTheme.typography.labelSmall, color = HudAmber)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (hasCameraPermission) {
                            cameraEnabled = !cameraEnabled
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier.testTag("vision_camera_toggle_btn")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (cameraEnabled) "Close Camera" else "Live CameraX")
                }

                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("vision_photo_picker_btn")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload Image")
                }

                OutlinedButton(
                    onClick = {
                        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
                    },
                    modifier = Modifier.testTag("vision_screen_capture_btn")
                ) {
                    Icon(Icons.Default.ScreenshotMonitor, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Capture Screen")
                }
            }
            statusMessage?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = HudEmerald)
            }
            screenState.errorMessage?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = HudAmber)
            }
        }

        if (cameraEnabled && hasCameraPermission) {
            NeonGlassCard {
                Text("CameraX Live Scanner", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(MaterialTheme.shapes.medium)
                ) {
                    CameraXPreviewBox(
                        useFrontCamera = useFrontCamera,
                        onImageCaptureReady = { imageCapture = it },
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                val cap = imageCapture ?: return@Button
                                cap.takePicture(
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            val bmp = image.toBitmap()
                                            image.close()
                                            selectedBitmap = scaleBitmap(bmp, 1024)
                                            cameraEnabled = false
                                            statusMessage = "Captured camera frame."
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            statusMessage = "Capture error: ${exception.message}"
                                        }
                                    }
                                )
                            },
                            modifier = Modifier.testTag("vision_capture_frame_btn")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Snap Frame")
                        }
                        IconButton(onClick = { useFrontCamera = !useFrontCamera }) {
                            Icon(Icons.Default.Cameraswitch, contentDescription = "Switch camera", tint = theme.primaryNeon)
                        }
                    }
                }
            }
        }

        selectedBitmap?.let { bmp ->
            NeonGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Selected Visual Target", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { selectedBitmap = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear image")
                    }
                }
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Selected vision input",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(MaterialTheme.shapes.small)
                )
            }
        }

        NeonGlassCard {
            Text("Multimodal Query & OCR", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = { questionText = "Describe everything visible in this image concisely." },
                    label = { Text("Describe") },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { questionText = "Extract all visible text verbatim (OCR) and organize it cleanly." },
                    label = { Text("OCR Extract") },
                    leadingIcon = { Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { questionText = "Analyze this screen or code, explain what it does, and suggest improvements." },
                    label = { Text("Explain Screen / Code") }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = questionText,
                onValueChange = { questionText = it },
                label = { Text("Ask JARVIS about this image/screen") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vision_prompt_input"),
                minLines = 2,
                maxLines = 4
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    val bmp = selectedBitmap ?: return@Button
                    scope.launch {
                        val b64 = withContext(Dispatchers.IO) { encodeJpegBase64(bmp) }
                        onAnalyzeImage(questionText, b64)
                    }
                },
                enabled = selectedBitmap != null && !isAnalyzing,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vision_analyze_btn")
            ) {
                if (isAnalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Analyzing with Vision AI...")
                } else {
                    Icon(Icons.Default.Visibility, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Analyze Visual Input")
                }
            }
        }

        if (visionAnswer.isNotBlank()) {
            NeonGlassCard(borderColor = HudEmerald) {
                Text("Vision AI Analysis", style = MaterialTheme.typography.titleMedium, color = HudEmerald)
                Spacer(modifier = Modifier.height(6.dp))
                Text(visionAnswer, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun CameraXPreviewBox(
    useFrontCamera: Boolean,
    onImageCaptureReady: (ImageCapture) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(useFrontCamera, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        providerFuture.addListener({
            runCatching {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                onImageCaptureReady(capture)
            }
        }, executor)

        onDispose {
            runCatching { providerFuture.get().unbindAll() }
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val raw = BitmapFactory.decodeStream(stream) ?: return null
            scaleBitmap(raw, 1024)
        }
    }.getOrNull()
}

private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (w <= maxDim && h <= maxDim) return src
    val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
    return Bitmap.createScaledBitmap(src, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
}

private fun encodeJpegBase64(bitmap: Bitmap): String {
    val scaled = scaleBitmap(bitmap, 1024)
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}
