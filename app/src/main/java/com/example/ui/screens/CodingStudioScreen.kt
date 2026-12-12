package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.coding.CodingStudioEngine
import com.example.coding.StudioLanguage
import com.example.data.local.CodingProjectEntity
import com.example.data.local.ProjectFileEntity
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisTheme

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodingStudioScreen(
    projects: List<CodingProjectEntity>,
    selectedProjectId: Long,
    projectFiles: List<ProjectFileEntity>,
    selectedFileId: Long,
    aiCodingResponse: String,
    isAiCodingBusy: Boolean,
    onSelectProject: (Long) -> Unit,
    onCreateProject: (name: String, desc: String) -> Unit,
    onSelectFile: (Long) -> Unit,
    onCreateFile: (fileName: String, language: StudioLanguage) -> Unit,
    onUpdateFileContent: (fileId: Long, newContent: String, saveHistory: Boolean) -> Unit,
    onUndoFile: (fileId: Long) -> Unit,
    onDeleteFile: (fileId: Long) -> Unit,
    onRunAiCodingTask: (taskLabel: String, code: String, language: StudioLanguage, prompt: String) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current

    val activeProject = projects.firstOrNull { it.id == selectedProjectId } ?: projects.firstOrNull()
    val activeFile = projectFiles.firstOrNull { it.id == selectedFileId } ?: projectFiles.firstOrNull()
    val activeLang = activeFile?.let { StudioLanguage.fromId(it.languageId) } ?: StudioLanguage.KOTLIN

    var codeBuffer by remember(activeFile?.id, activeFile?.content) {
        mutableStateOf(activeFile?.content ?: activeLang.starterCode)
    }
    var showSearchReplace by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var showHtmlPreview by remember { mutableStateOf(false) }
    var showSyntaxView by remember { mutableStateOf(false) }
    var aiCustomPrompt by remember { mutableStateOf("") }
    var exportNotice by remember { mutableStateOf<String?>(null) }

    var showNewProjectDialog by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("main") }
    var newFileLanguage by remember { mutableStateOf(StudioLanguage.KOTLIN) }

    val exportSingleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null && activeFile != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(codeBuffer.toByteArray(Charsets.UTF_8))
                }
                exportNotice = "Exported ${activeFile.fileName} successfully."
            }.onFailure {
                exportNotice = "Export failed: ${it.message}"
            }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null && projectFiles.isNotEmpty()) {
            runCatching {
                val zipBytes = CodingStudioEngine.createProjectZipBytes(
                    projectFiles.map { f ->
                        val content = if (f.id == activeFile?.id) codeBuffer else f.content
                        f.fileName to content
                    }
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(zipBytes)
                }
                exportNotice = "Exported ZIP archive (${projectFiles.size} files)."
            }.onFailure {
                exportNotice = "ZIP export failed: ${it.message}"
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Mobile Coding Studio", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "11 Languages • Syntax Highlight • ZIP Export • AI Assistant",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primaryNeon
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = { showNewProjectDialog = true },
                        modifier = Modifier.testTag("studio_new_project_btn")
                    ) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = "New project", tint = theme.primaryNeon)
                    }
                    IconButton(
                        onClick = { showNewFileDialog = true },
                        modifier = Modifier.testTag("studio_new_file_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "New file", tint = theme.primaryNeon)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                projects.forEach { proj ->
                    FilterChip(
                        selected = proj.id == activeProject?.id,
                        onClick = { onSelectProject(proj.id) },
                        label = { Text(proj.name) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                projectFiles.forEach { file ->
                    FilterChip(
                        selected = file.id == activeFile?.id,
                        onClick = { onSelectFile(file.id) },
                        label = { Text(file.fileName) },
                        trailingIcon = if (projectFiles.size > 1 && file.id == activeFile?.id) {
                            {
                                IconButton(
                                    onClick = { onDeleteFile(file.id) },
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete file", tint = HudCrimson)
                                }
                            }
                        } else null
                    )
                }
            }
        }

        // Toolbar & Editor
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${activeFile?.fileName ?: "No File"} (${activeLang.label})",
                    style = MaterialTheme.typography.titleMedium,
                    color = theme.primaryNeon
                )
                Row {
                    IconButton(onClick = {
                        activeFile?.let { onUpdateFileContent(it.id, codeBuffer, true) }
                        exportNotice = "Saved to Room database."
                    }) {
                        Icon(Icons.Default.Save, contentDescription = "Save file", tint = HudEmerald)
                    }
                    IconButton(onClick = { activeFile?.let { onUndoFile(it.id) } }) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo change")
                    }
                    IconButton(onClick = { showSearchReplace = !showSearchReplace }) {
                        Icon(Icons.Default.FindReplace, contentDescription = "Search and replace")
                    }
                }
            }

            if (showSearchReplace) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Find") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        label = { Text("Replace") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        if (searchQuery.isNotEmpty() && activeFile != null) {
                            val updated = codeBuffer.replace(searchQuery, replaceQuery)
                            codeBuffer = updated
                            onUpdateFileContent(activeFile.id, updated, true)
                        }
                    }
                ) {
                    Text("Replace All")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = !showSyntaxView && !showHtmlPreview,
                    onClick = { showSyntaxView = false; showHtmlPreview = false },
                    label = { Text("Edit") }
                )
                FilterChip(
                    selected = showSyntaxView,
                    onClick = { showSyntaxView = true; showHtmlPreview = false },
                    label = { Text("Syntax Highlight") }
                )
                FilterChip(
                    selected = showHtmlPreview,
                    onClick = { showHtmlPreview = true; showSyntaxView = false },
                    label = { Text("HTML/Web Preview") },
                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { activeFile?.let { exportSingleLauncher.launch(it.fileName) } },
                    label = { Text("Export File") },
                    leadingIcon = { Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = {
                        val zipName = "${activeProject?.name?.replace(" ", "_") ?: "jarvis_project"}.zip"
                        exportZipLauncher.launch(zipName)
                    },
                    label = { Text("Export ZIP") },
                    leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            when {
                showHtmlPreview -> {
                    val htmlDoc = remember(codeBuffer, activeLang) {
                        when (activeLang) {
                            StudioLanguage.HTML -> codeBuffer
                            StudioLanguage.CSS -> "<!DOCTYPE html><html><head><style>$codeBuffer</style></head><body><div class='neon-card'><h3>CSS Preview</h3></div></body></html>"
                            StudioLanguage.JAVASCRIPT -> "<!DOCTYPE html><html><body style='background:#08101e;color:#00e5ff;font-family:monospace;padding:16px;'><pre id='out'></pre><script>console.log=(...a)=>{document.getElementById('out').textContent+=a.join(' ')+'\\n';};try{$codeBuffer}catch(e){document.getElementById('out').textContent=e;}</script></body></html>"
                            else -> "<!DOCTYPE html><html><body style='background:#08101e;color:#d6e9ff;font-family:monospace;padding:16px;'><h4>${activeLang.label} Code Preview (Safe Read-Only View)</h4><pre>${codeBuffer.replace("<", "&lt;")}</pre></body></html>"
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = activeLang == StudioLanguage.HTML || activeLang == StudioLanguage.JAVASCRIPT
                            }
                        },
                        update = { wv -> wv.loadDataWithBaseURL(null, htmlDoc, "text/html", "UTF-8", null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .clip(MaterialTheme.shapes.small)
                    )
                }
                showSyntaxView -> {
                    val highlighted = remember(codeBuffer, activeLang, theme) {
                        CodingStudioEngine.highlightCode(
                            code = codeBuffer,
                            language = activeLang,
                            keywordColor = theme.primaryNeon,
                            stringColor = HudEmerald,
                            commentColor = theme.secondaryNeon.copy(alpha = 0.78f),
                            numberColor = HudAmber
                        )
                    }
                    Text(
                        text = highlighted,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    )
                }
                else -> {
                    OutlinedTextField(
                        value = codeBuffer,
                        onValueChange = { codeBuffer = it },
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        ),
                        minLines = 10,
                        maxLines = 22,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_code_editor")
                    )
                }
            }

            exportNotice?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = HudEmerald)
            }
        }

        // AI Coding Companion
        NeonGlassCard {
            Text("AI Engineering Companion", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = aiCustomPrompt,
                onValueChange = { aiCustomPrompt = it },
                label = { Text("Describe code to generate, debug, or refactor") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_ai_prompt"),
                maxLines = 3
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onRunAiCodingTask(
                            "Generate",
                            codeBuffer,
                            activeLang,
                            aiCustomPrompt.ifBlank { "Generate a clean ${activeLang.label} module with clear structure." }
                        )
                    },
                    enabled = !isAiCodingBusy
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate")
                }
                OutlinedButton(
                    onClick = { onRunAiCodingTask("Debug & Fix", codeBuffer, activeLang, "Find bugs and return corrected code.") },
                    enabled = !isAiCodingBusy
                ) {
                    Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Debug")
                }
                Button(
                    onClick = {
                        onRunAiCodingTask(
                            "Auto-Fix & Apply",
                            codeBuffer,
                            activeLang,
                            "Fix all syntax, logic, or runtime errors and return ONLY the complete corrected ${activeLang.label} code inside one code block."
                        )
                    },
                    enabled = !isAiCodingBusy,
                    modifier = Modifier.testTag("studio_autofix_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Auto-Fix & Apply")
                }
                OutlinedButton(
                    onClick = { onRunAiCodingTask("Explain", codeBuffer, activeLang, "Explain how this code works line by line.") },
                    enabled = !isAiCodingBusy
                ) {
                    Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Explain")
                }
                OutlinedButton(
                    onClick = { onRunAiCodingTask("Refactor + Docs", codeBuffer, activeLang, "Refactor for clarity and add concise documentation comments.") },
                    enabled = !isAiCodingBusy
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Refactor & Docs")
                }
            }

            if (isAiCodingBusy) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("JARVIS is analyzing ${activeLang.label} code...", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (aiCodingResponse.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(aiCodingResponse, style = MaterialTheme.typography.bodyMedium)
                if (!isAiCodingBusy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("JARVIS Code", aiCodingResponse))
                                exportNotice = "Copied AI coding output to clipboard."
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Output")
                        }
                        Button(
                            onClick = {
                                val m = Regex("```[a-zA-Z0-9_+-]*\\n([\\s\\S]*?)```").find(aiCodingResponse)
                                val extracted = m?.groupValues?.getOrNull(1)?.trim() ?: aiCodingResponse.trim()
                                if (extracted.isNotBlank()) {
                                    codeBuffer = extracted
                                    activeFile?.let { onUpdateFileContent(it.id, extracted, true) }
                                    exportNotice = "Applied AI code directly to editor."
                                }
                            }
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Apply to Editor")
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showNewProjectDialog) {
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text("New Coding Project") },
            text = {
                OutlinedTextField(
                    value = newProjectName,
                    onValueChange = { newProjectName = it },
                    label = { Text("Project Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newProjectName.isNotBlank()) {
                        onCreateProject(newProjectName.trim(), "JARVIS Studio Workspace")
                        newProjectName = ""
                        showNewProjectDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create Studio File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newFileName,
                        onValueChange = { newFileName = it },
                        label = { Text("Base File Name") },
                        singleLine = true
                    )
                    Text("Language (11 Supported):", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = newFileLanguage == lang,
                                onClick = { newFileLanguage = lang },
                                label = { Text(lang.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val base = newFileName.trim().ifBlank { "module" }
                    val finalName = if (base.contains(".")) base else "$base.${newFileLanguage.extension}"
                    onCreateFile(finalName, newFileLanguage)
                    showNewFileDialog = false
                }) { Text("Add File") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }
}
