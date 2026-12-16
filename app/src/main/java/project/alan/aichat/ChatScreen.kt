package project.alan.aichat

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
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
    var artifact by remember { mutableStateOf<Pair<Piece, String>?>(null) }
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    val last = state.messages.lastOrNull()
    // Item 0 stays at the bottom as it grows. Only jump for a new message/session.
    LaunchedEffect(state.convId, last?.id) {
        if (last != null) listState.scrollToItem(0)
    }

    Column(
        Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) {
            detectTapGestures(onTap = { focus.clearFocus() })
        }
    ) {
        ChatHeader(
            state = state,
            onModels = { showModels = true },
            onHistory = { state.openDrawer() },
            onSettings = { state.go("settings") }
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.messages.isEmpty()) {
                EmptyState(state = state, onSuggestion = { state.sendText(it) })
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.align(Alignment.Center).widthIn(max = 768.dp).fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Top)
                ) {
                    items(state.messages.asReversed(), key = { it.id }) { msg ->
                        EnteringMessage {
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

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Composer(state = state)
        }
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
        open = state.drawerOpen,
        onClose = { state.closeDrawer() },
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
                val checkBg by animateColorAsState(if (dontShow) p.accent else p.fill, tween(160), label = "setupCheckBg")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).bloomClickable(pressedScale = 0.98f) { dontShow = !dontShow }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(checkBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (dontShow) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_bloom_check), contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                    }
                    Spacer(Modifier.width(9.dp))
                    Text("Jangan tampilkan lagi", fontSize = 13.5.sp, color = p.ink2)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.dismissSetupPrompt(dontShow); state.openSetup() }) {
                Text("Atur AI", fontWeight = FontWeight.SemiBold)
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
    Surface(color = p.bg.copy(alpha = 0.96f)) {
      Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 768.dp).fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(ImageVector.vectorResource(R.drawable.ic_bloom_menu), "Buka riwayat", size = 38.dp, onClick = onHistory)
            Row(
                Modifier.weight(1f).padding(horizontal = 2.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .bloomClickable(pressedScale = 0.98f, onClick = onModels)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BloomAvatar(size = 22.dp, animate = state.modelWorking(state.providerId, state.model))
                Spacer(Modifier.width(8.dp))
                Text(
                    state.model.ifBlank { state.provider().name },
                    fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(2.dp))
                Icon(ImageVector.vectorResource(R.drawable.ic_bloom_chevron_down), contentDescription = "Pilih model", tint = p.muted, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(0.15f))
            CircleIconButton(ImageVector.vectorResource(R.drawable.ic_bloom_plus), "Chat baru", size = 38.dp, onClick = { state.newChat() })
            CircleIconButton(ImageVector.vectorResource(R.drawable.ic_settings_bloom), "Pengaturan", size = 38.dp, onClick = onSettings)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.hair.copy(alpha = 0.7f)))
        }
      }
    }
}

private data class Suggestion(val title: String, val prompt: String)

@Composable
private fun EmptyState(state: ChatState, onSuggestion: (String) -> Unit) {
    val p = ai()
    val transition = rememberInfiniteTransition(label = "greet")
    val titleColor by transition.animateColor(
        initialValue = p.ink,
        targetValue = p.accent,
        animationSpec = infiniteRepeatable(tween(2800), RepeatMode.Reverse),
        label = "greetColor"
    )
    val suggestions = remember {
        listOf(
            Suggestion("Ringkas artikel panjang\njadi 5 poin", "Ringkas artikel berikut jadi 5 poin penting."),
            Suggestion("Buat kode JavaScript\nhitung jumlah kata", "Buat kode JavaScript untuk menghitung jumlah kata dalam teks."),
            Suggestion("Draf email izin\ntidak masuk kerja", "Buatkan draf email izin tidak masuk kerja yang sopan."),
            Suggestion("5 ide konten untuk\nkedai kopi", "Beri 5 ide konten media sosial untuk kedai kopi kecil.")
        )
    }
    Box(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
    Column(
        Modifier.widthIn(max = 768.dp).fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BloomBlob(Modifier.size(112.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            "Halo, " + state.userNameTxt.ifBlank { "kamu" },
            fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, fontFamily = AiFonts.display,
            color = titleColor, letterSpacing = (-0.75).sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text("Mau mulai dari mana hari ini?", fontSize = 15.sp, color = p.muted, textAlign = TextAlign.Center)

        if (state.provider().requiresKey && state.apiKey.isBlank()) {
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.accentSoft)
                    .bloomClickable(pressedScale = 0.98f) { state.go("settings") }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(p.surface), contentAlignment = Alignment.Center) {
                    Icon(ImageVector.vectorResource(R.drawable.ic_bloom_key), contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Belum ada API key", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.accentInk)
                    Text("Atur dulu untuk mulai chat", fontSize = 12.sp, color = p.accentInk.copy(alpha = 0.72f))
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(p.accent)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Atur", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        Text(
            "COBA MULAI DENGAN", fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.0.sp, color = p.muted, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        var i = 0
        for (row in suggestions.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (s in row) {
                    SuggestionCard(s, i, Modifier.weight(1f)) { onSuggestion(s.prompt) }
                    i++
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionCard(s: Suggestion, index: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = ai()
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(index) { delay(index * 45L); visible = true }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(380), label = "cardAlpha")
    val lift by animateFloatAsState(if (visible) 0f else 14f, tween(420), label = "cardLift")
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.955f else 1f, tween(120), label = "cardPress")
    val cardColor by animateColorAsState(if (pressed) p.accentSoft else p.surface, tween(160), label = "cardColor")
    Box(
        modifier.heightIn(min = 108.dp).graphicsLayer {
            this.alpha = alpha
            translationY = lift
            scaleX = scale
            scaleY = scale
        }.clip(RoundedCornerShape(18.dp)).background(cardColor)
            .border(1.dp, p.hair, RoundedCornerShape(18.dp))
            .clickable(interactionSource = press, indication = null, onClick = onClick),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 108.dp).padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(
                s.title, fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
                color = p.ink, maxLines = 3, overflow = TextOverflow.Ellipsis
            )
            Icon(
                ImageVector.vectorResource(R.drawable.ic_bloom_suggestion),
                contentDescription = null,
                tint = p.accent,
                modifier = Modifier.align(Alignment.End).size(18.dp)
            )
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
    val focusEase = remember { CubicBezierEasing(0.2f, 0f, 0f, 1f) }
    val borderColor by animateColorAsState(if (focused) p.accent else p.hair, tween(200, easing = focusEase), label = "composerBorder")
    val haloAlpha by animateFloatAsState(if (focused) 0.16f else 0f, tween(200, easing = focusEase), label = "composerHalo")
    val canSend = state.draft.isNotBlank() || state.attachments.isNotEmpty()
    val otherRunning = state.runningConvId != null && state.runningConvId != state.convId
    var showAttach by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val imeInsets = WindowInsets.ime
    val navInsets = WindowInsets.navigationBars
    val trayReveal by animateFloatAsState(if (showAttach) 1f else 0f, tween(250), label = "attachmentTray")
    val plusBg by animateColorAsState(if (showAttach) p.accentSoft else Color.Transparent, tween(180), label = "plusBg")
    LaunchedEffect(focused) { if (focused) showAttach = false }
    BackHandler(enabled = showAttach) { showAttach = false }

    fun ingest(uri: Uri) {
        val fromEpoch = state.epoch
        Attachments.load(context, uri) { att, err ->
            if (att != null) state.addAttachment(att, fromEpoch)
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
        Modifier.widthIn(max = 768.dp).fillMaxWidth().navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)
    ) {
        AnimatedVisibility(
            visible = otherRunning,
            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(16.dp))
                    .background(p.fill)
                    .bloomClickable(pressedScale = 0.98f) { state.openRunningConversation() }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(ImageVector.vectorResource(R.drawable.ic_bloom_chat), contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI masih menjawab di percakapan lain", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
                    Text("Ketuk untuk membuka dan menghentikannya", fontSize = 11.5.sp, color = p.muted)
                }
                Icon(ImageVector.vectorResource(R.drawable.ic_bloom_chevron_right), contentDescription = null, tint = p.muted, modifier = Modifier.size(16.dp))
            }
        }
        AnimatedVisibility(
            visible = state.editId != null,
            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mengedit pesan", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = p.accent)
                Spacer(Modifier.weight(1f))
                Text(
                    "Batal",
                    fontSize = 11.5.sp, color = p.muted,
                    modifier = Modifier.clip(RoundedCornerShape(50)).bloomClickable(pressedScale = 0.92f) { state.cancelEdit() }.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(29.dp))
                .background(p.accent.copy(alpha = haloAlpha))
                .padding(2.5.dp)
        ) {
        Surface(
            color = p.surface,
            shape = RoundedCornerShape(26.dp),
            border = androidx.compose.foundation.BorderStroke(if (focused) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier.fillMaxWidth().shadow(if (p.dark) 0.dp else 10.dp, RoundedCornerShape(26.dp), clip = false, ambientColor = Color(0x120F172A), spotColor = Color(0x120F172A))
        ) {
            Column {
                AnimatedVisibility(
                    visible = state.attachments.isNotEmpty(),
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(180))
                ) {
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
                    Modifier.size(36.dp).clip(CircleShape).background(plusBg)
                        .bloomClickable(pressedScale = 0.9f) {
                            val opening = !showAttach
                            if (opening) {
                                focus.clearFocus()
                                keyboard?.hide()
                            }
                            showAttach = opening
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        ImageVector.vectorResource(R.drawable.ic_bloom_plus),
                        contentDescription = if (showAttach) "Tutup lampiran" else "Lampirkan foto atau file",
                        tint = if (showAttach) p.accent else p.ink2, modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    if (state.draft.isEmpty()) {
                        Text(
                            if (state.streaming) "Menunggu jawaban…" else "Tanya apa saja…",
                            fontSize = 15.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = state.draft,
                        onValueChange = { state.onDraft(it) },
                        textStyle = TextStyle(color = p.ink, fontSize = 15.sp, lineHeight = 22.5.sp, fontFamily = AiFonts.body),
                        cursorBrush = SolidColor(p.accent),
                        maxLines = 6,
                        interactionSource = interaction,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = {
                            if (canSend && !otherRunning) {
                                focus.clearFocus()
                                state.sendText(state.draft)
                            }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(6.dp))
                SendButton(
                    enabled = (canSend && !otherRunning) || state.streaming,
                    streaming = state.streaming,
                    onClick = {
                        if (state.streaming) {
                            state.stopStreaming()
                        } else if (canSend && !otherRunning) {
                            focus.clearFocus()
                            state.sendText(state.draft)
                        }
                    }
                )
                }
            }
        }
        }

        // IME and tray share one slot. Their heights are never added together.
        Box(
            Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
                val child = measurable.measure(constraints.copy(minHeight = 0))
                val keyboardHeight = (imeInsets.getBottom(this) - navInsets.getBottom(this)).coerceAtLeast(0)
                val trayHeight = (child.height * trayReveal).toInt()
                val slotHeight = maxOf(keyboardHeight, trayHeight)
                    .coerceIn(constraints.minHeight, constraints.maxHeight)
                layout(child.width, slotHeight) {
                    child.placeRelative(0, slotHeight - child.height)
                }
            }
        ) {
            if (showAttach || trayReveal > 0f) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 8.dp)
                        .graphicsLayer {
                            alpha = trayReveal
                            translationY = (1f - trayReveal) * 24.dp.toPx()
                        },
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AttachOption("Kamera", ImageVector.vectorResource(R.drawable.ic_bloom_camera), Modifier.weight(1f)) {
                        showAttach = false
                        val u = Attachments.cameraUri(context)
                        cameraUri = u
                        takePicture.launch(u)
                    }
                    AttachOption("Album", ImageVector.vectorResource(R.drawable.ic_bloom_album), Modifier.weight(1f)) {
                        showAttach = false
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    AttachOption("Dokumen", ImageVector.vectorResource(R.drawable.ic_bloom_document), Modifier.weight(1f)) {
                        showAttach = false
                        pickDoc.launch(arrayOf("text/*", "application/json", "application/xml", "application/javascript", "application/pdf"))
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachPreview(att: Attachment, onRemove: () -> Unit) {
    val p = ai()
    if (att.isImage) {
        val bmp = remember(att.id) { attachmentThumb(att, 240) }
        var preview by remember(att.id) { mutableStateOf(false) }
        Box(Modifier.size(40.dp)) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(p.fill)
                    .bloomClickable(pressedScale = 0.94f) { preview = true },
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
                    Icon(ImageVector.vectorResource(R.drawable.ic_bloom_album), contentDescription = null, tint = p.muted, modifier = Modifier.size(20.dp))
                }
            }
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(19.dp).clip(CircleShape).background(p.ink.copy(alpha = 0.82f))
                    .bloomClickable(pressedScale = 0.8f, onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(ImageVector.vectorResource(R.drawable.ic_bloom_close), contentDescription = "Hapus lampiran", tint = Color.White, modifier = Modifier.size(11.dp))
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
            Icon(ImageVector.vectorResource(R.drawable.ic_bloom_document), contentDescription = null, tint = p.muted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                att.name, fontSize = 12.sp, color = p.ink2,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp)
            )
            Spacer(Modifier.width(2.dp))
            Box(
                Modifier.size(24.dp).clip(CircleShape).bloomClickable(pressedScale = 0.8f, onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(ImageVector.vectorResource(R.drawable.ic_bloom_close), contentDescription = "Hapus lampiran", tint = p.muted, modifier = Modifier.size(13.dp))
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
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { BloomSheetHandle() }
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp)
        ) {
            Text("Lampirkan", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Foto dikirim ke model sebagai gambar. Isi file teks dibaca lalu disisipkan ke pesan.",
                fontSize = 12.5.sp, lineHeight = 18.sp, color = p.muted
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachOption("Kamera", ImageVector.vectorResource(R.drawable.ic_bloom_camera), Modifier.weight(1f), onCamera)
                AttachOption("Album", ImageVector.vectorResource(R.drawable.ic_bloom_album), Modifier.weight(1f), onGallery)
                AttachOption("Dokumen", ImageVector.vectorResource(R.drawable.ic_bloom_document), Modifier.weight(1f), onDocument)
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) p.accentSoft else p.fill, tween(160), label = "attachBg")
    val scale = rememberBloomPress(interaction, 0.96f)
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(18.dp)).background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick).padding(vertical = 16.dp),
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ModelPickerDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { BloomSheetHandle() }
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Text(state.provider().name.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.0.sp, color = p.muted)
            Spacer(Modifier.height(3.dp))
            Text("Pilih model", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.ink, letterSpacing = (-0.3).sp)
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 330.dp)) {
                for (prov in state.providers()) {
                    val vis = prov.visibleModels()
                    if (vis.isEmpty()) continue
                    item(key = "h_" + prov.id) {
                        Text(
                            prov.name,
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = p.muted, modifier = Modifier.padding(top = 10.dp, bottom = 5.dp, start = 4.dp)
                        )
                    }
                    items(vis, key = { "m_" + prov.id + "_" + it.name }) { m ->
                        val selected = prov.id == state.providerId && m.name == state.model
                        val rowBg by animateColorAsState(if (selected) p.accentSoft else p.fill, tween(200), label = "modelRowBg")
                        val rowFg by animateColorAsState(if (selected) p.accentInk else p.ink, tween(200), label = "modelRowFg")
                        val checkBg by animateColorAsState(if (selected) p.accent else p.surface, tween(200), label = "modelCheckBg")
                        Row(
                            Modifier.fillMaxWidth().animateItem().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp))
                                .background(rowBg)
                                .bloomClickable(pressedScale = 0.97f) { state.selectModel(prov.id, m.name); onDismiss() }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(checkBg),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        ImageVector.vectorResource(R.drawable.ic_bloom_check),
                                        contentDescription = "Model aktif",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                m.name, fontSize = 14.5.sp, color = rowFg,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("TINGKAT PENALARAN", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.0.sp, color = p.muted)
            Spacer(Modifier.height(8.dp))
            ReasoningPill(state)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onDismiss(); state.go("settings") }) {
                    Text("Atur provider", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = p.accent)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Tutup", color = p.muted) }
            }
        }
    }
}

@Composable
private fun EnteringMessage(content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(320, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
        label = "messageEnter"
    )
    Box(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 8.dp.toPx()
            val s = 0.985f + 0.015f * progress
            scaleX = s
            scaleY = s
        }
    ) { content() }
}

@Composable
private fun ReasoningPill(state: ChatState) {
    val p = ai()
    val levels = listOf("low" to "Rendah", "medium" to "Sedang", "high" to "Tinggi")
    val visual = when (state.thinkingLevel) {
        "low" -> 0
        "high" -> 2
        else -> 1
    }
    val high = visual == 2
    val slideEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val aura by animateFloatAsState(
        targetValue = if (high) 1f else 0f,
        animationSpec = tween(400, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
        label = "plasmaAura"
    )
    val pulse by rememberInfiniteTransition(label = "plasmaPulse").animateFloat(
        initialValue = 0.82f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse),
        label = "plasmaPulseValue"
    )
    val activeText = if (high) Color(0xFF09090B) else if (p.dark) p.ink else Color(0xFF09090B)

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50))
            .background(p.fill).clipToBounds()
    ) {
        val trackWidth = maxWidth
        val segW = (trackWidth - 8.dp) / 3
        // Layer A: plasma aura behind the active pill (only visible for Tinggi).
        Box(
            Modifier.matchParentSize().graphicsLayer {
                alpha = aura * pulse
                val s = 0.94f + 0.06f * aura
                scaleX = s
                scaleY = s
            }
        ) {
            Box(
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(trackWidth * 0.37f)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF2563EB),
                                Color(0xFF3B82F6),
                                p.plasma,
                                p.plasmaPurple
                            )
                        )
                    )
            )
            Box(
                Modifier.align(Alignment.CenterStart).fillMaxHeight()
                    .width(trackWidth * 0.36f).offset(x = trackWidth * 0.34f)
                    .blur(7.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color(0x733B82F6), Color(0xFF2563EB))
                        )
                    )
            )
        }
        // Layer B: sliding active pill inside the 4dp track padding.
        Box(Modifier.matchParentSize().padding(4.dp)) {
            val offsetX by animateDpAsState(
                targetValue = segW * visual.toFloat(),
                animationSpec = tween(350, easing = slideEase),
                label = "pillSlide"
            )
            val pillShape = RoundedCornerShape(50)
            Box(
                Modifier.offset(x = offsetX).width(segW).fillMaxHeight()
                    .shadow(3.dp, pillShape, clip = false, ambientColor = Color(0x140F172A), spotColor = Color(0x140F172A))
                    .clip(pillShape)
                    .then(
                        if (high) {
                            Modifier.background(
                                Brush.linearGradient(
                                    0f to Color.White,
                                    0.38f to Color.White,
                                    0.85f to p.blush,
                                    1f to p.plasmaPink,
                                    start = Offset.Zero,
                                    end = Offset.Infinite
                                )
                            )
                        } else {
                            Modifier.background(if (p.dark) p.fill2 else Color.White)
                        }
                    )
            )
        }
        Row(Modifier.matchParentSize().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            levels.forEachIndexed { i, (value, label) ->
                val active = visual == i
                val interaction = remember { MutableInteractionSource() }
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                        .clickable(interactionSource = interaction, indication = null) { state.setThinking(value) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) activeText else p.ink.copy(alpha = 0.78f)
                    )
                }
            }
        }
    }
}
