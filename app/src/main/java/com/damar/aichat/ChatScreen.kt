package com.damar.aichat

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ChatScreen(state: ChatState) {
    var showModels by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val lastSize = state.messages.size
    val lastContent = state.messages.lastOrNull()?.content?.length ?: 0

    LaunchedEffect(lastSize, lastContent) {
        if (state.messages.isNotEmpty() && state.streaming) {
            val visible = listState.layoutInfo.visibleItemsInfo
            val lastVisible = visible.lastOrNull()?.index ?: 0
            if (lastVisible >= state.messages.size - 2) {
                listState.scrollToItem(state.messages.size - 1, Int.MAX_VALUE / 2)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChatHeader(
            state = state,
            onHistory = { showHistory = true },
            onModels = { showModels = true }
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.messages.isEmpty()) {
                EmptyState(state)
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        MessageItem(
                            msg = msg,
                            providerName = Providers.byId(
                                msg.providerId.ifBlank { state.providerId }
                            ).name,
                            isStreamingLast = state.streaming && msg.id == state.messages.lastOrNull()?.id && msg.role == "assistant",
                            showRegen = msg.id == state.messages.lastOrNull()?.id && msg.role == "assistant" && !state.streaming,
                            onRegen = { state.regenerate() },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }

        Composer(
            state = state,
            onOpenSettings = { state.go("settings") }
        )
    }

    if (showModels) ModelPickerDialog(state) { showModels = false }
    if (showHistory) HistorySheet(state) { showHistory = false }

    if (state.showKeyDialog) {
        AlertDialog(
            onDismissRequest = { state.dismissKeyDialog() },
            shape = RoundedCornerShape(22.dp),
            title = { Text("API key belum diisi", fontWeight = FontWeight.Bold) },
            text = { Text("Provider " + state.provider().name + " membutuhkan API key. Isi dulu di Pengaturan.") },
            confirmButton = {
                TextButton(onClick = { state.dismissKeyDialog(); state.go("settings") }) { Text("Buka Pengaturan") }
            },
            dismissButton = {
                TextButton(onClick = { state.dismissKeyDialog() }) { Text("Nanti") }
            }
        )
    }
}

@Composable
private fun ChatHeader(state: ChatState, onHistory: () -> Unit, onModels: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(Icons.Filled.Menu, "Riwayat chat", onHistory)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable(onClick = onModels)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(7.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            state.model.ifBlank { "Pilih model" },
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(2.dp))
                CircleIconButton(Icons.Filled.Add, "Chat baru", onClick = { state.newChat() })
                CircleIconButton(Icons.Filled.Settings, "Pengaturan", onClick = { state.go("settings") })
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)))
    }
}

@Composable
private fun Composer(state: ChatState, onOpenSettings: () -> Unit) {
    var fieldHasFocus by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val streaming = state.streaming
    val canSend = state.draft.isNotBlank()

    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
    ) {
        if (state.streaming && state.draft.isNotBlank()) {
            DismissibleHint("Jawaban sedang ditulis. Tunggu atau hentikan dulu.") { state.stopStreaming() }
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
                .border(
                    width = if (fieldHasFocus) 1.5.dp else 1.dp,
                    color = if (fieldHasFocus) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(24.dp)
                )
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    if (state.draft.isEmpty()) {
                        Text(
                            if (streaming) "Menunggu jawaban…" else "Tanya apa saja…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            fontSize = 16.sp
                        )
                    }
                    BasicTextField(
                        value = state.draft,
                        onValueChange = { state.onDraft(it) },
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp, lineHeight = 23.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 6,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (canSend && !streaming) {
                                    focus.clearFocus()
                                    state.sendText(state.draft)
                                }
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                SendButton(
                    enabled = canSend || streaming,
                    streaming = streaming,
                    onClick = {
                        if (streaming) {
                            state.stopStreaming()
                        } else if (canSend) {
                            focus.clearFocus()
                            state.sendText(state.draft)
                        }
                    }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                state.provider().name + " · " + state.model,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (state.provider().requiresKey && state.apiKey.isBlank()) {
                TextButton(
                    onClick = onOpenSettings,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Isi API key", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun DismissibleHint(text: String, onAction: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction) { Text("Hentikan", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
fun EmptyState(state: ChatState) {
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val name = state.userNameTxt.ifBlank { "kamu" }
    val suggestions = listOf(
        "Jelaskan cara kerja streaming jawaban AI",
        "Tulis contoh kode JavaScript untuk menghitung jumlah kata",
        "Buatkan draf email izin tidak masuk kerja yang sopan",
        "Beri 5 ide konten media sosial untuk kedai kopi kecil"
    )
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(28.dp))
        Text(
            "Halo, $name.",
            fontSize = 30.sp, fontWeight = FontWeight.Bold, color = ink, lineHeight = 38.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Tanya apa saja. Jawaban dikirim langsung ke provider pilihanmu dengan API key milikmu.",
            fontSize = 15.sp, color = muted, lineHeight = 22.sp
        )
        Spacer(Modifier.height(24.dp))

        if (state.provider().requiresKey && state.apiKey.isBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Belum ada API key", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ink)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        state.provider().name + " memerlukan key. Key disimpan terenkripsi di perangkat ini dan hanya dikirim ke provider.",
                        fontSize = 13.sp, color = muted, lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { state.go("settings") },
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                    ) { Text("Atur sekarang", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        Text("Coba mulai dengan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = muted, letterSpacing = 0.4.sp)
        Spacer(Modifier.height(10.dp))
        suggestions.forEach { s ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 9.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { state.sendText(s) }
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(s, fontSize = 14.5.sp, color = ink, lineHeight = 20.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "Jawaban dari AI bisa salah. Periksa ulang informasi penting.",
            fontSize = 11.5.sp, color = muted, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun ModelPickerDialog(state: ChatState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Pilih model", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                Providers.list.forEach { p ->
                    item(key = "h_" + p.id) {
                        Text(
                            p.name, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                        )
                    }
                    items(p.models, key = { "m_" + p.id + "_" + it }) { m ->
                        val selected = p.id == state.providerId && m == state.model
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface)
                                .clickable {
                                    state.selectModel(p.id, m)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                m, fontSize = 14.5.sp, color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}