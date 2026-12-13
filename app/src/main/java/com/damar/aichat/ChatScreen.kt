package com.damar.aichat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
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
    val p = ai()
    var showModels by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val last = state.messages.lastOrNull()

    LaunchedEffect(state.messages.size, last?.content?.length) {
        if (state.messages.isNotEmpty()) {
            val visible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (visible >= state.messages.size - 2) {
                listState.scrollToItem(state.messages.size - 1)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(p.bg)) {
        ChatHeader(
            state = state,
            onModels = { showModels = true },
            onHistory = { state.go("history") },
            onSettings = { state.go("settings") }
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.messages.isEmpty()) {
                EmptyState(state = state, onSuggestion = { state.sendText(it) })
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        MessageItem(
                            msg = msg,
                            providerName = Providers.byId(msg.providerId.ifBlank { state.providerId }).name,
                            isStreamingLast = state.streaming && msg.id == last?.id && msg.role == "assistant",
                            showRegen = msg.id == last?.id && msg.role == "assistant" && !state.streaming,
                            onRegen = { state.regenerate() },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }

        Composer(state = state)
    }

    if (showModels) ModelPickerDialog(state = state, onDismiss = { showModels = false })

    if (state.showKeyDialog) {
        AlertDialog(
            onDismissRequest = { state.dismissKeyDialog() },
            shape = RoundedCornerShape(22.dp),
            containerColor = p.surface,
            title = { Text("API key belum diisi", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
            text = { Text("Provider " + state.provider().name + " butuh API key. Isi dulu di Pengaturan.", fontSize = 14.5.sp, lineHeight = 21.sp, color = p.ink2) },
            confirmButton = {
                TextButton(onClick = { state.dismissKeyDialog(); state.go("settings") }) { Text("Buka Pengaturan", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { state.dismissKeyDialog() }) { Text("Nanti", color = p.muted) }
            }
        )
    }
}

@Composable
private fun ChatHeader(state: ChatState, onModels: () -> Unit, onHistory: () -> Unit, onSettings: () -> Unit) {
    val p = ai()
    Surface(color = p.bg) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(Icons.Rounded.Menu, "Riwayat chat", onClick = onHistory)
            Row(
                Modifier.weight(1f).padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onModels)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    state.provider().name + " · " + state.model,
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(3.dp))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Pilih model", tint = p.muted, modifier = Modifier.size(18.dp))
            }
            CircleIconButton(Icons.Rounded.Add, "Chat baru", onClick = { state.newChat() })
            CircleIconButton(Icons.Rounded.Settings, "Pengaturan", onClick = onSettings)
        }
    }
}

private data class Suggestion(val title: String, val prompt: String)

@Composable
private fun EmptyState(state: ChatState, onSuggestion: (String) -> Unit) {
    val p = ai()
    val suggestions = listOf(
        Suggestion("Ringkas artikel panjang jadi 5 poin", "Ringkas artikel berikut jadi 5 poin penting."),
        Suggestion("Buat kode JavaScript hitung jumlah kata", "Buat kode JavaScript untuk menghitung jumlah kata dalam teks."),
        Suggestion("Draf email izin tidak masuk kerja", "Buatkan draf email izin tidak masuk kerja yang sopan."),
        Suggestion("5 ide konten untuk kedai kopi", "Beri 5 ide konten media sosial untuk kedai kopi kecil.")
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 12.dp)
    ) {
        Text("Halo, " + state.userNameTxt.ifBlank { "kamu" }, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = p.ink, letterSpacing = (-0.6).sp)
        Spacer(Modifier.height(6.dp))
        Text("Mau mulai dari mana hari ini?", fontSize = 15.5.sp, color = p.muted)

        if (state.provider().requiresKey && state.apiKey.isBlank()) {
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.accentSoft).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(p.surface), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Belum ada API key", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = p.accentInk)
                    Text("Atur dulu untuk mulai chat", fontSize = 12.sp, color = p.accentInk.copy(alpha = 0.75f))
                }
                TextButton(onClick = { state.go("settings") }) {
                    Text("Atur", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = p.accent)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("COBA MULAI DENGAN", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp, color = p.muted)
        Spacer(Modifier.height(10.dp))

        for (row in suggestions.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (s in row) {
                    SuggestionCard(s, Modifier.weight(1f)) { onSuggestion(s.prompt) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SuggestionCard(s: Suggestion, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = ai()
    Surface(
        color = p.surface,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, p.hair),
        modifier = modifier.height(102.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
    ) {
        Column(Modifier.fillMaxSize().padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(s.title, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = p.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text("↗", fontSize = 13.sp, color = p.accent, modifier = Modifier.align(Alignment.End))
        }
    }
}

@Composable
private fun Composer(state: ChatState) {
    val p = ai()
    val focus = LocalFocusManager.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor by animateColorAsState(if (focused) p.accent.copy(alpha = 0.55f) else p.hair, tween(180), label = "composerBorder")
    val canSend = state.draft.isNotBlank()

    Column(
        Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)
    ) {
        Text(
            "Jawaban dari AI bisa salah — periksa info penting.",
            fontSize = 11.sp, color = p.muted, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp)
        )
        Surface(
            color = p.surface,
            shape = RoundedCornerShape(28.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth().shadow(if (p.dark) 0.dp else 12.dp, RoundedCornerShape(28.dp), clip = false)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                CircleIconButton(Icons.Rounded.Add, "Chat baru", onClick = { state.newChat() }, size = 36.dp)
                Spacer(Modifier.width(4.dp))
                Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    if (state.draft.isEmpty()) {
                        Text(
                            if (state.streaming) "Menunggu jawaban…" else "Tanya apa saja…",
                            fontSize = 15.5.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = state.draft,
                        onValueChange = { state.onDraft(it) },
                        textStyle = TextStyle(color = p.ink, fontSize = 15.5.sp, lineHeight = 22.sp),
                        cursorBrush = SolidColor(p.accent),
                        maxLines = 6,
                        interactionSource = interaction,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = {
                            if (canSend) {
                                focus.clearFocus()
                                state.sendText(state.draft)
                            }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(6.dp))
                SendButton(
                    enabled = canSend || state.streaming,
                    streaming = state.streaming,
                    onClick = {
                        if (state.streaming) {
                            state.stopStreaming()
                        } else if (canSend) {
                            focus.clearFocus()
                            state.sendText(state.draft)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun ModelPickerDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Pilih model", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                for (prov in Providers.list) {
                    item(key = "h_" + prov.id) {
                        Text(
                            prov.name.uppercase(),
                            fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp,
                            color = p.muted, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp)
                        )
                    }
                    items(prov.models, key = { "m_" + prov.id + "_" + it }) { m ->
                        val selected = prov.id == state.providerId && m == state.model
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (selected) p.accentSoft else p.surface)
                                .clickable { state.selectModel(prov.id, m); onDismiss() }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                m, fontSize = 14.5.sp, color = if (selected) p.accentInk else p.ink,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup", color = p.muted) } }
    )
}
