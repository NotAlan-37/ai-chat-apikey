package project.alan.aichat

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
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
            var preview by remember(msg.id) { mutableStateOf<Pair<androidx.compose.ui.graphics.ImageBitmap, String>?>(null) }
            Row(Modifier.fillMaxWidth().then(modifier), horizontalArrangement = Arrangement.End) {
                Box {
                Surface(
                    color = p.bubble,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp),
                    modifier = Modifier.widthIn(max = 320.dp)
                        .bloomCombinedClickable(pressedScale = 0.97f, onLongClick = { menu = true }, onClick = {})
                ) {
                    Column(Modifier.padding(if (shown.isBlank()) 8.dp else 10.dp)) {
                        val imgs = msg.atts.filter { it.isImage }
                        val files = msg.atts.filterNot { it.isImage }
                        if (imgs.isNotEmpty()) {
                            val shownCols = minOf(imgs.size, 3)
                            val rowW = (shownCols * 96 + (shownCols - 1) * 6).dp
                            Row(
                                Modifier.width(rowW).horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (att in imgs) {
                                    val thumb = remember(att.id) { attachmentThumb(att) }
                                    Box(
                                        Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)).background(p.fill)
                                            .bloomClickable(pressedScale = 0.95f) {
                                                val full = attachmentImage(att) ?: thumb
                                                if (full != null) preview = full to att.name
                                            }
                                    ) {
                                        if (thumb != null) {
                                            Image(
                                                thumb, contentDescription = att.name, contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                ImageVector.vectorResource(R.drawable.ic_bloom_album), contentDescription = null, tint = p.muted,
                                                modifier = Modifier.align(Alignment.Center).size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        for (att in files) UserFileChip(att)
                        if (shown.isNotBlank()) {
                            Text(
                                shown, fontSize = 15.sp, lineHeight = 22.sp, color = p.ink,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                BloomPopover(expanded = menu, onDismissRequest = { menu = false }) {
                    BloomPopoverItem(iconRes = R.drawable.ic_bloom_copy, label = "Salin pesan") {
                        clipboard.setText(AnnotatedString(msg.content))
                        Toast.makeText(context, "Pesan disalin", Toast.LENGTH_SHORT).show()
                        menu = false
                    }
                    BloomPopoverItem(iconRes = R.drawable.ic_bloom_edit, label = "Edit pesan") { menu = false; onEdit() }
                    BloomPopoverItem(iconRes = R.drawable.ic_bloom_rewind, label = "Kembalikan ke sini") { menu = false; onRevert() }
                }
                preview?.let { (bmp, name) -> ImagePreviewDialog(bmp, name) { preview = null } }
                }
            }
        }
        "error" -> {
            Row(Modifier.fillMaxWidth().then(modifier)) {
                Surface(color = p.errBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(ImageVector.vectorResource(R.drawable.ic_bloom_info), contentDescription = null, tint = p.err, modifier = Modifier.size(18.dp))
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
            val fadeOn = isStreamingLast && state.streamingOn && state.streamAnim
            val streamFade = rememberStreamFade(msg.id, msg.content, fadeOn)
            Column(Modifier.fillMaxWidth().then(modifier)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BloomAvatar(size = 24.dp, thinking = isStreamingLast, animate = isStreamingLast)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        providerName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.ink2,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    if (msg.genMs > 0 && !isStreamingLast) {
                        Text(metricLabel(msg), fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = AiFonts.mono, color = p.muted)
                        Spacer(Modifier.width(6.dp))
                    }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        val menuInteraction = remember { MutableInteractionSource() }
                        val menuPressed by menuInteraction.collectIsPressedAsState()
                        val menuBg by animateColorAsState(
                            if (menuPressed) p.fill else Color.Transparent,
                            tween(140), label = "answerMenuBg"
                        )
                        val menuScale = rememberBloomPress(menuInteraction, 0.86f)
                        Box(
                            Modifier.size(28.dp).graphicsLayer { scaleX = menuScale; scaleY = menuScale }
                                .clip(CircleShape).background(menuBg)
                                .clickable(interactionSource = menuInteraction, indication = null) { menu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                ImageVector.vectorResource(R.drawable.ic_bloom_dots), contentDescription = "Menu jawaban",
                                tint = if (menuPressed) p.accent else p.muted, modifier = Modifier.size(17.dp)
                            )
                        }
                        BloomPopover(expanded = menu, onDismissRequest = { menu = false }) {
                            BloomPopoverItem(iconRes = R.drawable.ic_bloom_copy, label = "Salin jawaban") {
                                clipboard.setText(AnnotatedString(msg.content))
                                Toast.makeText(context, "Jawaban disalin", Toast.LENGTH_SHORT).show()
                                menu = false
                            }
                            if (showRegen) BloomPopoverItem(iconRes = R.drawable.ic_bloom_regenerate, label = "Buat ulang") {
                                menu = false; onRegen()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(7.dp))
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
                    val pieces = remember(msg.content, isStreamingLast) {
                        displayPieces(msg.content, isStreamingLast)
                    }
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val lastPiece = pieces.lastIndex
                            for ((pi, piece) in pieces.withIndex()) {
                                key(piece.index, piece.kind) {
                                    PieceView(
                                        piece, msg.id, state,
                                        onOpen = { pc, id -> onOpenArtifact(pc, id) },
                                        fade = if (pi == lastPiece) streamFade else null
                                    )
                                }
                            }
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
fun PieceView(piece: Piece, msgId: String, state: ChatState, onOpen: (Piece, String) -> Unit, fade: StreamFade? = null) {
    when (piece.kind) {
        PieceKind.TEXT -> TextBlock(piece.body, fade)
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
        Icon(ImageVector.vectorResource(R.drawable.ic_bloom_document), contentDescription = null, tint = p.muted, modifier = Modifier.size(16.dp))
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

@Composable
fun TextBlock(segment: String, fade: StreamFade? = null) {
    MdView(segment, fade)
}

fun inlineAnnotated(line: String, codeBg: Color, ink: Color, linkColor: Color = ink): AnnotatedString =
    mdInline(line, codeBg, ink, linkColor, emptyMap())

@Composable
fun CodeBlock(code: String, lang: String) {
    val p = ai()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.codeBg).border(1.dp, p.hair.copy(alpha = 0.45f), shape)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                (lang.ifBlank { "kode" }).uppercase(),
                color = p.codeMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp,
                fontFamily = AiFonts.mono, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            CopyCodeButton {
                clipboard.setText(AnnotatedString(code))
                Toast.makeText(context, "Kode disalin", Toast.LENGTH_SHORT).show()
            }
        }
        Text(
            code, color = p.codeInk, fontSize = 12.sp, lineHeight = 19.5.sp, fontWeight = FontWeight.Medium,
            fontFamily = AiFonts.mono, softWrap = false,
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp)
        )
    }
}

@Composable
private fun CopyCodeButton(onClick: () -> Unit) {
    val tint = Color(0xFFA9B9FF)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        if (pressed) Color.White.copy(alpha = 0.10f) else Color.Transparent,
        tween(130), label = "copyCodeBg"
    )
    val scale = rememberBloomPress(interaction, 0.92f)
    Row(
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(8.dp)).background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(ImageVector.vectorResource(R.drawable.ic_bloom_copy), contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text("Salin kode", color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun metricLabel(msg: Msg): String {
    val secs = msg.genMs / 1000.0
    if (secs <= 0.05) return ""
    val loc = java.util.Locale.US
    if (msg.tokens > 0) return String.format(loc, "%.1f t/s · selesai", msg.tokens / secs)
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
        ImageVector.vectorResource(R.drawable.ic_bloom_search),
        contentDescription = null,
        tint = p.accent.copy(alpha = alpha),
        modifier = Modifier.size(15.dp)
    )
}


@Composable
fun ImagePreviewDialog(bmp: androidx.compose.ui.graphics.ImageBitmap, name: String, onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(Modifier.fillMaxWidth()) {
                Image(
                    bitmap = bmp,
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    Modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        name, fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).bloomClickable(pressedScale = 0.92f, onClick = onDismiss)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Tutup", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
            val closeInteraction = remember { MutableInteractionSource() }
            val closePressed by closeInteraction.collectIsPressedAsState()
            val closeBg by animateColorAsState(
                if (closePressed) Color.Black.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.45f),
                tween(140), label = "previewCloseBg"
            )
            val closeScale = rememberBloomPress(closeInteraction, 0.85f)
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp)
                    .graphicsLayer { scaleX = closeScale; scaleY = closeScale }
                    .clip(CircleShape).background(closeBg)
                    .clickable(interactionSource = closeInteraction, indication = null, onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    ImageVector.vectorResource(R.drawable.ic_bloom_close), contentDescription = "Tutup",
                    tint = Color.White, modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
