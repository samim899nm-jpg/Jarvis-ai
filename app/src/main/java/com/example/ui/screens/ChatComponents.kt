package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.coding.CodingStudioEngine
import com.example.coding.StudioLanguage
import com.example.data.local.ConversationMessageEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisPalette

sealed interface MarkdownSegment {
    data class TextBlock(val text: String) : MarkdownSegment
    data class CodeBlock(val language: String, val code: String) : MarkdownSegment
}

fun splitMarkdownSegments(raw: String): List<MarkdownSegment> {
    val result = mutableListOf<MarkdownSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n?([\\s\\S]*?)```")
    var cursor = 0
    for (m in regex.findAll(raw)) {
        if (m.range.first > cursor) {
            val txt = raw.substring(cursor, m.range.first).trim()
            if (txt.isNotEmpty()) result.add(MarkdownSegment.TextBlock(txt))
        }
        val lang = m.groupValues[1].trim().ifBlank { "code" }
        val code = m.groupValues[2].trimEnd()
        result.add(MarkdownSegment.CodeBlock(lang, code))
        cursor = m.range.last + 1
    }
    if (cursor < raw.length) {
        val tail = raw.substring(cursor).trim()
        if (tail.isNotEmpty()) result.add(MarkdownSegment.TextBlock(tail))
    }
    if (result.isEmpty() && raw.isNotBlank()) {
        result.add(MarkdownSegment.TextBlock(raw))
    }
    return result
}

@Composable
fun ChatMessageCard(
    msg: ConversationMessageEntity,
    compactMode: Boolean,
    isLastAssistant: Boolean,
    onSpeak: (String) -> Unit,
    onShare: (String) -> Unit,
    onEditUser: (ConversationMessageEntity) -> Unit,
    onDelete: (ConversationMessageEntity) -> Unit,
    onRegenerate: () -> Unit,
    onRetry: () -> Unit = onRegenerate,
    onPreviewHtml: (String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    val clipboard = LocalClipboardManager.current
    val isUser = msg.role == "user"
    val padV = if (compactMode) 10.dp else 14.dp

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.96f),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 18.dp
            ),
            color = when {
                msg.isError -> palette.danger.copy(alpha = 0.12f)
                isUser -> palette.userBubble
                else -> palette.assistantBubble
            },
            border = BorderStroke(
                1.dp,
                when {
                    msg.isError -> palette.danger.copy(alpha = 0.45f)
                    isUser -> palette.accent.copy(alpha = 0.3f)
                    else -> palette.border
                }
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = padV)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "You" else msg.modelName.ifBlank { "JARVIS" },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (msg.isError) palette.danger else if (isUser) palette.accentSoft else palette.accent
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (msg.attachmentLabel.isNotBlank()) {
                            Text(
                                text = msg.attachmentLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accentCyan
                            )
                        }
                        if (msg.timestamp > 0L) {
                            Text(
                                text = formatMsgTime(msg.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))

                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val segments = remember(msg.content) { splitMarkdownSegments(msg.content) }
                        segments.forEach { seg ->
                            when (seg) {
                                is MarkdownSegment.TextBlock -> {
                                    val formattedText = remember(seg.text, palette.accentCyan) {
                                        formatInlineMarkdown(seg.text, palette.accentCyan)
                                    }
                                    Text(
                                        text = formattedText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = palette.textPrimary
                                    )
                                }
                                is MarkdownSegment.CodeBlock -> {
                                    CodeBlockCard(
                                        language = seg.language,
                                        code = seg.code,
                                        onCopy = { clipboard.setText(AnnotatedString(seg.code)) },
                                        onPreviewHtml = onPreviewHtml
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (msg.isError && !isUser) {
                        TextButton(
                            onClick = onRetry,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = palette.danger, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry", color = palette.danger, style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(msg.content)) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                    }
                    if (!isUser) {
                        IconButton(onClick = { onSpeak(msg.content) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = "Read aloud", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onShare(msg.content) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                        }
                        if (isLastAssistant && !msg.isError) {
                            IconButton(onClick = onRegenerate, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate", tint = palette.accent, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else {
                        IconButton(onClick = { onEditUser(msg) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit message", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(onClick = { onDelete(msg) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete message", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    onCopy: () -> Unit,
    onPreviewHtml: (String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    val langEnum = remember(language) { StudioLanguage.fromId(language) }
    val highlighted = remember(code, langEnum) {
        CodingStudioEngine.highlightCode(
            code = code,
            language = langEnum,
            keywordColor = Color(0xFF34D399),
            stringColor = Color(0xFF38BDF8),
            commentColor = Color(0xFF64748B),
            numberColor = Color(0xFFFBBF24)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (palette.isDark) Color(0xFF0A0D10) else Color(0xFF1E293B))
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF131920))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Code, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                Text(
                    text = language.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (language.equals("html", true)) {
                    TextButton(onClick = { onPreviewHtml(code) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, tint = palette.accentCyan, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Preview", color = palette.accentCyan, fontSize = 11.sp)
                    }
                }
                TextButton(
                    onClick = onCopy,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("code_copy_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy code", tint = Color(0xFFE2E8F0), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy", color = Color(0xFFE2E8F0), fontSize = 11.sp)
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Text(
                text = highlighted,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = Color(0xFFE2E8F0)
            )
        }
    }
}

private fun formatInlineMarkdown(raw: String, codeBgTint: Color): AnnotatedString = buildAnnotatedString {
    val lines = raw.lines()
    lines.forEachIndexed { idx, line ->
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("### ") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp)) {
                    appendStyledSpan(trimmed.removePrefix("### "), codeBgTint)
                }
            }
            trimmed.startsWith("## ") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp)) {
                    appendStyledSpan(trimmed.removePrefix("## "), codeBgTint)
                }
            }
            trimmed.startsWith("# ") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp)) {
                    appendStyledSpan(trimmed.removePrefix("# "), codeBgTint)
                }
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                append("  • ")
                appendStyledSpan(trimmed.drop(2), codeBgTint)
            }
            else -> appendStyledSpan(line, codeBgTint)
        }
        if (idx < lines.lastIndex) append("\n")
    }
}

private fun AnnotatedString.Builder.appendStyledSpan(text: String, codeColor: Color) {
    val tokenRegex = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`|\\*[^*]+\\*)")
    var cursor = 0
    for (m in tokenRegex.findAll(text)) {
        if (m.range.first > cursor) append(text.substring(cursor, m.range.first))
        val tok = m.value
        when {
            tok.startsWith("**") && tok.endsWith("**") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(tok.drop(2).dropLast(2)) }
            }
            tok.startsWith("`") && tok.endsWith("`") -> {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = codeColor)) {
                    append(tok.drop(1).dropLast(1))
                }
            }
            tok.startsWith("*") && tok.endsWith("*") -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(tok.drop(1).dropLast(1)) }
            }
            else -> append(tok)
        }
        cursor = m.range.last + 1
    }
    if (cursor < text.length) append(text.substring(cursor))
}

private fun formatMsgTime(ts: Long): String =
    SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(ts))

