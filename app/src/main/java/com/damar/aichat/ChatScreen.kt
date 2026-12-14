package com.damar.aichat

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
    var drawerOpen by remember { mutableStateOf(false) }
    var artifact by remember { mutableStateOf<Pair<Piece, String>?>(null) }
    val listState = rememberLazyListState()
    val last = state.messages.lastOrNull()

    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            follow = false
        } else {
            val info = listState.layoutInfo
            val lv = info.visibleItemsInfo.lastOrNull()
            if (lv != null && lv.index >= state.messages.size - 1 &&
                lv.offset + lv.size <= info.viewportEndOffset + 8
            ) follow = true
        }
    }
    LaunchedEffect(state.streaming) {
        if (state.streaming) follow = true
    }
    LaunchedEffect(state.messages.size, last?.content?.length) {
        if (follow && state.messages.isNotEmpty()) {
            listState.scrollToItem(state.messages.size - 1, 100000)
        }
    }

    Column(
        Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) {
            detectTapGestures(onTap = { state.clearSelection() })
        }
    ) {
        ChatHeader(
            state = state,
            onModels = { showModels = true },
            onHistory = { drawerOpen = true },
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        Column(Modifier.animateItem()) {
                        MessageItem(
                            msg = msg,
                            state = state,
                            isStreamingLast = state.streaming && msg.id == last?.id && msg.role == "assistant",
                            showRegen = msg.id == last?.id && msg.role == "assistant" && !state.streaming,
                            onRegen = { state.regenerate() },
                            onEdit = { state.startEdit(msg) },
                            onRevert = { state.revertTo(msg) },
                            onRegenerateAt = { state.regenerateAt(msg.id) },
                            onOpenArtifact = { pc, id -> artifact = Pair(pc, id) },
                            modifier = Modifier
                        )
                        }
                    }
                }
            }
        }

        Composer(state = state)
    }

    if (showModels) ModelPickerDialog(state = state, onDismiss = { showModels = false })

    val art = artifact
    if (art != null) {
        ArtifactDialog(piece = art.first, msgId = art.second, state = state, onDismiss = { artifact = null })
    }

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

    if (state.setupPrompt) SetupPromptDialog(state)

    HistoryDrawer(
        open = drawerOpen,
        onClose = { drawerOpen = false },
        state = state
    )
}

@Composable
private fun SetupPromptDialog(state: ChatState) {
    val p = ai()
    var dontShow by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { state.dismissSetupPrompt(false) },
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Atur AI dulu", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text(
                    "Belum ada API key atau model yang dipilih. Isi di Pengaturan agar AI bisa menjawab.",
                    fontSize = 14.5.sp, lineHeight = 21.sp, color = p.ink2
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { dontShow = !dontShow }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))
                            .background(if (dontShow) p.accent else p.fill),
                        contentAlignment = Alignment.Center
                    ) {
                        if (dontShow) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                    Spacer(Modifier.width(9.dp))
                    Text("Jangan tampilkan lagi", fontSize = 13.5.sp, color = p.ink2)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.dismissSetupPrompt(dontShow); state.openSetup() }) {
                Text("Set up AI", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { state.dismissSetupPrompt(dontShow) }) { Text("Nanti", color = p.muted) }
        }
    )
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun Composer(state: ChatState) {
    val p = ai()
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor by animateColorAsState(if (focused) p.accent.copy(alpha = 0.55f) else p.hair, tween(180), label = "composerBorder")
    val canSend = state.draft.isNotBlank() || state.attachments.isNotEmpty()
    var showAttach by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun ingest(uri: Uri) {
        Attachments.load(context, uri) { att, err ->
            if (att != null) state.addAttachment(att)
            else if (!err.isNullOrBlank()) Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) ingest(u)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) ingest(uri)
    }
    val pickDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) ingest(uri)
    }

    Column(
        Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)
    ) {
        Text(
            "Jawaban dari AI bisa salah — periksa info penting.",
            fontSize = 11.sp, color = p.muted, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp)
        )
        if (state.editId != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mengedit pesan", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = p.accent)
                Spacer(Modifier.weight(1f))
                Text(
                    "Batal",
                    fontSize = 11.5.sp, color = p.muted,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { state.cancelEdit() }.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Surface(
            color = p.surface,
            shape = RoundedCornerShape(28.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth().shadow(if (p.dark) 0.dp else 12.dp, RoundedCornerShape(28.dp), clip = false)
        ) {
            Column {
                if (state.attachments.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, top = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (att in state.attachments) {
                            AttachPreview(att) { state.removeAttachment(att.id) }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .combinedClickable(
                            onClick = { showAttach = true },
                            onLongClick = { state.newChat() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Add, contentDescription = "Lampirkan foto atau file",
                        tint = p.ink, modifier = Modifier.size(21.dp)
                    )
                }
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

    if (showAttach) {
        AttachSheet(
            onDismiss = { showAttach = false },
            onCamera = {
                showAttach = false
                val u = Attachments.cameraUri(context)
                cameraUri = u
                takePicture.launch(u)
            },
            onGallery = {
                showAttach = false
                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDocument = {
                showAttach = false
                pickDoc.launch(arrayOf("text/*", "application/json", "application/xml", "application/javascript", "application/pdf"))
            }
        )
    }
}

@Composable
private fun AttachPreview(att: Attachment, onRemove: () -> Unit) {
    val p = ai()
    if (att.isImage) {
        val bmp = remember(att.id) { attachmentThumb(att, 240) }
        var preview by remember(att.id) { mutableStateOf(false) }
        Box(Modifier.size(56.dp)) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(p.fill)
                    .clickable { preview = true },
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = att.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.Image, contentDescription = null, tint = p.muted, modifier = Modifier.size(20.dp))
                }
            }
            Box(
                Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(p.ink.copy(alpha = 0.72f))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Hapus lampiran", tint = Color.White, modifier = Modifier.size(11.dp))
            }
        }
        if (preview) {
            val full = remember(att.id) { attachmentImage(att) } ?: bmp
            if (full != null) ImagePreviewDialog(full, att.name) { preview = false }
        }
    } else {
        Row(
            Modifier.height(34.dp).clip(RoundedCornerShape(10.dp)).background(p.fill)
                .padding(start = 9.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Description, contentDescription = null, tint = p.muted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                att.name, fontSize = 12.sp, color = p.ink2,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp)
            )
            Spacer(Modifier.width(2.dp))
            Box(
                Modifier.size(24.dp).clip(CircleShape).clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Hapus lampiran", tint = p.muted, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachSheet(
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onDocument: () -> Unit
) {
    val p = ai()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp)
        ) {
            Text("Lampirkan", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Foto dikirim ke model sebagai gambar. File teks dibaca dan disisipkan ke pesan.",
                fontSize = 12.5.sp, lineHeight = 18.sp, color = p.muted
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachOption("Kamera", Icons.Rounded.CameraAlt, Modifier.weight(1f), onCamera)
                AttachOption("Galeri", Icons.Rounded.PhotoLibrary, Modifier.weight(1f), onGallery)
                AttachOption("Dokumen", Icons.Rounded.Description, Modifier.weight(1f), onDocument)
            }
        }
    }
}

@Composable
private fun AttachOption(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = ai()
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(p.fill)
            .clickable(onClick = onClick).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(p.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = p.accent, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
            Text("Model", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink)
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                for (prov in state.providers()) {
                    val vis = prov.visibleModels()
                    if (vis.isEmpty()) continue
                    item(key = "h_" + prov.id) {
                        Text(
                            prov.name.uppercase(),
                            fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp,
                            color = p.muted, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp)
                        )
                    }
                    items(vis, key = { "m_" + prov.id + "_" + it.name }) { m ->
                        val selected = prov.id == state.providerId && m.name == state.model
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (selected) p.accentSoft else p.surface)
                                .clickable { state.selectModel(prov.id, m.name); onDismiss() }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                m.name, fontSize = 14.5.sp, color = if (selected) p.accentInk else p.ink,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("TINGKAT PENALARAN", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp, color = p.muted)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LevelChip("Rendah", state.thinkingLevel == "low", Modifier.weight(1f)) { state.setThinking("low") }
                LevelChip("Sedang", state.thinkingLevel == "medium", Modifier.weight(1f)) { state.setThinking("medium") }
                LevelChip("Tinggi", state.thinkingLevel == "high", Modifier.weight(1f)) { state.setThinking("high") }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onDismiss(); state.go("settings") }) {
                    Text("Atur provider", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = p.accent)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Tutup", color = p.muted) }
            }
        }
    }
}

@Composable
private fun LevelChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = ai()
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(50))
            .background(if (selected) p.accent else p.fill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else p.ink2
        )
    }
}
