package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette

private data class LoadedFilePreview(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeLabel: String,
    val isPdf: Boolean,
    val pdfPageCount: Int,
    val previewBitmap: Bitmap?,
    val extractedText: String
)

@Composable
fun FilesDocumentsScreen(
    onAnalyzeInChat: (prompt: String, bitmap: Bitmap?, label: String, extractedText: String) -> Unit,
    onShareText: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current

    var loadedFile by remember { mutableStateOf<LoadedFilePreview?>(null) }
    var currentPdfPage by remember { mutableIntStateOf(0) }
    var statusError by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                @Suppress("DEPRECATION")
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                    }
                } else {
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                val (name, size) = queryUriMetadata(context, uri)
                loadedFile = LoadedFilePreview(
                    uri = uri,
                    displayName = name,
                    mimeType = context.contentResolver.getType(uri) ?: "image/*",
                    sizeLabel = size,
                    isPdf = false,
                    pdfPageCount = 0,
                    previewBitmap = bmp,
                    extractedText = ""
                )
                statusError = null
            }.onFailure {
                statusError = "Unable to decode selected image: ${it.localizedMessage}"
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            currentPdfPage = 0
            val (name, size) = queryUriMetadata(context, uri)
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val isPdf = mime.equals("application/pdf", ignoreCase = true) || name.endsWith(".pdf", ignoreCase = true)
            if (isPdf) {
                val (bmp, totalPages, err) = renderPdfPageBitmap(context, uri, 0)
                if (bmp != null) {
                    loadedFile = LoadedFilePreview(
                        uri = uri,
                        displayName = name,
                        mimeType = mime,
                        sizeLabel = size,
                        isPdf = true,
                        pdfPageCount = totalPages,
                        previewBitmap = bmp,
                        extractedText = "PDF document: $name ($totalPages pages, $size). Visual page #1 attached for analysis."
                    )
                    statusError = null
                } else {
                    statusError = err ?: "Unable to render PDF document."
                }
            } else {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                        it.readText().take(24_000)
                    }.orEmpty()
                }.getOrDefault("")
                loadedFile = LoadedFilePreview(
                    uri = uri,
                    displayName = name,
                    mimeType = mime,
                    sizeLabel = size,
                    isPdf = false,
                    pdfPageCount = 0,
                    previewBitmap = null,
                    extractedText = text.ifBlank { "Binary file selected ($mime, $size)." }
                )
                statusError = null
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HoloTopBar(
                title = "Files & Documents",
                subtitle = "Zero-Permission Photo Picker & SAF PDF / Document Reader",
                onBack = onBack
            )

            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                elevated = true,
                accentBorder = true
            ) {
                Text("Select Media or Document", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Uses Android Photo Picker & Storage Access Framework — zero broad storage permissions required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            documentPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/*",
                                    "application/json",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("files_pick_doc_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Pick PDF / File")
                    }
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("files_pick_image_btn")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photo")
                    }
                }
            }

            if (!statusError.isNullOrBlank()) {
                V3SurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(statusError.orEmpty(), color = palette.danger, style = MaterialTheme.typography.bodySmall)
                }
            }

            loadedFile?.let { file ->
                V3SurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    elevated = true,
                    accentBorder = true
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (file.isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = palette.accentCyan
                            )
                            Column {
                                Text(file.displayName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("${file.mimeType} • ${file.sizeLabel}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                        if (file.isPdf) {
                            V3StatusPill(label = "Page ${currentPdfPage + 1}/${file.pdfPageCount}", color = palette.accent)
                        }
                    }

                    file.previewBitmap?.let { bmp ->
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .padding(6.dp)
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Document or image preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                            )
                        }

                        if (file.isPdf && file.pdfPageCount > 1) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        val prev = (currentPdfPage - 1).coerceAtLeast(0)
                                        val (newBmp, pages, _) = renderPdfPageBitmap(context, file.uri, prev)
                                        if (newBmp != null) {
                                            currentPdfPage = prev
                                            loadedFile = file.copy(
                                                pdfPageCount = pages,
                                                previewBitmap = newBmp,
                                                extractedText = "PDF document: ${file.displayName} ($pages pages, ${file.sizeLabel}). Viewing page #${prev + 1}."
                                            )
                                        }
                                    },
                                    enabled = currentPdfPage > 0
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous page")
                                }
                                Text("Page ${currentPdfPage + 1} of ${file.pdfPageCount}", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                IconButton(
                                    onClick = {
                                        val next = (currentPdfPage + 1).coerceAtMost(file.pdfPageCount - 1)
                                        val (newBmp, pages, _) = renderPdfPageBitmap(context, file.uri, next)
                                        if (newBmp != null) {
                                            currentPdfPage = next
                                            loadedFile = file.copy(
                                                pdfPageCount = pages,
                                                previewBitmap = newBmp,
                                                extractedText = "PDF document: ${file.displayName} ($pages pages, ${file.sizeLabel}). Viewing page #${next + 1}."
                                            )
                                        }
                                    },
                                    enabled = currentPdfPage < file.pdfPageCount - 1
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next page")
                                }
                            }
                        }
                    }

                    if (file.extractedText.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceSubtle)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = file.extractedText.take(2000),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val prompt = if (file.isPdf) {
                                    "Analyze this PDF page (${file.displayName}, page ${currentPdfPage + 1}) and summarize its key information."
                                } else {
                                    "Analyze and summarize ${file.displayName}."
                                }
                                onAnalyzeInChat(prompt, file.previewBitmap, file.displayName, file.extractedText)
                            },
                            modifier = Modifier.weight(1f).testTag("files_analyze_chat_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Analyze in Chat")
                        }
                        if (file.extractedText.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onShareText(file.extractedText) },
                                modifier = Modifier.testTag("files_share_btn")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share extracted content")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun queryUriMetadata(context: Context, uri: Uri): Pair<String, String> {
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "document"
    var sizeBytes = -1L
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0) name = c.getString(nIdx) ?: name
                    if (sIdx >= 0) sizeBytes = c.getLong(sIdx)
                }
            }
    }
    val sizeLabel = when {
        sizeBytes <= 0L -> "Unknown size"
        sizeBytes < 1024L -> "${sizeBytes} B"
        sizeBytes < 1024L * 1024L -> "${sizeBytes / 1024L} KB"
        else -> "${"%.1f".format(sizeBytes / (1024.0 * 1024.0))} MB"
    }
    return name to sizeLabel
}

private fun renderPdfPageBitmap(context: Context, uri: Uri, pageIndex: Int): Triple<Bitmap?, Int, String?> {
    return runCatching {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return Triple(null, 0, "Could not open PDF file descriptor.")
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                val count = renderer.pageCount
                if (count <= 0) return Triple(null, 0, "PDF has 0 pages.")
                val safeIndex = pageIndex.coerceIn(0, count - 1)
                renderer.openPage(safeIndex).use { page ->
                    val scale = 2
                    val w = (page.width * scale).coerceIn(320, 1800)
                    val h = (page.height * scale).coerceIn(320, 2400)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    Triple(bmp, count, null)
                }
            }
        }
    }.getOrElse { err ->
        Triple(null, 0, "PDF render failed: ${err.localizedMessage ?: "Unsupported PDF"}")
    }
}
