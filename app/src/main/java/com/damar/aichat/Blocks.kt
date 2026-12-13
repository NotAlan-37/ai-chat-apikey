package com.damar.aichat

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
androidx.compose.foundation.combinedClickable
androidx.compose.material3.DropdownMenu
androidx.compose.material3.DropdownMenuItem
androidx.compose.material.icons.rounded.MoreVert
androidx.compose.foundation.ExperimentalFoundationApi
androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenInFull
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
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
private fun CardIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    val p = ai()
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = p.muted, modifier = Modifier.size(17.dp))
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
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.codeBg)) {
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
                    color = p.codeMuted, fontSize = 10.sp, letterSpacing = 0.8.sp
                )
            }
            Text(
                "Salin", color = Color(0xFFA9B9FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    clipboard.setText(AnnotatedString(piece.body))
                    Toast.makeText(ctx, "Disalin", Toast.LENGTH_SHORT).show()
                }.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            Text(
                "Unduh", color = Color(0xFFA9B9FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    if (!Downloads.save(ctx, piece.fileName(), "text/plain", piece.body)) launcher.launch(piece.fileName())
                }.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        SelectionContainer {
            Text(
                piece.body, color = p.codeInk, fontSize = 12.5.sp, lineHeight = 19.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = if (expanded) Int.MAX_VALUE else 14,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = if (expanded) 4.dp else 8.dp)
            )
        }
        if (lines > 14) {
            Text(
                if (expanded) "Ringkas" else "Buka semua · " + lines + " baris",
                color = Color(0xFFA9B9FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { expanded = !expanded }.padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 2.dp)
            )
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
                Icon(Icons.Rounded.Code, contentDescription = null, tint = p.accent, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    piece.title.ifBlank { "Halaman HTML" }, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                    color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text("Canvas · HTML", fontSize = 10.5.sp, color = p.muted)
            }
            CardIcon(Icons.Rounded.Code, "Lihat kode") { showCode = !showCode }
            CardIcon(Icons.Rounded.Download, "Unduh") {
                if (!Downloads.save(ctx, piece.fileName(), "text/html", piece.body)) launcher.launch(piece.fileName())
            }
            CardIcon(Icons.Rounded.OpenInFull, "Perbesar", onOpen)
        }
        HorizontalDivider(color = p.hair)
        if (!piece.closed) {
            WritingAnimation("Sedang menulis kode")
        } else if (showCode) {
            Box(Modifier.padding(12.dp)) { CodeBlock(piece.body, "html") }
        } else {
            HtmlView(piece.body, p.dark, ratio = 0.75f)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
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
    var lastDoc by remember(piece.index) { mutableStateOf<DilDoc?>(null) }
    val parsed = remember(piece.body) { runCatching { DilParser.parse(piece.body) }.getOrNull() }
    if (parsed != null && parsed.roots.isNotEmpty()) lastDoc = parsed
    val doc = parsed ?: lastDoc
    val shape = RoundedCornerShape(18.dp)

    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(p.surface)
                .combinedClickable(onClick = { if (doc != null && doc.interactive == true) { /* klik widget tak diintersep */ } }, onLongClick = { menu = true })
        ) {
            when {
                showCode -> WidgetSource(piece)
                doc == null || doc.roots.isEmpty() -> Column(Modifier.padding(14.dp)) {
                    Text("Widget tidak bisa ditampilkan", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = p.err)
                    Spacer(Modifier.height(3.dp))
                    Text("Format DIL tidak dikenali. Tekan lama untuk memeriksa kodenya.", fontSize = 12.sp, color = p.muted)
                }
                else -> {
                    DilWidget(doc, state.dilVars(msgId + "#" + piece.index, doc), Modifier.fillMaxWidth())
                    if (!piece.closed) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, top = 2.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TypingDots()
                            Spacer(Modifier.width(7.dp))
                            Text("Menyusun widget…", fontSize = 11.5.sp, color = p.muted)
                        }
                    }
                }
            }
        }
        // menu titik tiga kecil di pojok, hanya terlihat jelas saat widget jadi
        if (!showCode) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape)
                    .background(p.bg.copy(alpha = 0.72f))
                    .clickable { menu = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Menu widget", tint = p.muted, modifier = Modifier.size(14.dp))
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (showCode) "Kembali ke widget" else "Lihat sumber DIL", fontSize = 14.sp, color = p.ink) },
                onClick = { showCode = !showCode; menu = false }
            )
            DropdownMenuItem(
                text = { Text("Unduh", fontSize = 14.sp, color = p.ink) },
                onClick = {
                    menu = false
                    if (!Downloads.save(ctx, piece.fileName(), "text/plain", piece.body)) launcher.launch(piece.fileName())
                }
            )
            DropdownMenuItem(
                text = { Text("Perbesar", fontSize = 14.sp, color = p.ink) },
                onClick = { menu = false; onOpen() }
            )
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
            Text("dirender native, bukan HTML", fontSize = 9.5.sp, color = p.muted.copy(alpha = 0.75f))
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.codeBg).padding(12.dp)
        ) {
            SelectionContainer {
                Text(
                    piece.body, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp,
                    lineHeight = 17.sp, color = p.codeInk
                )
            }
        }
    }
}

@Composable
fun ReasoningPanel(reasoning: String, streaming: Boolean, ms: Long, modifier: Modifier = Modifier) {
    val p = ai()
    var manual by remember(reasoning.hashCode()) { mutableStateOf<Boolean?>(null) }
    val expanded = manual ?: streaming
    val seconds = if (ms > 0) (ms / 1000).toInt() else 0
    val lines = remember(reasoning) { shortLines(reasoning) }
    var idx by remember(reasoning) { mutableStateOf(0) }
    LaunchedEffect(lines.size, streaming) {
        if (lines.size <= 1) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(2400)
            idx = (idx + 1) % lines.size
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { manual = !expanded }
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
                Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = p.muted,
                modifier = Modifier.size(18.dp).rotate(if (expanded) 180f else 0f)
            )
        }
        AnimatedVisibility(expanded) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp)) {
                Box(Modifier.width(2.dp).height(if (expanded) 0.dp else 0.dp))
                Surface(color = p.bg2, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                    Crossfade(
                        targetState = lines.getOrElse(idx) { "…" },
                        animationSpec = tween(420),
                        label = "think"
                    ) { line ->
                        Text(
                            line,
                            fontSize = 12.5.sp, lineHeight = 19.sp, color = p.ink2,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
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
