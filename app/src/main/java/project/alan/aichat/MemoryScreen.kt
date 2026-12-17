package project.alan.aichat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Layar "Memori" di Pengaturan: kelola memori inti (core_memory) dan catatan sesi
 * (session_notes) secara manual. Semua data lokal di SQLite perangkat.
 */
@Composable
fun MemoryScreen(state: ChatState) {
    val p = ai()
    BackHandler { state.go("settings") }
    var query by remember { mutableStateOf("") }
    var coreEdit by remember { mutableStateOf<CoreEntry?>(null) }
    var coreNew by remember { mutableStateOf(false) }
    var noteEdit by remember { mutableStateOf<MemoryNote?>(null) }
    var noteNew by remember { mutableStateOf(false) }

    val version = state.memoryVersion
    val core = remember(version) { state.memoryCore() }
    val notes = remember(version, query) { state.memoryNotes(query, 200) }
    val totalNotes = remember(version) { state.memoryNoteCount() }

    Column(Modifier.fillMaxSize().background(p.bg2)) {
        ScreenHeader("Memori", onBack = { state.go("settings") })
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp)
        ) {
            item {
                SectionLabel("Memori inti")
                Text(
                    "Fakta permanen tentang kamu. Selalu dimasukkan ke system prompt di awal obrolan. Total dibatasi 1000 karakter agar hemat token.",
                    fontSize = 12.5.sp, lineHeight = 18.sp, color = p.muted,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
                )
                GroupCard {
                    if (core.isEmpty()) {
                        Text(
                            "Belum ada memori inti. AI akan mengisinya saat menemukan fakta permanen tentang kamu, atau tambah manual.",
                            fontSize = 13.5.sp, lineHeight = 20.sp, color = p.muted,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        for ((i, e) in core.withIndex()) {
                            if (i > 0) {
                                androidx.compose.material3.HorizontalDivider(
                                    color = p.hair,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                            CoreRow(
                                entry = e,
                                onEdit = { coreEdit = e },
                                onDelete = { state.deleteMemoryCore(e.key) }
                            )
                        }
                    }
                    androidx.compose.material3.HorizontalDivider(color = p.hair, modifier = Modifier.padding(horizontal = 14.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Tambah fakta",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.accent,
                            modifier = Modifier.weight(1f)
                        )
                        ActionText("+ Baru") { coreNew = true }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                SectionLabel("Catatan sesi")
                Text(
                    "Catatan proyek, keputusan, atau hal yang kamu minta diingat. Tidak dimuat semua ke prompt; AI mencarinya saat relevan.",
                    fontSize = 12.5.sp, lineHeight = 18.sp, color = p.muted,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
                )
                AiTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Cari judul, isi, atau tag…",
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Total " + totalNotes + " catatan" + (if (query.isNotBlank()) " · " + notes.size + " cocok" else ""),
                        fontSize = 12.sp, color = p.muted, modifier = Modifier.weight(1f)
                    )
                    ActionText("+ Catatan baru") { noteNew = true }
                }
                Spacer(Modifier.height(4.dp))
            }

            if (notes.isEmpty()) {
                item {
                    GroupCard {
                        Text(
                            if (totalNotes == 0) "Belum ada catatan tersimpan."
                            else "Tidak ada catatan yang cocok dengan pencarian.",
                            fontSize = 13.5.sp, color = p.muted, modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(notes, key = { it.id }) { n ->
                    NoteCard(
                        note = n,
                        onEdit = { noteEdit = n },
                        onDelete = { state.deleteMemoryNote(n.id) }
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }

    if (coreNew || coreEdit != null) {
        val editing = coreEdit
        CoreDialog(
            initial = editing,
            onDismiss = { coreNew = false; coreEdit = null },
            onSave = { k, c ->
                state.saveMemoryCore(k, c)
                coreNew = false; coreEdit = null
            },
            onDelete = {
                editing?.let { state.deleteMemoryCore(it.key) }
                coreNew = false; coreEdit = null
            }
        )
    }
    if (noteNew || noteEdit != null) {
        val editing = noteEdit
        NoteDialog(
            initial = editing,
            onDismiss = { noteNew = false; noteEdit = null },
            onSave = { t, c, tg ->
                state.saveMemoryNote(editing?.id, t, c, tg)
                noteNew = false; noteEdit = null
            },
            onDelete = {
                editing?.let { state.deleteMemoryNote(it.id) }
                noteNew = false; noteEdit = null
            }
        )
    }
}

@Composable
private fun CoreRow(entry: CoreEntry, onEdit: () -> Unit, onDelete: () -> Unit) {
    val p = ai()
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(entry.key, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink, modifier = Modifier.weight(1f))
            ActionText("Ubah", onEdit)
            Spacer(Modifier.height(0.dp))
            Text("  ·  ", fontSize = 12.sp, color = p.muted)
            Text("Hapus", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = p.err, modifier = Modifier.padding(start = 6.dp).bloomClickable(pressedScale = 0.97f, onClick = onDelete))
        }
        Spacer(Modifier.height(3.dp))
        Text(entry.content, fontSize = 13.5.sp, lineHeight = 19.sp, color = p.ink2)
    }
}

@Composable
private fun NoteCard(note: MemoryNote, onEdit: () -> Unit, onDelete: () -> Unit) {
    val p = ai()
    val df = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id")) }
    GroupCard {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(note.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink, modifier = Modifier.weight(1f))
                Text("#" + note.id, fontSize = 11.5.sp, color = p.muted)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "Diperbarui " + df.format(Date(note.updatedAt)) + (if (note.tags.isNotBlank()) " · " + note.tags else ""),
                fontSize = 11.5.sp, color = p.muted
            )
            if (note.content.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    if (note.content.length > 420) note.content.take(420) + "…" else note.content,
                    fontSize = 13.5.sp, lineHeight = 20.sp, color = p.ink2
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                ActionText("Ubah", onEdit)
                Text("  ·  ", fontSize = 12.sp, color = p.muted)
                Text(
                    "Hapus", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = p.err,
                    modifier = Modifier.padding(start = 6.dp).bloomClickable(pressedScale = 0.97f, onClick = onDelete)
                )
            }
        }
    }
}

@Composable
private fun CoreDialog(
    initial: CoreEntry?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: () -> Unit
) {
    val p = ai()
    var key by remember { mutableStateOf(initial?.key ?: "") }
    var content by remember { mutableStateOf(initial?.content ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text(if (initial == null) "Tambah memori inti" else "Ubah memori inti", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text("Fakta permanen tentang dirimu. Total semua entri dibatasi 1000 karakter di system prompt.", fontSize = 13.sp, lineHeight = 19.sp, color = p.muted)
                Spacer(Modifier.height(10.dp))
                AiTextField(
                    value = key, onValueChange = { key = it },
                    placeholder = "Kunci, mis. nama / bahasa / preferensi", singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                AiTextField(
                    value = content, onValueChange = { content = it },
                    placeholder = "Isi fakta yang ringkas", singleLine = false, minLines = 3, maxLines = 6
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = key.isNotBlank() && content.isNotBlank(),
                onClick = { onSave(key, content) }
            ) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (initial != null) {
                    TextButton(onClick = onDelete) { Text("Hapus", color = p.err) }
                }
                TextButton(onClick = onDismiss) { Text("Batal", color = p.muted) }
            }
        }
    )
}

@Composable
private fun NoteDialog(
    initial: MemoryNote?,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onDelete: () -> Unit
) {
    val p = ai()
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var content by remember { mutableStateOf(initial?.content ?: "") }
    var tags by remember { mutableStateOf(initial?.tags ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text(if (initial == null) "Catatan baru" else "Ubah catatan", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                AiTextField(
                    value = title, onValueChange = { title = it },
                    placeholder = "Judul singkat", singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                AiTextField(
                    value = content, onValueChange = { content = it },
                    placeholder = "Isi catatan", singleLine = false, minLines = 3, maxLines = 7
                )
                Spacer(Modifier.height(8.dp))
                AiTextField(
                    value = tags, onValueChange = { tags = it },
                    placeholder = "Tag dipisah koma (opsional)", singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && content.isNotBlank(),
                onClick = { onSave(title, content, tags) }
            ) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (initial != null) {
                    TextButton(onClick = onDelete) { Text("Hapus", color = p.err) }
                }
                TextButton(onClick = onDismiss) { Text("Batal", color = p.muted) }
            }
        }
    )
}
