package com.antigravity.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.mobile.ui.theme.AccentBlue
import com.antigravity.mobile.ui.theme.AccentTeal
import com.antigravity.mobile.ui.theme.BgCodeBlock
import com.antigravity.mobile.ui.theme.BgElevated
import com.antigravity.mobile.ui.theme.BorderSubtle
import com.antigravity.mobile.ui.theme.TextPrimary
import com.antigravity.mobile.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private sealed interface MessageSegment {
    data class Heading(val level: Int, val text: String) : MessageSegment
    data class Quote(val text: String) : MessageSegment
    data class Prose(val text: String) : MessageSegment
    data class CodeBlock(val language: String, val code: String) : MessageSegment
}

@Composable
fun MarkdownMessage(
    text: String,
    modifier: Modifier = Modifier
) {
    val segments = remember(text) { parseMarkdownSegments(text) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        segments.forEach { segment ->
            when (segment) {
                is MessageSegment.Heading -> {
                    val fontSize = when (segment.level) {
                        1 -> 18.sp
                        2 -> 16.sp
                        else -> 15.sp
                    }
                    SelectionContainer {
                        Text(
                            text = formatInlineMarkdown(segment.text),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold,
                                color = AccentBlue
                            )
                        )
                    }
                }

                is MessageSegment.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(BgElevated.copy(alpha = 0.6f))
                            .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = formatInlineMarkdown(segment.text),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = TextSecondary,
                                    fontStyle = FontStyle.Italic,
                                    lineHeight = 19.sp
                                )
                            )
                        }
                    }
                }

                is MessageSegment.Prose -> {
                    SelectionContainer {
                        Text(
                            text = formatInlineMarkdown(segment.text),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = TextPrimary,
                                lineHeight = 21.sp
                            )
                        )
                    }
                }

                is MessageSegment.CodeBlock -> {
                    CodeBlockCard(
                        language = segment.language,
                        code = segment.code
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String
) {
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var copied by remember { mutableStateOf(false) }
    val allLines = remember(code) { code.lines() }
    val isLongBlock = allLines.size > 24
    var expanded by remember(code) { mutableStateOf(!isLongBlock) }

    val displayedCode = remember(code, expanded) {
        if (expanded || !isLongBlock) {
            code
        } else {
            allLines.take(18).joinToString("\n")
        }
    }

    val lineNumbers = remember(displayedCode) {
        val count = displayedCode.lines().size
        (1..count).joinToString("\n") { it.toString() }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(BgCodeBlock)
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgElevated)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${language.ifBlank { "código" }} • ${allLines.size} lín.",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = AccentBlue,
                    fontFamily = FontFamily.Monospace
                )
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isLongBlock) {
                    Text(
                        text = if (expanded) "Contraer" else "Ver todo",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copiar código",
                        tint = if (copied) AccentTeal else TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (copied) "Copiado" else "Copiar",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copied) AccentTeal else TextSecondary
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Text(
                text = lineNumbers,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    color = TextSecondary.copy(alpha = 0.6f),
                    lineHeight = 18.sp
                ),
                modifier = Modifier.padding(end = 10.dp)
            )
            SelectionContainer(modifier = Modifier.weight(1f)) {
                val highlighted = remember(displayedCode) { SyntaxHighlighter.highlight(displayedCode) }
                Text(
                    text = highlighted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = TextPrimary,
                        lineHeight = 18.sp
                    )
                )
            }
        }
    }
}

private fun parseMarkdownSegments(input: String): List<MessageSegment> {
    val lines = input.lines()
    val result = mutableListOf<MessageSegment>()
    val proseBuffer = StringBuilder()
    val codeBuffer = StringBuilder()
    var inCodeBlock = false
    var codeLang = ""

    fun flushProse() {
        val text = proseBuffer.toString().trim()
        if (text.isNotEmpty()) {
            result.add(MessageSegment.Prose(text))
        }
        proseBuffer.clear()
    }

    for (line in lines) {
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("```") -> {
                if (!inCodeBlock) {
                    flushProse()
                    inCodeBlock = true
                    codeLang = trimmed.removePrefix("```").trim()
                    codeBuffer.clear()
                } else {
                    result.add(
                        MessageSegment.CodeBlock(
                            language = codeLang,
                            code = codeBuffer.toString().trimEnd()
                        )
                    )
                    inCodeBlock = false
                    codeLang = ""
                    codeBuffer.clear()
                }
            }

            inCodeBlock -> {
                if (codeBuffer.isNotEmpty()) codeBuffer.append('\n')
                codeBuffer.append(line)
            }

            trimmed.startsWith("### ") -> {
                flushProse()
                result.add(MessageSegment.Heading(3, trimmed.removePrefix("### ").trim()))
            }

            trimmed.startsWith("## ") -> {
                flushProse()
                result.add(MessageSegment.Heading(2, trimmed.removePrefix("## ").trim()))
            }

            trimmed.startsWith("# ") -> {
                flushProse()
                result.add(MessageSegment.Heading(1, trimmed.removePrefix("# ").trim()))
            }

            trimmed.startsWith("> ") -> {
                flushProse()
                result.add(MessageSegment.Quote(trimmed.removePrefix("> ").trim()))
            }

            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                if (proseBuffer.isNotEmpty()) proseBuffer.append('\n')
                proseBuffer.append("• ").append(trimmed.drop(2))
            }

            else -> {
                if (proseBuffer.isNotEmpty()) proseBuffer.append('\n')
                proseBuffer.append(line)
            }
        }
    }

    if (inCodeBlock) {
        result.add(
            MessageSegment.CodeBlock(
                language = codeLang,
                code = codeBuffer.toString().trimEnd()
            )
        )
    } else {
        flushProse()
    }

    return if (result.isEmpty()) listOf(MessageSegment.Prose(input)) else result
}

private fun formatInlineMarkdown(text: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end != -1) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = TextPrimary)) {
                            append(text.substring(i + 2, end))
                        }
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }

                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end != -1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = BgElevated,
                                color = AccentBlue
                            )
                        ) {
                            append(" ${text.substring(i + 1, end)} ")
                        }
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }

                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }
}
