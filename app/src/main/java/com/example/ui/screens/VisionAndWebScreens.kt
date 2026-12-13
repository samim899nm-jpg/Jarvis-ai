package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import org.json.JSONTokener
import java.io.ByteArrayOutputStream

@Composable
fun VisionWorkspaceScreen(
    visionAnswer: String,
    isAnalyzing: Boolean,
    onAnalyzeImage: (prompt: String, base64Jpeg: String) -> Unit,
    onSpeakAnswer: (String) -> Unit,
    onBack: () -> Unit,
    hasConfiguredApiKey: Boolean = true,
    onOpenModelManager: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPerm = it
    }
    var prompt by remember { mutableStateOf("Describe what you see, extract any visible text, and highlight any errors.") }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                @Suppress("DEPRECATION")
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
                } else {
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                onAnalyzeImage(prompt, b64)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                }
                Column {
                    Text("Vision & OCR", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    Text("Camera and photo understanding", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
            }

            if (!hasConfiguredApiKey || visionAnswer.startsWith("Vision Error:")) {
                V3SurfaceCard(accentBorder = true, onClick = onOpenModelManager, contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!hasConfiguredApiKey) "Add an API key to analyze camera & photos"
                            else "AI connection issue — check API key or model",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("API Key", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                    }
                }
            }

            if (hasCameraPerm) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            val providerFuture = ProcessCameraProvider.getInstance(ctx)
                            providerFuture.addListener({
                                val provider = providerFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = surfaceProvider
                                }
                                val capture = ImageCapture.Builder().build()
                                imageCaptureRef = capture
                                runCatching {
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        capture
                                    )
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(18.dp))
                )
            } else {
                V3SurfaceCard {
                    Text("Camera permission is optional — grant Camera for live scanning or pick a photo below.", color = palette.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { camPermLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Grant Camera Permission")
                    }
                }
            }

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Vision Question") },
                shape = RoundedCornerShape(14.dp)
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasCameraPerm) {
                    Button(
                        onClick = {
                            val cap = imageCaptureRef ?: return@Button
                            cap.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val bmp = image.toBitmap()
                                        image.close()
                                        val baos = ByteArrayOutputStream()
                                        bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                                        onAnalyzeImage(prompt, Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
                                    }
                                    override fun onError(exception: ImageCaptureException) {}
                                }
                            )
                        },
                        enabled = !isAnalyzing,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Capture & Analyze")
                    }
                }
                OutlinedButton(
                    onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !isAnalyzing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Photo")
                }
            }

            if (visionAnswer.isNotBlank() || isAnalyzing) {
                V3SurfaceCard(elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAnalyzing) "Analyzing image..." else "Vision Analysis",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent
                        )
                        if (visionAnswer.isNotBlank()) {
                            IconButton(onClick = { onSpeakAnswer(visionAnswer) }) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak analysis", tint = palette.accent)
                            }
                        }
                    }
                    Text(
                        text = visionAnswer.ifBlank { "Working..." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun WebWorkspaceScreen(
    browserSummary: String,
    isAnalyzing: Boolean,
    onSummarizePage: (url: String, text: String, instruction: String) -> Unit,
    onBack: () -> Unit,
    hasConfiguredApiKey: Boolean = true,
    onOpenModelManager: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    var urlInput by remember { mutableStateOf("https://developer.android.com") }
    var activeUrl by remember { mutableStateOf("https://developer.android.com") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                }
                Text("Web Assistant", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            }

            if (!hasConfiguredApiKey || browserSummary.startsWith("Web AI Error:")) {
                V3SurfaceCard(accentBorder = true, onClick = onOpenModelManager, contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!hasConfiguredApiKey) "Add an API key to summarize & inspect web pages"
                            else "Web AI connection issue — check API key or model",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("API Key", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Enter URL or search query...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        val trimmed = urlInput.trim()
                        val target = when {
                            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
                            else -> "https://www.google.com/search?q=${android.net.Uri.encode(trimmed)}"
                        }
                        activeUrl = target
                        webViewRef?.loadUrl(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Go")
                }
            }

            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val next = request?.url?.toString() ?: return false
                                urlInput = next
                                activeUrl = next
                                return false
                            }
                        }
                        loadUrl(activeUrl)
                        webViewRef = this
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        webViewRef?.evaluateJavascript("(function(){ return document.body ? document.body.innerText : ''; })()") { raw ->
                            val decoded = runCatching { JSONTokener(raw ?: "\"\"").nextValue()?.toString().orEmpty() }.getOrDefault("")
                            onSummarizePage(activeUrl, decoded, "Summarize the main points of this web page clearly.")
                        }
                    },
                    enabled = !isAnalyzing,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.Summarize, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Summarize Page")
                }
                OutlinedButton(
                    onClick = {
                        webViewRef?.evaluateJavascript("(function(){ return Array.from(document.querySelectorAll('input,button,a')).slice(0,25).map(e=>e.innerText||e.name||e.placeholder).filter(Boolean).join(', '); })()") { raw ->
                            val decoded = runCatching { JSONTokener(raw ?: "\"\"").nextValue()?.toString().orEmpty() }.getOrDefault("")
                            onSummarizePage(activeUrl, decoded, "List the interactive controls and forms available on this page.")
                        }
                    },
                    enabled = !isAnalyzing
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Inspect Controls")
                }
            }

            if (browserSummary.isNotBlank() || isAnalyzing) {
                V3SurfaceCard(
                    elevated = true,
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = if (isAnalyzing) "Reading page..." else browserSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary
                        )
                    }
                }
            }
        }
    }
}
