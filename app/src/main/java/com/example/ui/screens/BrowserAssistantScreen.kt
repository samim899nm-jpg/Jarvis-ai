package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import org.json.JSONTokener
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserAssistantScreen(
    aiPageSummary: String,
    isAnalyzingPage: Boolean,
    onSummarizePage: (url: String, extractedText: String, instruction: String) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current
    var urlInput by remember { mutableStateOf("https://developer.android.com/jetpack/compose") }
    var currentTitle by remember { mutableStateOf("JARVIS Web Assistant") }
    var loadProgress by remember { mutableIntStateOf(100) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFormInspection by remember { mutableStateOf<String?>(null) }

    fun navigateTo(input: String) {
        val clean = input.trim()
        if (clean.isEmpty()) return
        val resolved = if (clean.startsWith("http://") || clean.startsWith("https://")) {
            clean
        } else if (clean.contains(".") && !clean.contains(" ")) {
            "https://$clean"
        } else {
            "https://duckduckgo.com/?q=${Uri.encode(clean)}"
        }
        urlInput = resolved
        webViewRef?.loadUrl(resolved)
    }

    fun extractDomText(instruction: String) {
        val wv = webViewRef ?: return
        wv.evaluateJavascript(
            "(function(){ return (document.body && document.body.innerText) ? document.body.innerText.slice(0, 6000) : ''; })();"
        ) { raw ->
            val cleanText = runCatching {
                if (raw.isNullOrBlank() || raw == "null") "" else JSONTokener(raw).nextValue()?.toString().orEmpty()
            }.getOrElse {
                raw?.trim('"').orEmpty()
            }
            onSummarizePage(wv.url ?: urlInput, cleanText, instruction)
        }
    }

    fun inspectFormsOnPage() {
        val wv = webViewRef ?: return
        wv.evaluateJavascript(
            """(function(){
                var inputs = Array.from(document.querySelectorAll('input, textarea, select'))
                    .filter(function(el){ return el.type !== 'password' && el.type !== 'hidden'; })
                    .slice(0, 12)
                    .map(function(el){ return (el.name || el.id || el.placeholder || el.type || 'field'); });
                return inputs.join(', ');
            })();""".trimIndent()
        ) { raw ->
            val fields = raw?.trim('"').orEmpty()
            pendingFormInspection = if (fields.isBlank()) {
                "No public form fields detected on this page."
            } else {
                "Detected form fields: $fields.\n\nFor security, JARVIS never auto-submits external forms without your explicit confirmation."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Language, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Website & Internet Assistant", style = MaterialTheme.typography.titleLarge)
                    Text(currentTitle, style = MaterialTheme.typography.labelSmall, color = theme.primaryNeon)
                }
                IconButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlInput)))
                        }
                    }
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = "Open in external browser", tint = theme.primaryNeon)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Search query or URL") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigateTo(urlInput) }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("browser_url_input")
                )
                Button(
                    onClick = { navigateTo(urlInput) },
                    modifier = Modifier.testTag("browser_go_btn")
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Go")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                IconButton(onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload")
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(
                    onClick = { extractDomText("Summarize this webpage clearly in bullet points.") },
                    label = { Text("Summarize") },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { extractDomText("Explain the key technical concepts on this page.") },
                    label = { Text("Explain") },
                    leadingIcon = { Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { inspectFormsOnPage() },
                    label = { Text("Inspect Forms") },
                    leadingIcon = { Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (isAnalyzingPage || aiPageSummary.isNotBlank()) {
            NeonGlassCard(borderColor = HudEmerald) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("AI Page Intelligence", style = MaterialTheme.typography.titleMedium, color = HudEmerald)
                    if (isAnalyzingPage) {
                        Spacer(modifier = Modifier.width(8.dp))
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                }
                if (aiPageSummary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(aiPageSummary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        NeonGlassCard {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url?.toString().orEmpty()
                                return !(target.startsWith("http://") || target.startsWith("https://"))
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) urlInput = url
                                currentTitle = view?.title?.takeIf { it.isNotBlank() } ?: "Web Page"
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }
                        loadUrl(urlInput)
                        webViewRef = this
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .clip(MaterialTheme.shapes.small)
            )
        }
    }

    pendingFormInspection?.let { info ->
        AlertDialog(
            onDismissRequest = { pendingFormInspection = null },
            title = { Text("Form Inspection & Safety Gate", color = HudAmber) },
            text = { Text(info) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingFormInspection = null
                        extractDomText("Help me prepare safe draft answers for the form fields visible on this page.")
                    }
                ) {
                    Text("Draft Form Help")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFormInspection = null }) {
                    Text("Close")
                }
            }
        )
    }
}
