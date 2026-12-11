package com.damar.aichat

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext

@Composable
fun MessageItem(
    msg: Msg,
    providerName: String,
    isStreamingLast: Boolean,
    showRegen: Boolean,
    onRegen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    when (msg.role) {
        "user" -> {
            Row(Modifier.fillMaxWidth().then(modifier), horizontalArrangement = Arrangement.End) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                    modifier = Modifier.widthIn(max = 320.dp)
                ) {
                    SelectionContainer {
                        Text(
                            msg.content, fontSize = 16.sp, lineHeight = 23.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)
                        )
                    }
                }
            }
        }
        "error" -> {
            Row(Modifier.fillMaxWidth().then(modifier)) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Terjadi masalah",
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            msg.content, fontSize = 14.sp, lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
        else -> {
            Column(Modifier.fillMaxWidth().then(modifier)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box36 {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        providerName, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (msg.content.isBlank()) {
                    TypingDots()
                } else {
                    MiniMarkdown(msg.content)
                    if (isStreamingLast) {
                        Spacer(Modifier.height(10.dp))
                        TypingDots()
                    }
                }
                if (msg.content.isNotBlank() && !isStreamingLast) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 2.dp)) {
                        ActionText("Salin") {
                            clipboard.setText(AnnotatedString(msg.content))
                            Toast.makeText(context, "Jawaban disalin", Toast.LENGTH_SHORT).show()
                        }
                        if (showRegen) {
                            ActionText("Ulangi") { onRegen() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Box36(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(32.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun ActionText(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

private data class MdSeg(val isCode: Boolean, val text: String, val lang: String)

@Composable
fun MiniMarkdown(text: String) {
    val fence = "`".repeat(3)
    val segs = mutableListOf<MdSeg>()
    var textBuf = mutableListOf<String>()
    var inCode = false
    var codeLang = ""
    var codeBuf = mutableListOf<String>()
    for (line in text.split("\n")) {
        val trimmed = line.trim()
        if (trimmed.startsWith(fence)) {
            if (inCode) {
                segs.add(MdSeg(true, codeBuf.joinToString("\n"), codeLang))
                codeBuf = mutableListOf()
                codeLang = ""
                inCode = false
            } else {
                if (textBuf.isNotEmpty()) {
                    segs.add(MdSeg(false, textBuf.joinToString("\n"), ""))
                    textBuf = mutableListOf()
                }
                codeLang = trimmed.substring(fence.length).trim().split(" ").firstOrNull() ?: ""
                inCode = true
            }
        } else if (inCode) {
            codeBuf.add(line)
        } else {
            textBuf.add(line)
        }
    }
    if (inCode) segs.add(MdSeg(true, codeBuf.joinToString("\n"), codeLang))
    else if (textBuf.isNotEmpty()) segs.add(MdSeg(false, textBuf.joinToString("\n"), ""))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (seg in segs) {
            if (seg.isCode) CodeBlock(seg.text, seg.lang) else TextBlock(seg.text)
        }
    }
}

@Composable
fun TextBlock(segment: String) {
    val blocks = parseBlocks(segment)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in blocks) {
            when (b) {
                is MdBlock.Heading -> Text(
                    b.text, fontSize = if (b.level == 1) 20.sp else 18.sp,
                    fontWeight = FontWeight.Bold, lineHeight = 26.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )
                is MdBlock.Bullet -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text("•", fontSize = 16.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(9.dp))
                    SelectionContainer {
                        Text(inlineAnnotated(b.text, MaterialTheme.colorScheme.surfaceVariant), fontSize = 16.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                is MdBlock.Numbered -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(b.marker, fontSize = 15.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(9.dp))
                    SelectionContainer {
                        Text(inlineAnnotated(b.text, MaterialTheme.colorScheme.surfaceVariant), fontSize = 16.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                is MdBlock.Quote -> Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.width(3.dp).height(b.text.lines().size.coerceAtLeast(1).times(20).dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.width(11.dp))
                    Text(inlineAnnotated(b.text, MaterialTheme.colorScheme.surfaceVariant), fontSize = 15.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is MdBlock.Paragraph -> SelectionContainer {
                    Text(inlineAnnotated(b.text, MaterialTheme.colorScheme.surfaceVariant), fontSize = 16.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                MdBlock.Spacer -> Spacer(Modifier.height(4.dp))
            }
        }
    }
}

private sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Bullet(val text: String) : MdBlock()
    data class Numbered(val marker: String, val text: String) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    object Spacer : MdBlock()
}

private fun parseBlocks(segment: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    var prevBlank = true
    for (raw in segment.split("\n")) {
        val line = raw.trimEnd()
        if (line.isBlank()) {
            if (!prevBlank) out.add(MdBlock.Spacer)
            prevBlank = true
            continue
        }
        prevBlank = false
        val t = line.trimStart()
        when {
            t.startsWith("#") -> {
                val level = t.takeWhile { it == '#' }.length.coerceIn(1, 4)
                out.add(MdBlock.Heading(level, t.drop(level).trim()))
            }
            t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ") -> out.add(MdBlock.Bullet(t.substring(2)))
            t.startsWith("> ") -> out.add(MdBlock.Quote(t.substring(2)))
            else -> {
                val digits = t.takeWhile { it.isDigit() }
                val isNumbered = digits.isNotEmpty() && digits.length <= 3 &&
                    t.length > digits.length + 1 && t[digits.length] == '.' &&
                    t[digits.length + 1] == ' '
                if (isNumbered) {
                    out.add(MdBlock.Numbered(digits + ".", t.substring(digits.length + 1).trimStart()))
                } else {
                    out.add(MdBlock.Paragraph(t))
                }
            }
        }
    }
    return out
}

fun inlineAnnotated(line: String, codeBg: Color = Color.Transparent): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < line.length) {
            if (line[i] == '`') {
                val end = line.indexOf('`', i + 1)
                if (end > i + 1) {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 14.5.sp, background = codeBg))
                    append(line.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            if (line.startsWith("~~", i)) {
                val end = line.indexOf("~~", i + 2)
                if (end > i + 1) {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(line.substring(i + 2, end))
                    pop()
                    i = end + 2
                    continue
                }
            }
            if (line.startsWith("***", i)) {
                val end = line.indexOf("***", i + 3)
                if (end > i + 2) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                    append(line.substring(i + 3, end))
                    pop()
                    i = end + 3
                    continue
                }
            }
            if (line.startsWith("**", i)) {
                val end = line.indexOf("**", i + 2)
                if (end > i + 1) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(inlineItalic(line.substring(i + 2, end), codeBg))
                    pop()
                    i = end + 2
                    continue
                }
            }
            val single = line[i]
            if (single == '*' || single == '_') {
                val end = line.indexOf(single, i + 1)
                val blocked = end < 0 || end == i + 1 || (end + 1 < line.length && line[end + 1] == ' ')
                if (!blocked) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(line.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            append(single.toString())
            i++
        }
    }
}

/** Gaya miring di dalam isi yang sudah tebal, mis. **kata *miring* lagi**. */
private fun inlineItalic(inner: String, codeBg: Color): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        while (i < inner.length) {
            val c = inner[i]
            if (c == '*' || c == '_') {
                val end = inner.indexOf(c, i + 1)
                if (end > i + 1) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(inner.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            if (c == '`') {
                val end = inner.indexOf('`', i + 1)
                if (end > i + 1) {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 14.5.sp, background = codeBg))
                    append(inner.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            append(c.toString())
            i++
        }
    }
@Composable
fun CodeBlock(code: String, lang: String) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(AiCodeBg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                lang.ifBlank { "kode" }, color = AiCodeMuted, fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(code))
                Toast.makeText(context, "Kode disalin", Toast.LENGTH_SHORT).show()
            }) { Text("Salin", color = Color(0xFFA9B8FF), fontSize = 12.5.sp, fontWeight = FontWeight.Medium) }
        }
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            Text(
                code, color = AiCodeInk, fontSize = 13.5.sp, lineHeight = 21.sp,
                fontFamily = FontFamily.Monospace,
                softWrap = false,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
            )
        }
    }
}
