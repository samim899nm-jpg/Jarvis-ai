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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.InstalledAppInfo
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.WebSearchUiState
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
    onOpenModelManager: () -> Unit = {},
    webSearchState: WebSearchUiState = WebSearchUiState(),
    availableBrowsers: List<InstalledAppInfo> = emptyList(),
    onRunWebSearch: (String) -> Unit = {},
    onOpenInExternalBrowser: (url: String, browserPackage: String?) -> Unit = { _, _ -> }
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    var urlInput by remember(webSearchState.query) {
        mutableStateOf(webSearchState.query.ifBlank { "https://developer.android.com" })
    }
    var activeUrl by remember { mutableStateOf("https://developer.android.com") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var viewMode by remember(webSearchState.results.size) {
        mutableStateOf(if (webSearchState.results.isNotEmpty()) 0 else 1) // 0=Search Results, 1=Browser
    }
    var selectedBrowserPkg by remember { mutableStateOf<String?>(null) }

    fun navigateToTarget(raw: String, forceSearch: Boolean = false) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return
        val looksLikeUrl = !forceSearch && (
            trimmed.startsWith("http://") ||
                trimmed.startsWith("https://") ||
                (trimmed.contains(".") && !trimmed.contains(" "))
            )
        if (looksLikeUrl) {
            val target = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
            activeUrl = target
            viewMode = 1
            webViewRef?.loadUrl(target)
        } else {
            viewMode = 0
            onRunWebSearch(trimmed)
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                    Column {
                        Text("Web Search & Assistant", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                        Text("Live results, in-app reader & browser chooser", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                IconButton(
                    onClick = { onOpenInExternalBrowser(activeUrl, selectedBrowserPkg) },
                    modifier = Modifier.size(48.dp).testTag("web_open_external_btn")
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Open in External Browser", tint = palette.accentCyan)
                }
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
                    modifier = Modifier.weight(1f).testTag("web_search_input"),
                    placeholder = { Text("Search web or enter URL...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = { navigateToTarget(urlInput) },
                    modifier = Modifier.testTag("web_go_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search or Go")
                }
            }

            // Mode & External Browser Target Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = viewMode == 0,
                    onClick = {
                        viewMode = 0
                        if (webSearchState.results.isEmpty() && urlInput.isNotBlank() && !urlInput.startsWith("http")) {
                            onRunWebSearch(urlInput)
                        }
                    },
                    label = { Text("Search (${webSearchState.results.size})") },
                    modifier = Modifier.testTag("web_mode_search")
                )
                FilterChip(
                    selected = viewMode == 1,
                    onClick = { viewMode = 1 },
                    label = { Text("In-App Browser") },
                    modifier = Modifier.testTag("web_mode_browser")
                )
                FilterChip(
                    selected = selectedBrowserPkg == null,
                    onClick = { selectedBrowserPkg = null },
                    label = { Text("System Default") }
                )
                availableBrowsers.take(6).forEach { browser ->
                    FilterChip(
                        selected = selectedBrowserPkg == browser.packageName,
                        onClick = { selectedBrowserPkg = browser.packageName },
                        label = { Text(browser.appName) }
                    )
                }
            }

            if (viewMode == 0) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        webSearchState.isSearching -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(color = palette.accent)
                                Spacer(Modifier.height(10.dp))
                                Text("Searching DuckDuckGo & Wikipedia...", color = palette.textSecondary)
                            }
                        }
                        !webSearchState.errorMessage.isNullOrBlank() && webSearchState.results.isEmpty() -> {
                            V3SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Text(webSearchState.errorMessage, color = palette.warning)
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = { onRunWebSearch(urlInput) }) {
                                    Text("Retry Search")
                                }
                            }
                        }
                        webSearchState.results.isEmpty() -> {
                            V3SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Enter a topic or question above and tap Search to browse live results without leaving Jarvis.", color = palette.textSecondary)
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (webSearchState.engineUsed.isNotBlank()) {
                                    item {
                                        V3SurfaceCard(elevated = true, accentBorder = true, contentPadding = PaddingValues(12.dp)) {
                                            Text("Live Search Engine", style = MaterialTheme.typography.labelMedium, color = palette.accentCyan)
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "Showing ${webSearchState.results.size} live results via ${webSearchState.engineUsed}. Tap any result to open in-app or launch externally.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.textPrimary
                                            )
                                        }
                                    }
                                }
                                items(webSearchState.results, key = { it.url }) { result ->
                                    V3SurfaceCard(
                                        contentPadding = PaddingValues(12.dp),
                                        onClick = {
                                            activeUrl = result.url
                                            urlInput = result.url
                                            viewMode = 1
                                            webViewRef?.loadUrl(result.url)
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            V3StatusPill(label = result.source, color = palette.accentCyan)
                                            IconButton(
                                                onClick = { onOpenInExternalBrowser(result.url, selectedBrowserPkg) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Rounded.Public, contentDescription = "Open externally", tint = palette.accent)
                                            }
                                        }
                                        Text(
                                            text = result.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (result.snippet.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = result.snippet,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.textSecondary,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = result.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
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
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (viewMode == 0 && webSearchState.results.isNotEmpty()) {
                            val combined = webSearchState.results.joinToString("\n") {
                                "${it.title}: ${it.snippet} (${it.url})"
                            }
                            onSummarizePage(
                                "search://${urlInput.trim()}",
                                combined,
                                "Synthesize a clear, factual answer from these live search results."
                            )
                        } else {
                            webViewRef?.evaluateJavascript("(function(){ return document.body ? document.body.innerText : ''; })()") { raw ->
                                val decoded = runCatching { JSONTokener(raw ?: "\"\"").nextValue()?.toString().orEmpty() }.getOrDefault("")
                                onSummarizePage(activeUrl, decoded, "Summarize the main points of this web page clearly.")
                            }
                        }
                    },
                    enabled = !isAnalyzing,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.Summarize, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (viewMode == 0) "AI Answer" else "Summarize Page")
                }
                OutlinedButton(
                    onClick = { onOpenInExternalBrowser(activeUrl, selectedBrowserPkg) },
                    enabled = !isAnalyzing
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("External")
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
                            text = if (isAnalyzing) "Analyzing..." else browserSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary
                        )
                    }
                }
            }
        }
    }
}
