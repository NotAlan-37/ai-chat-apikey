package project.alan.aichat

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun ArtifactDialog(piece: Piece, msgId: String, state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    var code by remember(piece.body) { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(color = p.bg, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircleIconButton(ImageVector.vectorResource(R.drawable.ic_bloom_close), "Tutup", onClick = onDismiss)
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            piece.title.ifBlank { "Artifact" },
                            fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.ink,
                            maxLines = 1
                        )
                        Text(
                            when (piece.kind) {
                                PieceKind.HTML -> "Canvas · HTML"
                                PieceKind.WIDGET -> "Widget · DIL"
                                else -> "Blob · " + piece.lang.ifBlank { "teks" }
                            },
                            fontSize = 11.5.sp, color = p.muted
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    TabPill("Pratinjau", !code) { code = false }
                    Spacer(Modifier.width(8.dp))
                    TabPill("Kode", code) { code = true }
                }
                Crossfade(
                    targetState = code,
                    animationSpec = tween(220),
                    label = "artifactTab",
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { showCode ->
                    if (showCode) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
                            CodeBlock(piece.body, piece.lang)
                        }
                    } else {
                        when (piece.kind) {
                            PieceKind.HTML -> HtmlView(piece.body, p.dark, fill = true)
                            PieceKind.WIDGET -> {
                                val doc = remember(piece.body) { runCatching { DilParser.parse(piece.body) }.getOrNull() }
                                if (doc == null || doc.roots.isEmpty()) {
                                    Text("Widget tidak bisa ditampilkan", color = p.err, modifier = Modifier.padding(20.dp))
                                } else {
                                    val vars = remember(msgId, piece.index, doc) {
                                        state.dilVars(msgId + "#" + piece.index, doc)
                                    }
                                    Column(
                                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
                                    ) { DilWidget(doc, vars) }
                                }
                            }
                            else -> Column(
                                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
                            ) { TextBlock(piece.body) }
                        }
                    }
                }
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun TabPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = ai()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        if (selected) p.ink else if (pressed) p.fill2 else p.fill,
        tween(200), label = "tabBg"
    )
    val fg by animateColorAsState(
        if (selected) p.bg else if (pressed) p.ink else p.ink2,
        tween(180), label = "tabFg"
    )
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, tween(120), label = "tabScale")
    Box(
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text, fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg
        )
    }
}
