package project.alan.aichat

import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ChatScreen(state: ChatState) {
    val p = ai()
    var showModels by remember { mutableStateOf(false) }
    var artifact by remember { mutableStateOf<Pair<Piece, String>?>(null) }
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    val last = state.messages.lastOrNull()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val scrollAnim = remember { ScrollAnimState() }
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    var autoFollow by remember { mutableStateOf(true) }
    val itemSizes = remember { mutableStateMapOf<String, Int>() }
    val spacingPx = with(density) { 12.dp.toPx() }
    val fallbackPx = with(density) { 96.dp.toPx() }
    val thresholdPx = with(density) { ScrollV2.showThresholdPx.dp.toPx() }
    val dragged by listState.interactionSource.collectIsDraggedAsState()

    // Perkiraan jarak dari dasar daftar (item 0) memakai tinggi item yang pernah terukur.
    val distancePx by remember {
        derivedStateOf {
            val msgs = state.messages
            val size = msgs.size
            if (size == 0) return@derivedStateOf 0f
            val info = listState.layoutInfo
            if (info.totalItemsCount == 0) return@derivedStateOf 0f
            val firstIdx = listState.firstVisibleItemIndex.coerceIn(0, size - 1)
            val offset = listState.firstVisibleItemScrollOffset.toFloat()
            if (firstIdx == 0) return@derivedStateOf offset
            var knownSum = 0f
            var known = 0
            var total = offset
            for (i in 0 until firstIdx) {
                val m = msgs.getOrNull(size - 1 - i) ?: continue
                val h = itemSizes[m.id]
                if (h != null) {
                    total += h
                    knownSum += h
                    known++
                }
            }
            val unknown = firstIdx - known
            val avg = if (known > 0) knownSum / known else fallbackPx
            total + unknown * avg + firstIdx * spacingPx
        }
    }
    val showScrollDown by remember {
        derivedStateOf {
            state.messages.isNotEmpty() && distancePx > thresholdPx && !scrollAnim.running
        }
    }

    LaunchedEffect(state.convId) {
        autoFollow = true
        itemSizes.clear()
    }
    // Item 0 stays at the bottom as it grows. Only jump for a new message/session.
    LaunchedEffect(state.convId, last?.id) {
        if (last != null) {
            autoFollow = true
            scrollJob?.cancel()
            listState.scrollToItem(0)
        }
    }
    // Auto-follow streaming: reverseLayout sudah jangkar item 0 di bawah; pastikan tetap di dasar.
    val streamLen = if (state.streaming) last?.content?.length ?: 0 else 0
    LaunchedEffect(state.streaming, streamLen, autoFollow, last?.id) {
        if (!state.streaming || !autoFollow || last?.role != "assistant" || scrollAnim.running) return@LaunchedEffect
        try {
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                listState.scrollToItem(0)
            }
        } catch (e: CancellationException) {
        }
    }
    // Pengguna geser ke atas: auto-scroll berhenti. Kembali ke dasar: auto-scroll lanjut.
    LaunchedEffect(dragged, distancePx, listState.isScrollInProgress) {
        if (!scrollAnim.running) {
            if (dragged && distancePx > 8f) autoFollow = false
            if (distancePx <= 2f) autoFollow = true
        }
    }
    // Scroll biasa (OFF) dibatalkan saat pengguna menyentuh/menggeser; Instant scroll (ON) tidak.
    LaunchedEffect(dragged) {
        if (dragged && scrollAnim.running && !scrollAnim.instant && ScrollV2.allowCancelOff) {
            scrollJob?.cancel()
        }
    }

    fun startScrollToBottom() {
        if (scrollAnim.running) return
        val dist = distancePx
        if (dist <= 1f) {
            autoFollow = true
            return
        }
        scrollJob?.cancel()
        autoFollow = false
        val instantMode = state.instantScrollOn
        val blurOff = state.blurOffOn
        val blurOn = state.blurOnOn
        val plan = ScrollV2.plan(dist, instantMode, density.density)
        scrollJob = scope.launch {
            scrollAnim.begin(instantMode)
            var lastTravel = 0f
            try {
                val startNanos = withFrameNanos { it }
                while (true) {
                    val now = withFrameNanos { it }
                    val tMs = ((now - startNanos) / 1_000_000f).coerceAtMost(plan.durationMs)
                    val target = plan.travelAt(tMs)
                    val delta = target - lastTravel
                    if (delta > 0.01f) {
                        // reverseLayout: menuju item 0 (bawah) = scrollBy negatif.
                        val consumed = listState.scrollBy(-delta)
                        lastTravel += -consumed
                    }
                    val blur = ScrollV2.blurRadiusDp(plan, tMs, blurOff, blurOn)
                    scrollAnim.update(if (plan.durationMs > 0f) tMs / plan.durationMs else 1f, blur)
                    if (tMs >= plan.durationMs) break
                }
                listState.scrollToItem(0)
                autoFollow = true
            } catch (e: CancellationException) {
                // Scroll biasa dibatalkan pengguna: blur direset di finally, posisi tetap.
            } finally {
                scrollAnim.stop()
            }
        }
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

        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.type == PointerEventType.Press) {
                            if (scrollAnim.running && !scrollAnim.instant && ScrollV2.allowCancelOff) {
                                scrollJob?.cancel()
                            }
                        }
                    }
                }
            }
        ) {
            if (state.messages.isEmpty()) {
                EmptyState(state = state, onSuggestion = { state.sendText(it) })
            } else {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        if (Build.VERSION.SDK_INT >= 31) {
                            val r = scrollAnim.blurDp
                            renderEffect = if (r > 0.02f) ScrollV2.verticalBlur(r.dp.toPx()) else null
                        }
                    }
                ) {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        userScrollEnabled = !(scrollAnim.running && scrollAnim.instant),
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
                                    modifier = Modifier.onSizeChanged { itemSizes[msg.id] = it.height }
                                )
                            }
                        }
                    }
                }
            }
            ScrollDownButton(
                visible = showScrollDown,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 12.dp),
                onClick = { startScrollToBottom() }
            )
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
        Column(Modifier.widthIn(max = 768.dp).fillMaxWidth().statusBarsPadding()) {
        UpdateDownloadBar(state)
        Row(
            Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 10.dp),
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

@Composable
private fun ScrollDownButton(visible: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = ai()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(ScrollV2.fadeMs)) +
            slideInVertically(tween(ScrollV2.fadeMs)) { it / 3 } +
            scaleIn(tween(ScrollV2.fadeMs), initialScale = 0.8f),
        exit = fadeOut(tween(ScrollV2.fadeMs)) +
            slideOutVertically(tween(ScrollV2.fadeMs)) { it / 3 } +
            scaleOut(tween(ScrollV2.fadeMs), targetScale = 0.8f),
        modifier = modifier
    ) {
        Box(
            Modifier.size(ScrollV2.sizePx.dp)
                .shadow(8.dp, CircleShape, clip = false)
                .clip(CircleShape).background(p.surface)
                .border(1.dp, p.hair, CircleShape)
                .graphicsLayer { alpha = ScrollV2.opacity }
                .bloomClickable(pressedScale = 0.9f, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                ImageVector.vectorResource(R.drawable.ic_bloom_chevron_down),
                contentDescription = "Gulir ke bawah",
                tint = p.accent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Bar progres unduhan pembaruan yang sangat tipis di atas header + tombol Install di 100%. */
@Composable
private fun UpdateDownloadBar(state: ChatState) {
    val p = ai()
    val context = LocalContext.current
    val downloading = state.updateDownloading
    val pct = state.updateProgress.coerceIn(0, 100)
    val ready = state.updateReadyVersion.isNotBlank()
    if (!downloading && !(pct >= 100 && ready)) return
    val frac by animateFloatAsState(
        targetValue = if (pct >= 100) 1f else pct / 100f,
        animationSpec = tween(180),
        label = "updateProgress"
    )
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 3.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.weight(1f).height(2.dp).clip(RoundedCornerShape(50)).background(p.fill)
        ) {
            Box(
                Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(50)).background(p.accent)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            if (pct >= 100) "100%" else pct.toString() + "%",
            fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = p.muted, fontFamily = AiFonts.mono
        )
        if (pct >= 100) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(p.accent)
                    .bloomClickable(pressedScale = 0.94f) { Updates.install(context) }
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text("Install", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

private data class Suggestion(val title: String, val prompt: String)

@Composable
private fun EmptyState(state: ChatState, onSuggestion: (String) -> Unit) {
    val p = ai()
    val transition = rememberInfiniteTransition(label = "greet")
    // Kilau yang menyapu teks seperti prototype: posisi gradien bergerak 100% -> 0% -> 100%
    // dalam 3.8 dtk dengan ease-in-out, jadi seolah cahaya berjalan di atas huruf.
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)),
            repeatMode = RepeatMode.Reverse
        ),
        label = "greetSweep"
    )
    var titleWidth by remember { mutableStateOf(0) }
    val titleBrush = run {
        val w = titleWidth.toFloat().takeIf { it > 0f } ?: 520f
        val tile = w * 2.5f
        val startX = w - tile + sweep * tile
        Brush.linearGradient(
            0.00f to p.ink,
            0.35f to p.ink,
            0.50f to p.accent,
            0.65f to p.ink,
            1.00f to p.ink,
            start = Offset(startX, 0f),
            end = Offset(startX + tile, tile * 0.12f)
        )
    }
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
            style = TextStyle(
                brush = titleBrush,
                fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, fontFamily = AiFonts.display,
                letterSpacing = (-0.75).sp
            ),
            textAlign = TextAlign.Center,
            onTextLayout = { titleWidth = it.size.width }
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
    val flow = rememberInfiniteTransition(label = "plasmaFlow")
    val phaseA by flow.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "auroraPhaseA"
    )
    val phaseB by flow.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7600, easing = LinearEasing), RepeatMode.Restart),
        label = "auroraPhaseB"
    )
    val pulse by flow.animateFloat(
        initialValue = 0.88f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)),
            repeatMode = RepeatMode.Reverse
        ),
        label = "plasmaPulse"
    )

    // Ledakan plasma sekali saat pengguna memilih Tinggi (atau mengetuk ulang Tinggi).
    val burst = remember { Animatable(0f) }
    var prevVisual by remember { mutableStateOf(visual) }
    var burstNonce by remember { mutableStateOf(0) }
    LaunchedEffect(visual) {
        if (visual == 2 && prevVisual != 2) burstNonce++
        prevVisual = visual
    }
    LaunchedEffect(burstNonce) {
        if (burstNonce > 0) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(1000, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50))
            .background(p.fill).clipToBounds()
    ) {
        val trackWidth = maxWidth
        val segW = (trackWidth - 8.dp) / 3

        // Layer A: medan plasma + pita aurora yang mengalir terus-menerus (hanya terlihat saat Tinggi).
        Canvas(
            Modifier.matchParentSize().graphicsLayer {
                alpha = aura * pulse
                val s = 0.97f + 0.03f * aura
                scaleX = s
                scaleY = s
            }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val twoPi = (PI * 2.0).toFloat()
            val a = phaseA * twoPi
            val b = phaseB * twoPi

            // Dasar plasma biru-ungu.
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color(0xFF0B1B4D),
                    0.30f to Color(0xFF1D4ED8),
                    0.62f to Color(0xFF2563EB),
                    0.84f to Color(0xFF7C3AED),
                    1f to Color(0xFF9333EA),
                    startX = 0f,
                    endX = w
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color(0x553B82F6),
                    0.45f to Color.Transparent,
                    1f to Color(0x664C1D95),
                    startY = 0f,
                    endY = h
                )
            )

            // Pita aurora: gelombang tertutup yang bergerak mulus dan loop tanpa patah.
            fun ribbon(
                phase: Float,
                cycles: Float,
                yBase: Float,
                amp: Float,
                thick: Float,
                cTop: Color,
                cBottom: Color,
                alpha: Float
            ) {
                val path = Path()
                val steps = 40
                val x0 = w * 0.16f
                val span = w - x0
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val x = x0 + span * t
                    val y = h * yBase +
                        sin(t * 6.2f * cycles + phase) * h * amp +
                        sin(t * 11.7f * cycles - phase * 1.3f + 0.8f) * h * amp * 0.34f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                for (i in steps downTo 0) {
                    val t = i / steps.toFloat()
                    val x = x0 + span * t
                    val y2 = h * (yBase + thick) +
                        sin(t * 5.1f * cycles - phase * 0.85f + 1.9f) * h * amp * 0.8f
                    path.lineTo(x, y2)
                }
                path.close()
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        0f to cTop.copy(alpha = 0f),
                        0.28f to cTop.copy(alpha = 0.20f * alpha),
                        0.55f to cTop.copy(alpha = 0.72f * alpha),
                        1f to cBottom.copy(alpha = alpha),
                        start = Offset(x0, 0f),
                        end = Offset(w, 0f)
                    )
                )
            }

            ribbon(a, 1f, 0.18f, 0.20f, 0.34f, Color(0xFF60A5FA), Color(0xFF3B82F6), 0.85f)
            ribbon(-b * 2f + 0.9f, 1.35f, 0.50f, 0.22f, 0.36f, Color(0xFFA78BFA), Color(0xFF7C3AED), 0.78f)
            ribbon(a * 2f + 2.1f, 0.85f, 0.34f, 0.16f, 0.28f, Color(0xFF7DD3FC), Color(0xFFE879F9), 0.62f)
            ribbon(-a + b + 3.7f, 1.6f, 0.62f, 0.14f, 0.30f, Color(0xFF93C5FD), Color(0xFFC084FC), 0.55f)

            // Kilau inti tipis yang menyapu berlawanan arah.
            val core = Path()
            val x0c = w * 0.30f
            val stepsC = 36
            for (i in 0..stepsC) {
                val t = i / stepsC.toFloat()
                val x = x0c + (w - x0c) * t
                val y = h * 0.42f + sin(t * 6.4f + a + 1.2f) * h * 0.26f + sin(t * 10.2f - b) * h * 0.08f
                if (i == 0) core.moveTo(x, y) else core.lineTo(x, y)
            }
            drawPath(
                path = core,
                brush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0f),
                    0.45f to Color.White.copy(alpha = 0.10f),
                    0.78f to Color.White.copy(alpha = 0.62f),
                    1f to Color(0xFFF5D0FE).copy(alpha = 0.85f),
                    start = Offset(x0c, 0f),
                    end = Offset(w, 0f)
                ),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Bola plasma kecil yang melayang mengikuti arus.
            for (i in 0 until 6) {
                val speed = if (i % 2 == 0) 1f else -1f
                val raw = phaseA * speed + b + i * 0.173f
                val t = ((raw % 1f) + 1f) % 1f
                // Ombak balik: 0 -> 1 -> 0 tanpa lompatan saat loop berulang.
                val sway = 0.5f - 0.5f * cos(t * twoPi)
                val x = w * (0.42f + 0.58f * sway)
                val y = h * (0.5f + 0.34f * sin(t * twoPi * 2f + i * 1.9f + a * 0.6f))
                val r = h * (0.10f + 0.05f * (0.5f + 0.5f * sin(i * 2.3f + phaseB * twoPi)))
                val tint = when (i % 3) {
                    0 -> Color(0xFFBFDBFE)
                    1 -> Color(0xFFE9D5FF)
                    else -> Color(0xFFA5F3FC)
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to Color.White.copy(alpha = 0.9f),
                        0.35f to tint.copy(alpha = 0.7f),
                        1f to tint.copy(alpha = 0f),
                        center = Offset(x, y),
                        radius = r * 2.2f
                    ),
                    radius = r * 2.2f,
                    center = Offset(x, y)
                )
            }
        }

        // Layer B: kapsul aktif yang meluncur di dalam padding 4dp.
        Box(Modifier.matchParentSize().padding(4.dp)) {
            val offsetX by animateDpAsState(
                targetValue = segW * visual.toFloat(),
                animationSpec = tween(350, easing = slideEase),
                label = "pillSlide"
            )
            val pillShape = RoundedCornerShape(50)
            val blueBloom = Brush.linearGradient(
                colors = listOf(Color(0xFF3B82F6), Color(0xFF2563EB), Color(0xFF1D4ED8)),
                start = Offset.Zero,
                end = Offset.Infinite
            )
            val highPill = Brush.linearGradient(
                0f to Color.White,
                0.38f to Color.White,
                0.85f to Color(0xFFFCE7F3),
                1f to Color(0xFFF5D0FE),
                start = Offset.Zero,
                end = Offset.Infinite
            )
            val pillShadow = if (high) {
                Modifier.shadow(5.dp, pillShape, clip = false, ambientColor = Color(0x333B82F6), spotColor = Color(0x402563EB))
            } else {
                Modifier.shadow(6.dp, pillShape, clip = false, ambientColor = Color(0x663B82F6), spotColor = Color(0x732563EB))
            }
            Box(
                Modifier.offset(x = offsetX).width(segW).fillMaxHeight()
                    .then(pillShadow)
                    .clip(pillShape)
                    .background(if (high) highPill else blueBloom)
                    .then(
                        if (high) Modifier else Modifier.background(
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0f))
                            )
                        )
                    )
            )
        }

        // Lapisan ledakan plasma: kilatan radial, cincin kejut, dan percikan (di atas kapsul).
        Canvas(Modifier.matchParentSize()) {
            val t = burst.value
            val w = size.width
            val h = size.height
            if (t <= 0f || t >= 1f || w <= 0f) return@Canvas
            val origin = Offset(w * (5f / 6f), h * 0.5f)
            val maxR = maxOf(w, h) * 0.72f

            // Inti kilatan.
            val flashR = h * (0.5f + 1.4f * t)
            val flashA = (1f - t) * (1f - t)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.95f * flashA),
                    0.32f to Color(0xFF93C5FD).copy(alpha = 0.85f * flashA),
                    0.64f to Color(0xFF8B5CF6).copy(alpha = 0.55f * flashA),
                    1f to Color(0xFF8B5CF6).copy(alpha = 0f),
                    center = origin,
                    radius = flashR
                ),
                radius = flashR,
                center = origin
            )

            // Cincin gelombang kejut.
            val ringR = h * 0.2f + maxR * 1.15f * t
            val ringA = (1f - t) * (1f - t)
            drawCircle(
                color = Color.White.copy(alpha = 0.75f * ringA),
                radius = ringR,
                center = origin,
                style = Stroke(width = 3.2.dp.toPx() * (1f - t) + 0.4.dp.toPx())
            )
            drawCircle(
                color = Color(0xFFC4B5FD).copy(alpha = 0.45f * ringA),
                radius = ringR * 0.82f,
                center = origin,
                style = Stroke(width = 1.8.dp.toPx() * (1f - t) + 0.3.dp.toPx())
            )

            // Percikan plasma yang menyebar ke segala arah.
            val ease = 1f - (1f - t) * (1f - t) * (1f - t)
            val sparkColors = listOf(
                Color.White, Color(0xFFBFDBFE), Color(0xFFC4B5FD), Color(0xFFF0ABFC), Color(0xFF7DD3FC)
            )
            val sparkA = ((1f - t) * (1f - t)).coerceIn(0f, 1f)
            for (i in 0 until 26) {
                val seed = ((i + 1) * 0.6180339f) % 1f
                val jitter = ((i * 37) % 11) / 11f
                val angle = i * (PI * 2.0 / 26.0).toFloat() + jitter * 0.22f
                val reach = maxR * (0.28f + 0.62f * seed)
                val dist = reach * ease
                val tail = 0.62f + 0.25f * seed
                val cx = cos(angle)
                val sy = sin(angle) * 0.72f
                val col = sparkColors[i % sparkColors.size]
                drawLine(
                    color = col.copy(alpha = 0.85f * sparkA),
                    start = Offset(origin.x + cx * dist * tail, origin.y + sy * dist * tail),
                    end = Offset(origin.x + cx * dist, origin.y + sy * dist),
                    strokeWidth = 2.4.dp.toPx() * (1f - t) + 0.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = col.copy(alpha = 0.95f * sparkA),
                    radius = 1.9.dp.toPx() * (1f - t) + 0.35.dp.toPx(),
                    center = Offset(origin.x + cx * dist, origin.y + sy * dist)
                )
            }
        }

        // Layer C: label yang bisa diketuk.
        Row(Modifier.matchParentSize().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            levels.forEachIndexed { i, (value, label) ->
                val active = visual == i
                val interaction = remember { MutableInteractionSource() }
                val labelColor by animateColorAsState(
                    targetValue = when {
                        high && active -> Color(0xFF09090B)
                        high -> Color.White.copy(alpha = 0.90f)
                        active -> Color.White
                        else -> p.ink.copy(alpha = 0.72f)
                    },
                    animationSpec = tween(240),
                    label = "reasoningLabel"
                )
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                        .clickable(interactionSource = interaction, indication = null) {
                            if (value == "high" && visual == 2) burstNonce++
                            state.setThinking(value)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = labelColor
                    )
                }
            }
        }
    }
}
