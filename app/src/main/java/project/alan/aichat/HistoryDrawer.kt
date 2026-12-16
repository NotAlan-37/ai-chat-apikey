package project.alan.aichat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HistoryDrawer(open: Boolean, onClose: () -> Unit, state: ChatState) {
    val p = ai()
    val width = 318.dp
    val slide by animateDpAsState(
        targetValue = if (open) 0.dp else -width,
        animationSpec = tween(if (open) 260 else 180, easing = if (open) FastOutSlowInEasing else LinearOutSlowInEasing),
        label = "drawer"
    )
    val scrim by animateFloatAsState(if (open) 1f else 0f, tween(if (open) 260 else 180), label = "scrim")

    var sheetConv by remember { mutableStateOf<Conversation?>(null) }
    var infoConv by remember { mutableStateOf<Conversation?>(null) }
    var editConv by remember { mutableStateOf<Conversation?>(null) }
    var editName by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<Conversation?>(null) }

    if (open || scrim > 0.01f) {
        Box(Modifier.fillMaxSize().zIndex(20f)) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f * scrim))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose
                    )
            )
            Surface(
                color = p.bg,
                shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                modifier = Modifier.fillMaxHeight().width(width)
                    .offset { IntOffset(slide.roundToPx(), 0) }
                    .shadow(20.dp, RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp), clip = false)
            ) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BloomAvatar(size = 24.dp)
                        Spacer(Modifier.width(9.dp))
                        Text("Riwayat", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.ink, letterSpacing = (-0.3).sp)
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).bloomClickable(pressedScale = 0.86f, onClick = onClose),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_bloom_close), contentDescription = "Tutup", tint = p.muted, modifier = Modifier.size(17.dp))
                        }
                    }

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        AnimatedContent(
                            targetState = state.conversations.isEmpty(),
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                            label = "historyContent"
                        ) { empty ->
                            if (empty) {
                                Column(
                                    Modifier.fillMaxSize().padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        Modifier.size(52.dp).clip(CircleShape).background(p.fill),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(ImageVector.vectorResource(R.drawable.ic_bloom_chat), contentDescription = null, tint = p.muted, modifier = Modifier.size(22.dp))
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Text("Belum ada percakapan", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
                                    Spacer(Modifier.height(3.dp))
                                    Text("Percakapan yang kamu mulai akan muncul di sini.", fontSize = 12.sp, color = p.muted)
                                }
                            } else {
                            val ordered = state.conversations.sortedWith(
                                compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt }
                            )
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(ordered, key = { it.id }) { conv ->
                                    Column(Modifier.animateItem()) {
                                        DrawerRow(
                                            conv = conv,
                                            current = conv.id == state.convId,
                                            running = state.isRunning(conv.id),
                                            onClick = { state.openConversation(conv); onClose() },
                                            onLongPress = { sheetConv = conv }
                                        )
                                    }
                                }
                            }
                        }
                }
                    }

                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 14.dp)
                            .clip(RoundedCornerShape(14.dp)).background(p.accent)
                            .bloomClickable(pressedScale = 0.97f) { state.newChat(); onClose() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(ImageVector.vectorResource(R.drawable.ic_bloom_plus), contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Chat baru", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }
    }

    if (open) BackHandler { onClose() }

    val sheet = sheetConv
    if (sheet != null) {
        ModalBottomSheet(
            onDismissRequest = { sheetConv = null },
            containerColor = p.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            dragHandle = { BloomSheetHandle() }
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                Text(
                    sheet.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.ink,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, letterSpacing = (-0.3).sp
                )
                Spacer(Modifier.height(3.dp))
                Text(state.providerName(sheet.providerId) + " · " + sheet.messages.size + " pesan", fontSize = 12.sp, color = p.muted)
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = p.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, p.hair),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SheetAction(R.drawable.ic_bloom_info, "Info percakapan", showDivider = true) { infoConv = sheet; sheetConv = null }
                        SheetAction(R.drawable.ic_bloom_edit, "Edit nama", showDivider = true) { editConv = sheet; editName = sheet.title; sheetConv = null }
                        SheetAction(
                            R.drawable.ic_bloom_pin,
                            if (sheet.pinned) "Lepas pin" else "Pin ke atas",
                            showDivider = true
                        ) { state.togglePin(sheet); sheetConv = null }
                        SheetAction(R.drawable.ic_bloom_trash, "Hapus", danger = true) { pendingDelete = sheet; sheetConv = null }
                    }
                }
            }
        }
    }

    val edit = editConv
    if (edit != null) {
        AlertDialog(
            onDismissRequest = { editConv = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = p.surface,
            title = { Text("Edit nama percakapan", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
            text = {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("Nama percakapan", fontSize = 14.sp, color = p.muted) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.renameConversation(edit, editName)
                    editConv = null
                }) { Text("Simpan", color = p.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { editConv = null }) { Text("Batal", color = p.muted) } }
        )
    }

    val info = infoConv
    if (info != null) {
        AlertDialog(
            onDismissRequest = { infoConv = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = p.surface,
            title = { Text("Info percakapan", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
            text = {
                Column {
                    InfoRow("Nama", info.title)
                    InfoRow("Provider", state.providerName(info.providerId))
                    InfoRow("Model", info.model.ifBlank { "—" })
                    InfoRow("Pesan", info.messages.size.toString())
                    InfoRow("Diperbarui", formatFullDate(info.updatedAt))
                }
            },
            confirmButton = { TextButton(onClick = { infoConv = null }) { Text("Tutup", color = p.accent) } }
        )
    }

    val target = pendingDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = p.surface,
            title = { Text("Hapus percakapan?", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
            text = { Text("Percakapan \"" + target.title + "\" akan dihapus permanen dari perangkat ini.", fontSize = 14.5.sp, lineHeight = 21.sp, color = p.ink2) },
            confirmButton = {
                TextButton(onClick = { state.deleteConversation(target); pendingDelete = null }) {
                    Text("Hapus", color = p.err, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Batal", color = p.muted) } }
        )
    }
}

@Composable
private fun DrawerRow(
    conv: Conversation,
    current: Boolean,
    running: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val p = ai()
    val bg by animateColorAsState(
        if (current) p.fill else Color.Transparent,
        tween(220), label = "rowBg"
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(bg)
            .bloomCombinedClickable(pressedScale = 0.98f, onLongClick = onLongPress, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            conv.title, fontSize = 14.5.sp,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
            color = p.ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (running) {
            Spacer(Modifier.width(8.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                color = p.accent,
                strokeWidth = 1.6.dp
            )
        }
        if (conv.pinned) {
            Spacer(Modifier.width(8.dp))
            Icon(ImageVector.vectorResource(R.drawable.ic_bloom_pin), contentDescription = "Disematkan", tint = p.muted, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun SheetAction(
    iconRes: Int,
    label: String,
    danger: Boolean = false,
    showDivider: Boolean = false,
    onClick: () -> Unit
) {
    val p = ai()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        if (pressed) (if (danger) p.errBg else p.fill) else Color.Transparent,
        tween(140),
        label = "sheetActionBg"
    )
    val fg by animateColorAsState(
        when {
            danger -> p.err
            pressed -> p.accent
            else -> p.ink2
        },
        tween(140),
        label = "sheetActionTint"
    )
    val scale = rememberBloomPress(interaction, 0.98f)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
                .background(bg)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(ImageVector.vectorResource(iconRes), contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(13.dp))
            Text(
                label,
                fontSize = 14.5.sp,
                fontWeight = if (danger) FontWeight.SemiBold else FontWeight.Medium,
                color = if (danger) p.err else p.ink
            )
        }
        if (showDivider) HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 45.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val p = ai()
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text(label, fontSize = 12.5.sp, color = p.muted, modifier = Modifier.width(82.dp))
        Text(value, fontSize = 13.sp, lineHeight = 19.sp, color = p.ink, modifier = Modifier.weight(1f))
    }
}

private fun formatFullDate(ts: Long): String {
    if (ts <= 0L) return "—"
    return SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(ts))
}
