package com.damar.aichat

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MessageItem(
    msg: Msg,
    state: ChatState,
    isStreamingLast: Boolean,
    showRegen: Boolean,
    onRegen: () -> Unit,
    onEdit: () -> Unit = {},
    onRevert: () -> Unit = {},
    onRegenerateAt: () -> Unit = {},
    onOpenArtifact: (Piece, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = ai()
    val providerName = state.providerName(msg.providerId.ifBlank { state.providerId })
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    when (msg.role) {
        "user" -> {
            val shown = if (msg.atts.isEmpty()) msg.content else msg.content.split("\n")
                .filterNot { it.trim().startsWith("\uD83D\uDCCE") }.joinToString("\n").trim()
            var menu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().then(modifier), horizontalArrangement = Arrangement.End) {
                Box {
                Surface(
                    color = p.bubble,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp),
                    modifier = Modifier.widthIn(max = 320.dp).pointerInput(msg.id) {
                        detectTapGestures(onLongPress = { menu = true })
                    }
                ) {
                    Column(Modifier.padding(if (shown.isBlank()) 7.dp else 8.dp)) {
                        for (att in msg.atts) {
                            if (att.isImage) {
                                val bmp = remember(att.id) { attachmentImage(att) }
                                if (bmp != null && bmp.width > 0) {
                                    val h = (240f * bmp.height / bmp.width).coerceIn(90f, 280f)
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = att.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.padding(bottom = 6.dp).width(240.dp).height(h.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                } else {
                                    UserFileChip(att)
                                }
                            } else {
                                UserFileChip(att)
                            }
                        }
                        if (shown.isNotBlank()) {
                            SelectionContainer {
                                Text(
                                    shown, fontSize = 15.5.sp, lineHeight = 23.sp, color = p.ink,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    MenuRow("Salin") {
                        clipboard.setText(AnnotatedString(msg.content))
                        Toast.makeText(context, "Pesan disalin", Toast.LENGTH_SHORT).show()
                        menu = false
                    }
                    MenuRow("Edit") { menu = false; onEdit() }
                    MenuRow("Kembalikan ke sini") { menu = false; onRevert() }
                }
                }
            }
        }
        "error" -> {
            Row(Modifier.fillMaxWidth().then(modifier)) {
                Surface(color = p.errBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = p.err, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Terjadi masalah", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.err)
                            Spacer(Modifier.height(3.dp))
                            Text(msg.content, fontSize = 13.5.sp, lineHeight = 19.sp, color = p.ink2)
                        }
                    }
                }
            }
        }
        else -> {
            Column(Modifier.fillMaxWidth().then(modifier)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(p.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = p.accent, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(providerName, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.weight(1f))
                    if (msg.genMs > 0 && !isStreamingLast) {
                        Text(metricLabel(msg), fontSize = 10.5.sp, color = p.muted)
                        Spacer(Modifier.width(2.dp))
                    }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).clickable { menu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Menu jawaban", tint = p.muted, modifier = Modifier.size(17.dp))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            MenuRow("Salin") {
                                clipboard.setText(AnnotatedString(msg.content))
                                Toast.makeText(context, "Jawaban disalin", Toast.LENGTH_SHORT).show()
                                menu = false
                            }
                            if (showRegen) MenuRow("Ulangi") { menu = false; onRegen() }
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                if (state.showReasoning && msg.reasoning.isNotBlank()) {
                    ReasoningPanel(msg.reasoning, isStreamingLast && msg.content.isBlank(), msg.thinkMs)
                    Spacer(Modifier.height(4.dp))
                }
                if (msg.content.isBlank()) {
                    Crossfade(
                        targetState = if (msg.status.isNotBlank()) msg.status else "dots",
                        animationSpec = tween(260),
                        label = "status"
                    ) { key ->
                        if (key == "dots") {
                            TypingDots()
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ToolPulse()
                                Spacer(Modifier.width(8.dp))
                                Text(key, fontSize = 12.5.sp, color = p.muted)
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        for (piece in splitPieces(msg.content)) {
                            PieceView(piece, msg.id, state) { pc, id -> onOpenArtifact(pc, id) }
                        }
                    }
                    if (msg.status.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ToolPulse()
                            Spacer(Modifier.width(8.dp))
                            Text(msg.status, fontSize = 12.sp, color = p.muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PieceView(piece: Piece, msgId: String, state: ChatState, onOpen: (Piece, String) -> Unit) {
    when (piece.kind) {
        PieceKind.TEXT -> TextBlock(piece.body)
        PieceKind.CODE -> CodeBlock(piece.body, piece.lang)
        PieceKind.BLOB -> BlobCard(piece)
        PieceKind.HTML -> HtmlCanvasCard(piece, onOpen = { onOpen(piece, msgId) })
        PieceKind.WIDGET -> WidgetCard(piece, state, msgId, onOpen = { onOpen(piece, msgId) })
    }
}

@Composable
private fun UserFileChip(att: Attachment) {
    val p = ai()
    Row(
        Modifier.padding(bottom = 6.dp).widthIn(max = 260.dp).clip(RoundedCornerShape(12.dp))
            .background(p.surface).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Description, contentDescription = null, tint = p.muted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                att.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val size = fileSizeLabel(att.bytes)
            if (size.isNotBlank()) Text(size, fontSize = 11.sp, color = p.muted)
        }
    }
}

private data class MdSeg(val isCode: Boolean, val text: String, val lang: String)

@Composable
fun MiniMarkdown(text: String) {
    val fence = "```"
    val segs = mutableListOf<MdSeg>()
    val textBuf = mutableListOf<String>()
    val codeBuf = mutableListOf<String>()
    var inCode = false
    var codeLang = ""
    for (line in text.split("\n")) {
        val trimmed = line.trim()
        if (trimmed.startsWith(fence)) {
            if (inCode) {
                segs.add(MdSeg(true, codeBuf.joinToString("\n"), codeLang))
                codeBuf.clear()
                codeLang = ""
                inCode = false
            } else {
                if (textBuf.isNotEmpty()) {
                    segs.add(MdSeg(false, textBuf.joinToString("\n"), ""))
                    textBuf.clear()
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
    if (inCode) {
        segs.add(MdSeg(true, codeBuf.joinToString("\n"), codeLang))
    } else if (textBuf.isNotEmpty()) {
        segs.add(MdSeg(false, textBuf.joinToString("\n"), ""))
    }
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        for (seg in segs) {
            if (seg.isCode) CodeBlock(seg.text, seg.lang) else TextBlock(seg.text)
        }
    }
}

private sealed class MdBlock {
    data class Heading(val text: String, val level: Int) : MdBlock()
    data class Bullet(val text: String) : MdBlock()
    data class Numbered(val marker: String, val text: String) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    object Gap : MdBlock()
}

private val numberedRe = Regex("^(\\d{1,2})[.)]\\s+(.*)$")

private fun specialBlock(line: String): MdBlock? {
    val t = line.trim()
    if (t.isEmpty()) return MdBlock.Gap
    if (t.startsWith("#### ")) return MdBlock.Heading(t.substring(5), 4)
    if (t.startsWith("### ")) return MdBlock.Heading(t.substring(4), 3)
    if (t.startsWith("## ")) return MdBlock.Heading(t.substring(3), 2)
    if (t.startsWith("# ")) return MdBlock.Heading(t.substring(2), 1)
    if (t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ")) return MdBlock.Bullet(t.substring(2))
    if (t.startsWith("> ")) return MdBlock.Quote(t.substring(2))
    numberedRe.matchEntire(t)?.let { m ->
        return MdBlock.Numbered(m.groupValues[1], m.groupValues[2])
    }
    return null
}

private fun parseBlocks(segment: String): List<MdBlock> {
    val lines = segment.split("\n")
    val out = mutableListOf<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i].trim()
        if (line.isEmpty()) {
            if (out.isNotEmpty() && out.last() !is MdBlock.Gap) out.add(MdBlock.Gap)
            i++
            continue
        }
        val special = specialBlock(line)
        if (special != null) {
            out.add(special)
            i++
            continue
        }
        val para = StringBuilder(line)
        i++
        while (i < lines.size) {
            val next = lines[i].trim()
            if (next.isEmpty() || specialBlock(next) != null) break
            para.append(' ').append(next)
            i++
        }
        out.add(MdBlock.Paragraph(para.toString()))
    }
    while (out.isNotEmpty() && out.last() is MdBlock.Gap) out.removeAt(out.size - 1)
    return out
}

@Composable
fun TextBlock(segment: String) {
    val p = ai()
    val blocks = parseBlocks(segment)
    Column {
        for (block in blocks) {
            when (block) {
                is MdBlock.Gap -> Spacer(Modifier.height(7.dp))
                is MdBlock.Heading -> {
                    Text(
                        inlineAnnotated(block.text, p.fill, p.ink, p.accent),
                        fontSize = when (block.level) {
                            1 -> 20.sp
                            2 -> 18.sp
                            else -> 16.5.sp
                        },
                        lineHeight = when (block.level) {
                            1 -> 27.sp
                            2 -> 25.sp
                            else -> 24.sp
                        },
                        fontWeight = FontWeight.Bold,
                        color = p.ink,
                        modifier = Modifier.padding(top = 2.dp, bottom = 1.dp)
                    )
                }
                is MdBlock.Bullet -> Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 1.dp, bottom = 1.dp)) {
                    Text("•", fontSize = 15.5.sp, lineHeight = 24.sp, color = p.muted)
                    Spacer(Modifier.width(9.dp))
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(inlineAnnotated(block.text, p.fill, p.ink, p.accent), fontSize = 15.5.sp, lineHeight = 24.sp, color = p.ink)
                    }
                }
                is MdBlock.Numbered -> Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 1.dp, bottom = 1.dp)) {
                    Text(block.marker + ".", fontSize = 15.5.sp, lineHeight = 24.sp, color = p.muted, modifier = Modifier.width(22.dp))
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(inlineAnnotated(block.text, p.fill, p.ink, p.accent), fontSize = 15.5.sp, lineHeight = 24.sp, color = p.ink)
                    }
                }
                is MdBlock.Quote -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 2.dp)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(p.accent.copy(alpha = 0.45f)))
                    Spacer(Modifier.width(11.dp))
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(inlineAnnotated(block.text, p.fill, p.ink2, p.accent), fontSize = 15.sp, lineHeight = 23.sp, color = p.ink2)
                    }
                }
                is MdBlock.Paragraph -> SelectionContainer {
                    Text(
                        inlineAnnotated(block.text, p.fill, p.ink, p.accent),
                        fontSize = 15.5.sp, lineHeight = 24.sp, color = p.ink,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
        }
    }
}

fun inlineAnnotated(line: String, codeBg: Color, ink: Color, linkColor: Color = ink): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < line.length) {
            // [label](url)
            if (line[i] == '[') {
                val close = line.indexOf("](", i + 1)
                if (close > i) {
                    val urlStart = close + 2
                    val urlEnd = line.indexOf(')', urlStart)
                    if (urlEnd > urlStart) {
                        val label = line.substring(i + 1, close)
                        val url = line.substring(urlStart, urlEnd).trim()
                        if (label.isNotBlank() && (url.startsWith("http://") || url.startsWith("https://"))) {
                            withLink(
                                LinkAnnotation.Url(
                                    url,
                                    TextLinkStyles(
                                        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                                    )
                                )
                            ) {
                                appendInline(label, codeBg, ink)
                            }
                            i = urlEnd + 1
                            continue
                        }
                    }
                }
            }
            // bare URL
            if ((line.startsWith("http://", i) || line.startsWith("https://", i)) &&
                (i == 0 || !line[i - 1].isLetterOrDigit() && line[i - 1] != '/')) {
                var end = i
                while (end < line.length && !line[end].isWhitespace() && line[end] !in ")\u300b") end++
                if (end > i) {
                    var url = line.substring(i, end)
                    while (url.endsWith(")")) url = url.dropLast(1)
                    if (url.isNotEmpty()) {
                        withLink(
                            LinkAnnotation.Url(
                                url,
                                TextLinkStyles(
                                    style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                                )
                            )
                        ) {
                            append(url)
                        }
                        i += url.length
                        continue
                    }
                }
            }
            if (line.startsWith("**", i)) {
                val end = line.indexOf("**", i + 2)
                if (end > i + 1) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendInline(line.substring(i + 2, end), codeBg, ink)
                    pop()
                    i = end + 2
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
            if (line[i] == '`') {
                val end = line.indexOf('`', i + 1)
                if (end > i + 1) {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBg,
                            fontSize = 13.5.sp,
                            color = ink
                        )
                    )
                    append(line.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            val ch = line[i]
            if ((ch == '*' || ch == '_') && i + 1 < line.length && !line[i + 1].isWhitespace() && (i == 0 || line[i - 1].isWhitespace())) {
                val end = line.indexOf(ch, i + 1)
                if (end > i + 1 && !line[end - 1].isWhitespace() && (end + 1 >= line.length || !line[end + 1].isLetterOrDigit())) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(line.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            append(ch.toString())
            i++
        }
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInline(text: String, codeBg: Color, ink: Color) {
    var i = 0
    while (i < text.length) {
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, fontSize = 13.5.sp, color = ink))
                append(text.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }
        append(text[i].toString())
        i++
    }
}

@Composable
fun CodeBlock(code: String, lang: String) {
    val p = ai()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.codeBg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                (lang.ifBlank { "kode" }).uppercase(),
                color = p.codeMuted, fontSize = 10.5.sp, letterSpacing = 1.sp,
                fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                "Salin", color = Color(0xFFA9B9FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    clipboard.setText(AnnotatedString(code))
                    Toast.makeText(context, "Kode disalin", Toast.LENGTH_SHORT).show()
                }.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
        SelectionContainer {
            Text(
                code, color = p.codeInk, fontSize = 12.5.sp, lineHeight = 19.sp,
                fontFamily = FontFamily.Monospace, softWrap = false,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp)
            )
        }
    }
}

@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    val p = ai()
    DropdownMenuItem(
        text = { Text(label, fontSize = 14.sp, color = p.ink) },
        onClick = onClick
    )
}

private fun metricLabel(msg: Msg): String {
    val secs = msg.genMs / 1000.0
    if (secs <= 0.05) return ""
    val loc = java.util.Locale.US
    if (msg.tokens > 0) return String.format(loc, "%.0f t/s · %.1f dtk", msg.tokens / secs, secs)
    return String.format(loc, "%.1f dtk", secs)
}

@Composable
private fun ToolPulse() {
    val p = ai()
    val transition = rememberInfiniteTransition(label = "tool")
    val alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "toolAlpha"
    )
    Icon(
        Icons.Rounded.Search,
        contentDescription = null,
        tint = p.accent.copy(alpha = alpha),
        modifier = Modifier.size(15.dp)
    )
}
