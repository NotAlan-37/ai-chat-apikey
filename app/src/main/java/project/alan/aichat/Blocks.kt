package project.alan.aichat

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WritingAnimation(label: String, modifier: Modifier = Modifier) {
    val p = ai()
    val t = rememberInfiniteTransition(label = "writing")
    val a by t.animateFloat(0.18f, 0.42f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "shimmer")
    Column(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypingDots()
            Spacer(Modifier.width(9.dp))
            Text(label + "…", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = p.muted)
        }
        for (w in listOf(0.94f, 0.72f, 0.48f)) {
            Box(
                Modifier.fillMaxWidth(w).height(9.dp).clip(RoundedCornerShape(4.dp))
                    .background(p.fill2.copy(alpha = a + 0.25f))
            )
        }
    }
}

private fun lineCount(s: String): Int = if (s.isEmpty()) 0 else s.count { it == '\n' } + 1

@Composable
private fun CardIcon(iconRes: Int, desc: String, onClick: () -> Unit) {
    val p = ai()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) p.fill else Color.Transparent, tween(140), label = "cardIconBg")
    val scale = rememberBloomPress(interaction, 0.88f)
    Box(
        Modifier.size(32.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            ImageVector.vectorResource(iconRes), contentDescription = desc,
            tint = if (pressed) p.accent else p.muted, modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun CodeAction(
    iconRes: Int,
    label: String,
    modifier: Modifier = Modifier,
    rotateDeg: Float = 0f,
    onClick: () -> Unit
) {
    val tint = Color(0xFFA9B9FF)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        if (pressed) Color.White.copy(alpha = 0.10f) else Color.Transparent,
        tween(130), label = "codeActionBg"
    )
    val rotation by animateFloatAsState(rotateDeg, tween(200), label = "codeActionRotation")
    val scale = rememberBloomPress(interaction, 0.93f)
    Row(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale; rotationZ = rotation }
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(ImageVector.vectorResource(iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BlobCard(piece: Piece, modifier: Modifier = Modifier) {
    val p = ai()
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var expanded by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(piece.body.toByteArray(Charsets.UTF_8)) } }
            Toast.makeText(ctx, "Disimpan", Toast.LENGTH_SHORT).show()
        }
    }
    val lines = lineCount(piece.body)
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(p.codeBg).border(1.dp, p.hair.copy(alpha = 0.45f), shape)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    piece.title.ifBlank { "Teks" }, color = p.codeInk, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    (piece.lang.ifBlank { "teks" }).uppercase() + " · " + lines + " baris",
                    color = p.codeMuted, fontSize = 10.5.sp, letterSpacing = 0.6.sp, fontFamily = AiFonts.mono
                )
            }
            CodeAction(R.drawable.ic_bloom_copy, "Salin kode") {
                clipboard.setText(AnnotatedString(piece.body))
                Toast.makeText(ctx, "Kode disalin", Toast.LENGTH_SHORT).show()
            }
            CodeAction(R.drawable.ic_bloom_download, "Unduh") {
                if (!Downloads.save(ctx, piece.fileName(), "text/plain", piece.body)) launcher.launch(piece.fileName())
            }
        }
        SelectionContainer {
            Text(
                piece.body, color = p.codeInk, fontSize = 12.sp, lineHeight = 19.5.sp, fontWeight = FontWeight.Medium,
                fontFamily = AiFonts.mono,
                maxLines = if (expanded) Int.MAX_VALUE else 14,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = if (expanded) 4.dp else 8.dp)
            )
        }
        if (lines > 14) {
            CodeAction(
                R.drawable.ic_bloom_chevron_down,
                if (expanded) "Ringkas" else "Buka semua · " + lines + " baris",
                Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp, top = 2.dp),
                rotateDeg = if (expanded) 180f else 0f
            ) { expanded = !expanded }
        }
    }
}

@Composable
fun HtmlCanvasCard(piece: Piece, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val p = ai()
    val ctx = LocalContext.current
    var showCode by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(piece.body.toByteArray(Charsets.UTF_8)) } }
            Toast.makeText(ctx, "Disimpan", Toast.LENGTH_SHORT).show()
        }
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface)
            .then(Modifier)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 13.dp, end = 5.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(p.accentSoft), contentAlignment = Alignment.Center) {
                Icon(ImageVector.vectorResource(R.drawable.ic_bloom_code), contentDescription = null, tint = p.accent, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    piece.title.ifBlank { "Halaman HTML" }, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                    color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text("Canvas · HTML", fontSize = 10.5.sp, color = p.muted)
            }
            CardIcon(R.drawable.ic_bloom_code, "Lihat kode") { showCode = !showCode }
            CardIcon(R.drawable.ic_bloom_download, "Unduh") {
                if (!Downloads.save(ctx, piece.fileName(), "text/html", piece.body)) launcher.launch(piece.fileName())
            }
            CardIcon(R.drawable.ic_bloom_expand, "Perbesar", onOpen)
        }
        HorizontalDivider(color = p.hair)
        Crossfade(
            targetState = when {
                !piece.closed -> 0
                showCode -> 1
                else -> 2
            },
            animationSpec = tween(240),
            label = "htmlCardBody"
        ) { mode ->
            when (mode) {
                0 -> WritingAnimation("Sedang menulis kode")
                1 -> Box(Modifier.padding(12.dp)) { CodeBlock(piece.body, "html") }
                else -> HtmlView(piece.body, p.dark, ratio = 0.75f)
            }
        }
    }
}

@Composable
fun WidgetCard(piece: Piece, state: ChatState, msgId: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val p = ai()
    val ctx = LocalContext.current
    var showCode by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(piece.body.toByteArray(Charsets.UTF_8)) } }
            Toast.makeText(ctx, "Disimpan", Toast.LENGTH_SHORT).show()
        }
    }
    val doc = remember(piece.closed, piece.body) {
        if (piece.closed) runCatching { DilParser.parse(piece.body) }.getOrNull() else null
    }
    val shape = RoundedCornerShape(18.dp)

    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(p.surface)
                .bloomCombinedClickable(pressedScale = 0.985f, onLongClick = { menu = true }, onClick = {})
        ) {
            Crossfade(
                targetState = when {
                    showCode -> 0
                    !piece.closed -> 1
                    doc == null || doc.roots.isEmpty() -> 2
                    else -> 3
                },
                animationSpec = tween(240),
                label = "widgetBody"
            ) { mode ->
                when (mode) {
                    0 -> WidgetSource(piece)
                    1 -> Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        TypingDots()
                        Spacer(Modifier.height(8.dp))
                        Text("Menyusun widget…", fontSize = 12.sp, color = p.muted)
                    }
                    2 -> Column(Modifier.padding(14.dp)) {
                        Text("Widget tidak bisa ditampilkan", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = p.err)
                        Spacer(Modifier.height(3.dp))
                        Text("Format DIL tidak dikenali. Tekan lama untuk memeriksa kodenya.", fontSize = 12.sp, color = p.muted)
                    }
                    else -> doc?.let { d ->
                        DilWidget(d, state.dilVars(msgId + "#" + piece.index, d), Modifier.fillMaxWidth())
                    }
                }
            }
        }

        BloomPopover(expanded = menu, onDismissRequest = { menu = false }) {
            BloomPopoverItem(
                iconRes = R.drawable.ic_bloom_code,
                label = if (showCode) "Kembali ke widget" else "Lihat sumber DIL"
            ) { showCode = !showCode; menu = false }
            BloomPopoverItem(iconRes = R.drawable.ic_bloom_download, label = "Unduh") {
                menu = false
                if (!Downloads.save(ctx, piece.fileName(), "text/plain", piece.body)) launcher.launch(piece.fileName())
            }
            BloomPopoverItem(iconRes = R.drawable.ic_bloom_expand, label = "Perbesar") { menu = false; onOpen() }
        }
    }
}

@Composable
private fun WidgetSource(piece: Piece) {
    val p = ai()
    Column(Modifier.fillMaxWidth().background(p.bg2).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SUMBER DIL", fontSize = 9.5.sp, fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp, color = p.muted
            )
            Spacer(Modifier.weight(1f))
            Text("Ditampilkan langsung di aplikasi, bukan HTML", fontSize = 9.5.sp, color = p.muted.copy(alpha = 0.75f))
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.codeBg).padding(12.dp)
        ) {
            SelectionContainer {
                Text(
                    piece.body, fontFamily = AiFonts.mono, fontSize = 11.5.sp,
                    lineHeight = 17.sp, color = p.codeInk
                )
            }
        }
    }
}

@Composable
fun ReasoningPanel(reasoning: String, streaming: Boolean, ms: Long, modifier: Modifier = Modifier) {
    val p = ai()
    var manual by remember { mutableStateOf<Boolean?>(null) }
    val expanded = manual ?: streaming
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, tween(220), label = "reasoningChevron")
    val seconds = if (ms > 0) (ms / 1000).toInt() else 0
    val lines = remember(reasoning) { shortLines(reasoning) }
    var idx by remember { mutableStateOf(0) }
    LaunchedEffect(lines.size, streaming, expanded) {
        if (streaming || !expanded || lines.size <= 1) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(2400)
            idx = (idx + 1) % lines.size
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .bloomClickable(pressedScale = 0.98f) { manual = !expanded }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when {
                    streaming -> "Sedang berpikir"
                    seconds > 0 -> "Proses berpikir · " + seconds + " detik"
                    else -> "Proses berpikir"
                },
                fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = p.muted,
                modifier = Modifier.weight(1f)
            )
            if (streaming) {
                TypingDots()
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                ImageVector.vectorResource(R.drawable.ic_bloom_chevron_down), contentDescription = null, tint = p.muted,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = chevron }
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(200)) + expandVertically(tween(220)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp)) {
                Surface(color = p.bg2, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (streaming) lines.lastOrNull() ?: "…" else lines.getOrElse(idx) { "…" },
                        fontSize = 12.5.sp, lineHeight = 19.sp, color = p.ink2,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

private fun shortLines(reasoning: String): List<String> {
    val parts = reasoning.split(Regex("(?<=[.!?])\\s+|\\n+"))
        .map { it.trim().trimStart('-', '*', '•').trim() }
        .filter { it.length in 12..90 }
        .distinct()
    if (parts.isEmpty()) {
        val t = reasoning.trim()
        return if (t.isBlank()) listOf("Menyusun jawaban…") else listOf(t.take(90))
    }
    return parts.take(14)
}
