package com.damar.aichat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HistoryDrawer(open: Boolean, onClose: () -> Unit, state: ChatState) {
    val p = ai()
    val width = 300.dp
    val slide by animateDpAsState(
        targetValue = if (open) 0.dp else -width,
        animationSpec = tween(if (open) 260 else 180, easing = if (open) FastOutSlowInEasing else LinearOutSlowInEasing),
        label = "drawer"
    )
    val scrim by animateFloatAsState(if (open) 1f else 0f, tween(if (open) 260 else 180), label = "scrim")
    var pendingDelete by remember { mutableStateOf<Conversation?>(null) }

    if (open || scrim > 0.01f) {
        Box(Modifier.fillMaxSize().zIndex(20f)) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f * scrim))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose
                    )
            )
            Surface(
                color = p.bg,
                modifier = Modifier.fillMaxHeight().width(width)
                    .offset { IntOffset(slide.roundToPx(), 0) }
            ) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Riwayat", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = p.ink)
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClose),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = p.muted, modifier = Modifier.size(17.dp))
                        }
                    }

                    if (state.conversations.isEmpty()) {
                        Column(
                            Modifier.weight(1f).fillMaxWidth().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                Modifier.size(52.dp).clip(CircleShape).background(p.fill),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = p.muted, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("Belum ada percakapan", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
                            Spacer(Modifier.height(3.dp))
                            Text("Chat yang kamu mulai muncul di sini.", fontSize = 12.sp, color = p.muted)
                        }
                    } else {
                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                        ) {
                            var lastGroup = ""
                            items(state.conversations, key = { it.id }) { conv ->
                                val group = dateGroup(conv.updatedAt)
                                val showLabel = group != lastGroup
                                lastGroup = group
                                if (showLabel) {
                                    Text(
                                        group,
                                        fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                                        color = p.muted,
                                        modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 6.dp)
                                    )
                                }
                                Column(Modifier.animateItem()) {
                                DrawerRow(
                                    conv = conv,
                                    current = conv.id == state.convId,
                                    providerName = state.providerName(conv.providerId),
                                    onOpen = { state.openConversation(conv); onClose() },
                                    onDelete = { pendingDelete = conv }
                                )
                                }
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 14.dp)
                            .clip(RoundedCornerShape(14.dp)).background(p.accent)
                            .clickable { state.newChat(); onClose() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Chat baru", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }
    }

    if (open) BackHandler { onClose() }

    val target = pendingDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = p.surface,
            title = { Text("Hapus percakapan?", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
            text = { Text("\"" + target.title + "\" akan dihapus permanen dari perangkat ini.", fontSize = 14.5.sp, lineHeight = 21.sp, color = p.ink2) },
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
private fun DrawerRow(conv: Conversation, current: Boolean, providerName: String, onOpen: () -> Unit, onDelete: () -> Unit) {
    val p = ai()
    val time = remember(conv.updatedAt) { formatRelativeDate(conv.updatedAt) }
    val bg by animateColorAsState(
        if (current) p.accentSoft else Color.Transparent,
        tween(220), label = "rowBg"
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onOpen)
            .padding(start = 6.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(3.dp).height(34.dp)
                .background(if (current) p.accent else Color.Transparent, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                conv.title, fontSize = 14.5.sp, fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                color = if (current) p.ink else p.ink2,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
            Text(
                providerName + " · " + conv.model,
                fontSize = 11.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(time, fontSize = 10.5.sp, color = p.muted)
        Box(
            Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = p.muted.copy(alpha = 0.55f), modifier = Modifier.size(14.dp))
        }
    }
}

private fun dateGroup(ts: Long): String {
    if (ts <= 0L) return "Sebelumnya"
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = ts }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return "Hari ini"
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val wasYesterday = yesterday.get(Calendar.YEAR) == then.get(Calendar.YEAR) && yesterday.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    if (wasYesterday) return "Kemarin"
    return SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(Date(ts))
}

private fun formatRelativeDate(ts: Long): String {
    if (ts <= 0L) return ""
    val locale = Locale("id", "ID")
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = ts }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return SimpleDateFormat("HH:mm", locale).format(Date(ts))
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val wasYesterday = yesterday.get(Calendar.YEAR) == then.get(Calendar.YEAR) && yesterday.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    if (wasYesterday) return "Kemarin"
    return SimpleDateFormat("d MMM", locale).format(Date(ts))
}
