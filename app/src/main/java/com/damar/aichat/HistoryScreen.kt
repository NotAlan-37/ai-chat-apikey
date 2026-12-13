package com.damar.aichat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(state: ChatState) {
    val p = ai()
    BackHandler { state.go("chat") }
    var pendingDelete by remember { mutableStateOf<Conversation?>(null) }

    Column(Modifier.fillMaxSize().background(p.bg)) {
        ScreenHeader("Riwayat", onBack = { state.go("chat") }) {
            Text(
                state.conversations.size.toString() + " chat",
                fontSize = 12.sp, color = p.muted,
                modifier = Modifier.padding(end = 14.dp)
            )
        }

        if (state.conversations.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(Modifier.size(64.dp).background(p.fill, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = p.muted, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text("Belum ada percakapan", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
                Spacer(Modifier.height(6.dp))
                Text("Chat yang kamu mulai akan muncul di sini.", fontSize = 13.5.sp, color = p.muted)
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.conversations, key = { it.id }) { conv ->
                        HistoryRow(
                            conv = conv,
                            current = conv.id == state.convId,
                            onOpen = { state.openConversation(conv) },
                            onDelete = { pendingDelete = conv },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
                Button(
                    onClick = { state.newChat() },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = Color.White),
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Chat baru", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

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
private fun HistoryRow(conv: Conversation, current: Boolean, onOpen: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val p = ai()
    val date = remember(conv.updatedAt) { formatRelativeDate(conv.updatedAt) }
    val provName = Providers.byId(conv.providerId).name
    Surface(
        color = if (current) p.accentSoft.copy(alpha = 0.45f) else p.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (current) p.accent.copy(alpha = 0.35f) else p.hair),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen)
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 13.dp, bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(if (current) p.accent else p.fill2, CircleShape))
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(conv.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(
                    provName + " · " + conv.model + " · " + conv.messages.size + " pesan",
                    fontSize = 12.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(date, fontSize = 11.5.sp, color = p.muted)
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onDelete), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Delete, contentDescription = "Hapus percakapan", tint = p.muted.copy(alpha = 0.75f), modifier = Modifier.size(16.dp))
            }
        }
    }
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
