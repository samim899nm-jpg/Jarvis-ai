package com.example.ui.screens

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.coding.CodingStudioController
import com.example.coding.StudioLanguage
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun CodingWorkspaceScreen(
    codingController: CodingStudioController,
    aiResponse: String,
    isAiBusy: Boolean,
    files: List<com.example.data.local.ProjectFileEntity>,
    selectedFileId: Long,
    onRunAiTask: (taskLabel: String, code: String, lang: StudioLanguage, prompt: String) -> Unit,
    onShareCode: (String) -> Unit,
    onBack: () -> Unit,
    hasConfiguredApiKey: Boolean = true,
    onOpenModelManager: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    val clipboard = LocalClipboardManager.current
    val activeFile = files.firstOrNull { it.id == selectedFileId } ?: files.firstOrNull()
    val lang = remember(activeFile?.languageId) {
        StudioLanguage.fromId(activeFile?.languageId ?: "kotlin")
    }

    var editorText by remember(activeFile?.id, activeFile?.content) {
        mutableStateOf(activeFile?.content.orEmpty())
    }
    var customInstruction by remember { mutableStateOf("") }
    var showHtmlPreview by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("helper.kt") }
    var newFileLang by remember { mutableStateOf(StudioLanguage.KOTLIN) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                    Column {
                        Text("Code Workspace", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                        Text(
                            text = "${activeFile?.fileName ?: "No file"} • ${lang.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }
                Row {
                    IconButton(onClick = { showNewFileDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "New File", tint = palette.accent)
                    }
                    if (activeFile != null) {
                        IconButton(onClick = { codingController.undoFile(activeFile.id) }) {
                            Icon(Icons.Rounded.Undo, contentDescription = "Undo", tint = palette.textPrimary)
                        }
                        IconButton(onClick = { clipboard.setText(AnnotatedString(editorText)) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Code", tint = palette.textPrimary)
                        }
                        IconButton(onClick = { onShareCode(editorText) }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share Code", tint = palette.textPrimary)
                        }
                    }
                }
            }

            if (!hasConfiguredApiKey || aiResponse.startsWith("Coding AI Error:")) {
                V3SurfaceCard(accentBorder = true, onClick = onOpenModelManager, contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!hasConfiguredApiKey) "Add an API key for AI coding & auto-fix"
                            else "Coding AI connection issue — check API key or model",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("API Key", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                    }
                }
            }

            // File tabs
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                files.forEach { file ->
                    FilterChip(
                        selected = file.id == activeFile?.id,
                        onClick = { codingController.selectFile(file.id) },
                        label = { Text(file.fileName) }
                    )
                }
            }

            // Code Editor
            OutlinedTextField(
                value = editorText,
                onValueChange = {
                    editorText = it
                    activeFile?.let { f -> codingController.updateFileContent(f.id, it, saveHistory = false) }
                },
                modifier = Modifier.fillMaxWidth().height(250.dp),
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    color = palette.textPrimary
                ),
                shape = RoundedCornerShape(16.dp)
            )

            // AI Coding Actions
            OutlinedTextField(
                value = customInstruction,
                onValueChange = { customInstruction = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Describe bug to fix or feature to generate...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onRunAiTask(
                            "Auto-Fix & Apply",
                            editorText,
                            lang,
                            customInstruction.ifBlank { "Find and fix any errors, edge cases, or warnings cleanly." }
                        )
                    },
                    enabled = !isAiBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Auto-Fix & Apply")
                }
                OutlinedButton(
                    onClick = {
                        onRunAiTask(
                            "Debug & Explain",
                            editorText,
                            lang,
                            customInstruction.ifBlank { "Explain what this code does and highlight potential bugs." }
                        )
                    },
                    enabled = !isAiBusy
                ) {
                    Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Explain & Debug")
                }
                if (lang == StudioLanguage.HTML || lang == StudioLanguage.CSS || lang == StudioLanguage.JAVASCRIPT) {
                    OutlinedButton(onClick = { showHtmlPreview = !showHtmlPreview }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (showHtmlPreview) "Hide Preview" else "Live Preview")
                    }
                }
            }

            if (showHtmlPreview) {
                V3SurfaceCard(contentPadding = PaddingValues(8.dp)) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                loadDataWithBaseURL(null, editorText, "text/html", "utf-8", null)
                            }
                        },
                        update = { wv ->
                            wv.loadDataWithBaseURL(null, editorText, "text/html", "utf-8", null)
                        },
                        modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp))
                    )
                }
            }

            if (aiResponse.isNotBlank() || isAiBusy) {
                V3SurfaceCard(elevated = true) {
                    Text(
                        text = if (isAiBusy) "Analyzing code..." else "AI Output",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = aiResponse.ifBlank { "Working..." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                }
            }
        }
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newFileName,
                        onValueChange = { newFileName = it },
                        label = { Text("File name") },
                        singleLine = true
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioLanguage.entries.forEach { l ->
                            FilterChip(
                                selected = newFileLang == l,
                                onClick = { newFileLang = l },
                                label = { Text(l.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newFileName.trim().ifBlank { "Main.${newFileLang.extension}" }
                    codingController.createFile(clean, newFileLang)
                    showNewFileDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }
}
