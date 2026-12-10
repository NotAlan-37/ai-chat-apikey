package com.damar.aichat

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val AiBg = Color(0xFFF7F7F5)
val AiSurface = Color(0xFFFFFFFF)
val AiSurface2 = Color(0xFFECECEA)
val AiInk = Color(0xFF17181C)
val AiMuted = Color(0xFF8A8F98)
val AiAccent = Color(0xFF4D6BFE)
val AiHair = Color(0xFFE7E7E2)
val AiCodeBg = Color(0xFF17181C)
val AiErrorBg = Color(0xFFFDECEA)
val AiErrorInk = Color(0xFFB3261E)
val AiOkBg = Color(0xFFE6F4EA)
val AiOkInk = Color(0xFF137333)

class ChatState(val store: Store) {
    var screen by mutableStateOf("chat")
    var providerId by mutableStateOf(store.activeProvider)
    var apiKey by mutableStateOf("")
    var baseUrl by mutableStateOf("")
    var model by mutableStateOf("")
    var temperature by mutableStateOf(store.temperature)
    var systemPrompt by mutableStateOf(store.systemPrompt)
    var userNameTxt by mutableStateOf(store.userName)
    var streamingOn by mutableStateOf(store.streamingEnabled)
    var testStatus by mutableStateOf("")
    var testing by mutableStateOf(false)
    var streaming by mutableStateOf(false)
    var showKeyDialog by mutableStateOf(false)
    var convId: String? = null
    val messages = mutableStateListOf<Msg>()
    val conversations = mutableStateListOf<Conversation>()
    var handle: ApiHandle? = null
    private val main = Handler(Looper.getMainLooper())

    init {
        conversations.addAll(store.loadConversations())
        reloadProviderFields()
    }

    fun provider(): ProviderDef = Providers.byId(providerId)

    fun reloadProviderFields() {
        val p = provider()
        apiKey = store.getKey(p.id)
        baseUrl = store.getBase(p.id, p.defaultBase)
        model = store.getModel(p.id, p.models.first())
    }

    fun selectProvider(id: String) {
        providerId = id
        store.activeProvider = id
        testStatus = ""
        reloadProviderFields()
    }

    fun selectModel(pid: String, m: String) {
        if (pid != providerId) selectProvider(pid)
        model = m
        store.setModel(pid, m)
    }

    fun setKeyField(v: String) { apiKey = v; store.setKey(providerId, v) }
    fun setBaseField(v: String) { baseUrl = v; store.setBase(providerId, v) }
    fun setModelField(v: String) { model = v; store.setModel(providerId, v) }
    fun setTemp(v: Float) { temperature = v; store.temperature = v }
    fun setSys(v: String) { systemPrompt = v; store.systemPrompt = v }
    fun setUserName(v: String) { userNameTxt = v; store.userName = v }
    fun applyStreaming(v: Boolean) { streamingOn = v; store.streamingEnabled = v }

    fun testConnection() {
        if (testing) return
        testing = true
        testStatus = ""
        ApiClient.testConnection(baseUrl, apiKey) { result ->
            main.post {
                testing = false
                testStatus = result
            }
        }
    }

    fun sendText(text: String) {
        val t = text.trim()
        if (t.isEmpty() || streaming) return
        if (provider().requiresKey && apiKey.isBlank()) { showKeyDialog = true; return }
        messages.add(Msg("user", t))
        sendInternal()
    }

    fun regenerate() {
        if (streaming) return
        var lastUser = -1
        for (i in messages.indices) if (messages[i].role == "user") lastUser = i
        if (lastUser < 0) return
        val text = messages[lastUser].content
        while (messages.size > lastUser + 1) messages.removeAt(messages.size - 1)
        if (provider().requiresKey && apiKey.isBlank()) { showKeyDialog = true; return }
        sendInternal()
    }

    private fun sendInternal() {
        val streamOn = streamingOn
        val pending = StringBuilder()
        messages.add(Msg("assistant", ""))
        streaming = true
        val h = ApiHandle()
        handle = h
        val history = mutableListOf<Pair<String, String>>()
        history.add(Pair("system", systemPrompt))
        for (m in messages) {
            if (m.role == "user" || m.role == "assistant") {
                if (m.content.isNotBlank()) history.add(Pair(m.role, m.content))
            }
        }
        ApiClient.streamChat(baseUrl, apiKey, model, history, temperature, h,
            onToken = { token ->
                main.post {
                    if (streamOn) {
                        val idx = messages.lastIndex
                        if (idx >= 0 && messages[idx].role == "assistant") {
                            messages[idx] = Msg("assistant", messages[idx].content + token)
                        }
                    } else {
                        pending.append(token)
                    }
                }
            },
            onDone = {
                main.post {
                    streaming = false
                    if (!streamOn) {
                        val idx = messages.lastIndex
                        if (idx >= 0 && messages[idx].role == "assistant") {
                            messages[idx] = Msg("assistant", pending.toString())
                        }
                    }
                    saveCurrent()
                }
            },
            onError = { err ->
                main.post {
                    streaming = false
                    val idx = messages.lastIndex
                    if (idx >= 0 && messages[idx].role == "assistant" && messages[idx].content.isBlank()) {
                        messages[idx] = Msg("error", err)
                    } else if (idx >= 0 && messages[idx].role == "assistant" && !streamOn) {
                        messages[idx] = Msg("error", err)
                    } else {
                        messages.add(Msg("error", err))
                    }
                    saveCurrent()
                }
            }
        )
    }

    fun stopStreaming() {
        handle?.cancel()
        streaming = false
        val idx = messages.lastIndex
        if (idx >= 0 && messages[idx].role == "assistant" && messages[idx].content.isBlank()) {
            messages.removeAt(idx)
        }
        saveCurrent()
    }

    fun saveCurrent() {
        val snapshot = messages.filter { it.role != "error" && it.content.isNotBlank() }.toMutableList()
        if (snapshot.isEmpty()) return
        val firstUser = snapshot.firstOrNull { it.role == "user" }?.content ?: "Chat baru"
        val title = firstUser.take(42)
        val now = System.currentTimeMillis()
        if (convId == null) {
            val id = now.toString()
            convId = id
            conversations.add(0, Conversation(id, title, providerId, model, now, snapshot))
        } else {
            val existing = conversations.firstOrNull { it.id == convId }
            if (existing != null) {
                conversations.remove(existing)
                existing.providerId = providerId
                existing.model = model
                existing.updatedAt = now
                existing.messages.clear()
                existing.messages.addAll(snapshot)
                conversations.add(0, existing)
            } else {
                conversations.add(0, Conversation(convId ?: now.toString(), title, providerId, model, now, snapshot))
            }
        }
        store.saveConversations(conversations)
    }

    fun newChat() {
        convId = null
        messages.clear()
        screen = "chat"
    }

    fun openConversation(c: Conversation) {
        convId = c.id
        providerId = c.providerId
        store.activeProvider = c.providerId
        reloadProviderFields()
        messages.clear()
        messages.addAll(c.messages)
        screen = "chat"
    }

    fun deleteConversation(c: Conversation) {
        conversations.remove(c)
        if (convId == c.id) convId = null
        store.saveConversations(conversations)
    }

    fun wipe() {
        store.wipeAll()
        conversations.clear()
        messages.clear()
        convId = null
        providerId = "deepseek"
        temperature = 0.7f
        systemPrompt = store.systemPrompt
        userNameTxt = store.userName
        streamingOn = true
        testStatus = ""
        reloadProviderFields()
        screen = "chat"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = AiAccent, background = AiBg, surface = AiSurface,
                    onSurface = AiInk, onBackground = AiInk
                )
            ) {
                AiApp(store)
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AiApp(state0: Store) {
    val state = remember { ChatState(state0) }
    Crossfade(
        targetState = state.screen,
        animationSpec = androidx.compose.animation.core.tween(280),
        label = "screen"
    ) { scr ->
        when (scr) {
            "settings" -> SettingsScreen(state)
            "history" -> HistoryScreen(state)
            else -> ChatScreen(state)
        }
    }
    if (state.showKeyDialog) {
        AlertDialog(
            onDismissRequest = { state.showKeyDialog = false },
            title = { Text("API key belum diisi") },
            text = { Text("Provider " + state.provider().name + " membutuhkan API key. Isi dulu di Pengaturan.") },
            confirmButton = {
                TextButton(onClick = { state.showKeyDialog = false; state.screen = "settings" }) { Text("Pengaturan") }
            },
            dismissButton = {
                TextButton(onClick = { state.showKeyDialog = false }) { Text("Nanti") }
            }
        )
    }
}

@Composable
fun CircleIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        Icon(icon, contentDescription = desc, tint = AiInk, modifier = Modifier.size(24.dp))
    }
}

@OptIn(ExperimentalAnimationApi::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(state: ChatState) {
    var showModels by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val lastContent = state.messages.lastOrNull()?.content ?: ""
    LaunchedEffect(state.messages.size, lastContent) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(state.messages.size - 1, 100000)
    }
    Column(Modifier.fillMaxSize().background(AiBg)) {
        // Header
        Surface(color = AiSurface) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(Icons.Filled.Menu, "Riwayat") { state.screen = "history" }
                Spacer(Modifier.width(2.dp))
                Surface(
                    color = AiSurface2, shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).clickable { showModels = true }
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).background(AiAccent, CircleShape))
                        Spacer(Modifier.width(9.dp))
                        Text(
                            state.model, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AiInk,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Pilih model", tint = AiMuted, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(2.dp))
                CircleIconButton(Icons.Filled.Add, "Chat baru") { state.newChat() }
                CircleIconButton(Icons.Filled.Settings, "Pengaturan") { state.screen = "settings" }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(AiHair))

        // Content
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.messages.isEmpty()) {
                EmptyState(state) { txt ->
                    state.sendText(txt)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    items(state.messages) { msg ->
                        MessageItem(
                            msg = msg,
                            providerName = state.provider().name,
                            isStreamingLast = state.streaming && msg == state.messages.lastOrNull() && msg.role == "assistant",
                            showRegen = msg == state.messages.lastOrNull() && msg.role == "assistant" && !state.streaming,
                            onRegen = { state.regenerate() },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }

        // Composer
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Surface(
                    color = AiSurface, shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.weight(1f).border(1.dp, AiHair, RoundedCornerShape(28.dp))
                ) {
                    Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            if (input.isEmpty()) {
                                Text("Tanya apa saja…", color = AiMuted, fontSize = 16.sp)
                            }
                            BasicTextField(
                                value = input,
                                onValueChange = { input = it },
                                textStyle = TextStyle(color = AiInk, fontSize = 16.sp, lineHeight = 22.sp),
                                cursorBrush = SolidColor(AiAccent),
                                maxLines = 5,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        SendButton(
                            enabled = input.isNotBlank() || state.streaming,
                            streaming = state.streaming,
                            onClick = {
                                if (state.streaming) {
                                    state.stopStreaming()
                                } else if (input.isNotBlank()) {
                                    val t = input
                                    input = ""
                                    state.sendText(t)
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                state.provider().name + " · " + state.model,
                color = AiMuted, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showModels) {
        AlertDialog(
            onDismissRequest = { showModels = false },
            title = { Text("Pilih model") },
            text = {
                LazyColumn(Modifier.fillMaxWidth()) {
                    for (p in Providers.list) {
                        item {
                            Text(p.name, fontSize = 12.sp, color = AiMuted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                        }
                        items(p.models) { m ->
                            val selected = p.id == state.providerId && m == state.model
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) AiSurface2 else Color.Transparent)
                                    .clickable { state.selectModel(p.id, m); showModels = false }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(m, fontSize = 15.sp, color = AiInk, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = AiAccent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModels = false }) { Text("Tutup") } }
        )
    }
}

@Composable
fun SendButton(enabled: Boolean, streaming: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (enabled) 1f else 0.88f, tween(180), label = "sendScale")
    val bg = when {
        streaming -> AiInk
        enabled -> AiAccent
        else -> AiSurface2
    }
    Box(
        Modifier.size(44.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .background(bg, CircleShape)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Crossfade(targetState = streaming, animationSpec = tween(200), label = "sendIcon") { isStop ->
            Icon(
                if (isStop) Icons.Filled.Close else Icons.Filled.Send,
                contentDescription = if (isStop) "Berhenti" else "Kirim",
                tint = if (enabled || streaming) Color.White else AiMuted,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing")
    val a1 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = 0), RepeatMode.Reverse), label = "d1")
    val a2 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = 180), RepeatMode.Reverse), label = "d2")
    val a3 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = 360), RepeatMode.Reverse), label = "d3")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).graphicsLayer { alpha = a1; translationY = -5f * a1 }.background(AiAccent, CircleShape))
        Box(Modifier.size(9.dp).graphicsLayer { alpha = a2; translationY = -5f * a2 }.background(AiAccent, CircleShape))
        Box(Modifier.size(9.dp).graphicsLayer { alpha = a3; translationY = -5f * a3 }.background(AiAccent, CircleShape))
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun EmptyState(state: ChatState, onSuggestion: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }
    val suggestions = listOf(
        "Jelaskan cara kerja streaming jawaban AI",
        "Tulis contoh kode JavaScript untuk menghitung jumlah kata dalam teks",
        "Buatkan draf email izin tidak masuk kerja yang sopan",
        "Beri 5 ide konten media sosial untuk kedai kopi kecil"
    )
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(54.dp))
        AnimatedVisibility(show, enter = fadeIn(tween(420)) + slideInVertically(tween(420), initialOffsetY = { 60 })) {
            Text("Halo, " + state.userNameTxt + ".", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = AiInk)
        }
        Spacer(Modifier.height(10.dp))
        AnimatedVisibility(show, enter = fadeIn(tween(420, delayMillis = 90)) + slideInVertically(tween(420, delayMillis = 90), initialOffsetY = { 60 })) {
            Text("Tanya apa saja, dengan API key milikmu.", fontSize = 16.sp, color = AiMuted, lineHeight = 23.sp)
        }
        Spacer(Modifier.height(30.dp))
        AnimatedVisibility(show, enter = fadeIn(tween(350, delayMillis = 160))) {
            Text("Mulai dengan", fontSize = 13.sp, color = AiMuted, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        suggestions.forEachIndexed { idx, s ->
            AnimatedVisibility(
                show,
                enter = fadeIn(tween(380, delayMillis = 200 + idx * 80)) + slideInVertically(tween(380, delayMillis = 200 + idx * 80), initialOffsetY = { 44 })
            ) {
                Surface(
                    color = AiSurface, shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 11.dp).border(1.dp, AiHair, RoundedCornerShape(22.dp)).clickable { onSuggestion(s) }
                ) {
                    Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).background(AiSurface2, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = AiAccent, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(s, fontSize = 15.sp, color = AiInk, lineHeight = 21.sp)
                    }
                }
            }
        }
        AnimatedVisibility(show, enter = fadeIn(tween(380, delayMillis = 560)) + slideInVertically(tween(380, delayMillis = 560), initialOffsetY = { 36 })) {
            if (state.provider().requiresKey && state.apiKey.isBlank()) {
                Surface(color = Color(0xFFEAF0FF), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(AiAccent, CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Belum ada API key", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AiInk)
                            Text(state.provider().name + " · tersimpan hanya di perangkat", fontSize = 13.sp, color = AiMuted)
                        }
                        TextButton(onClick = { state.screen = "settings" }) { Text("Atur", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
fun MessageItem(msg: Msg, providerName: String, isStreamingLast: Boolean, showRegen: Boolean, onRegen: () -> Unit, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    fun copyText(t: String, label: String) {
        clipboard.setText(AnnotatedString(t))
        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    }
    when (msg.role) {
        "user" -> {
            Row(Modifier.fillMaxWidth().then(modifier), horizontalArrangement = Arrangement.End) {
                Surface(color = AiSurface2, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(0.86f)) {
                    Text(msg.content, fontSize = 16.sp, lineHeight = 23.sp, color = AiInk, modifier = Modifier.padding(horizontal = 17.dp, vertical = 13.dp))
                }
            }
        }
        "error" -> {
            Row(Modifier.fillMaxWidth().then(modifier)) {
                Surface(color = AiErrorBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = AiErrorInk, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(msg.content, fontSize = 14.sp, lineHeight = 20.sp, color = AiErrorInk)
                    }
                }
            }
        }
        else -> {
            Column(Modifier.fillMaxWidth().then(modifier)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).background(AiSurface2, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = AiAccent, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(providerName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AiInk)
                }
                Spacer(Modifier.height(11.dp))
                if (msg.content.isBlank()) {
                    TypingDots()
                } else {
                    MiniMarkdown(msg.content)
                    if (isStreamingLast) {
                        Spacer(Modifier.height(10.dp))
                        TypingDots()
                    }
                }
                if (!msg.content.isBlank() && !isStreamingLast) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { copyText(msg.content, "Jawaban disalin") }) {
                            Text("Salin", color = AiMuted, fontSize = 13.sp)
                        }
                        if (showRegen) {
                            TextButton(onClick = onRegen) {
                                Text("Ulangi", color = AiMuted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class MdSeg(val isCode: Boolean, val text: String, val lang: String)

@Composable
fun MiniMarkdown(text: String) {
    val fence = "`".repeat(3)
    val segs = mutableListOf<MdSeg>()
    var textBuf = mutableListOf<String>()
    var inCode = false
    var codeLang = ""
    var codeBuf = mutableListOf<String>()
    for (line in text.split("\n")) {
        val trimmed = line.trim()
        if (trimmed.startsWith(fence)) {
            if (inCode) {
                segs.add(MdSeg(true, codeBuf.joinToString("\n"), codeLang))
                codeBuf = mutableListOf()
                codeLang = ""
                inCode = false
            } else {
                if (textBuf.isNotEmpty()) {
                    segs.add(MdSeg(false, textBuf.joinToString("\n"), ""))
                    textBuf = mutableListOf()
                }
                val rest = trimmed.substring(fence.length).trim()
                codeLang = rest.split(" ").firstOrNull() ?: ""
                inCode = true
            }
        } else if (inCode) {
            codeBuf.add(line)
        } else {
            textBuf.add(line)
        }
    }
    if (inCode) {
        segs.add(MdSeg(true, codeBuf.joinToString("\n"), codeLang))
    } else if (textBuf.isNotEmpty()) {
        segs.add(MdSeg(false, textBuf.joinToString("\n"), ""))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (seg in segs) {
            if (seg.isCode) CodeBlock(seg.text, seg.lang) else TextBlock(seg.text)
        }
    }
}

@Composable
fun TextBlock(segment: String) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (rawLine in segment.split("\n")) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("# ")) {
                Text(line.substring(2), fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp, color = AiInk)
            } else if (line.startsWith("- ") || line.startsWith("• ")) {
                val rest = if (line.startsWith("- ")) line.substring(2) else line.substring(2)
                Text(inlineAnnotated("•  " + rest), fontSize = 16.sp, lineHeight = 24.sp, color = AiInk)
            } else {
                Text(inlineAnnotated(line), fontSize = 16.sp, lineHeight = 24.sp, color = AiInk)
            }
        }
    }
}

fun inlineAnnotated(line: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < line.length) {
            if (line.startsWith("**", i)) {
                val end = line.indexOf("**", i + 2)
                if (end > i + 1) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(line.substring(i + 2, end))
                    pop()
                    i = end + 2
                    continue
                }
            }
            if (line[i] == '`') {
                val end = line.indexOf('`', i + 1)
                if (end > i + 1) {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = AiSurface2, fontSize = 14.sp))
                    append(line.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            append(line[i].toString())
            i++
        }
    }
}

@Composable
fun CodeBlock(code: String, lang: String) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AiCodeBg)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                lang.ifBlank { "kode" }, color = Color(0xFF9AA0A6), fontSize = 12.sp,
                fontFamily = FontFamily.Monospace, maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(code))
                Toast.makeText(context, "Kode disalin", Toast.LENGTH_SHORT).show()
            }) { Text("Salin kode", color = Color(0xFFB9C4FF), fontSize = 13.sp) }
        }
        Text(
            code, color = Color(0xFFE8EAED), fontSize = 14.sp, lineHeight = 21.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        )
    }
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit) {
    Surface(color = AiSurface) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Kembali", tint = AiInk, modifier = Modifier.size(24.dp))
            }
            Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = AiInk, modifier = Modifier.weight(1f))
            trailing()
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(AiHair))
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AiInk, modifier = Modifier.padding(top = 4.dp))
}

@Composable
fun SettingsCard(content: @Composable () -> Unit) {
    Surface(color = AiSurface, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().border(1.dp, AiHair, RoundedCornerShape(28.dp))) {
        Column(Modifier.padding(18.dp)) { content() }
    }
}

@Composable
fun FieldLabel(text: String, hint: String? = null) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AiInk)
    if (hint != null) {
        Spacer(Modifier.height(3.dp))
        Text(hint, fontSize = 12.sp, color = AiMuted, lineHeight = 17.sp)
    }
    Spacer(Modifier.height(9.dp))
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalAnimationApi::class)
@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) AiAccent else AiSurface2,
        shape = RoundedCornerShape(50),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else AiInk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalAnimationApi::class)
@Composable
fun SettingsScreen(state: ChatState) {
    BackHandler { state.screen = "chat" }
    var showKey by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val versionName = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.0" } catch (e: Exception) { "0.1.0" }
    }
    LaunchedEffect(state.providerId) { showKey = false }
    val p = state.provider()
    val keyFilled = state.apiKey.isNotBlank() || !p.requiresKey
    Column(Modifier.fillMaxSize().background(AiBg)) {
        ScreenHeader("Pengaturan", onBack = { state.screen = "chat" }) {}
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            item {
                SectionTitle("Provider & API Key")
                Spacer(Modifier.height(12.dp))
                SettingsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(if (keyFilled) Color(0xFF34A853) else AiMuted, CircleShape))
                        Spacer(Modifier.width(10.dp))
                        Text(p.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AiInk, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Surface(color = if (keyFilled) AiOkBg else AiSurface2, shape = RoundedCornerShape(50)) {
                            Text(
                                if (keyFilled) "Siap dipakai" else "Belum ada key",
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = if (keyFilled) AiOkInk else AiMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (prov in Providers.list) {
                            PillChip(prov.name, prov.id == state.providerId) { state.selectProvider(prov.id) }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    FieldLabel("API key", if (p.requiresKey) "Tersimpan hanya di perangkat ini, langsung ke provider-nya." else "Boleh kosong untuk server lokal seperti Ollama.")
                    OutlinedTextField(
                        value = state.apiKey,
                        onValueChange = { state.setKeyField(it) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        placeholder = { Text("tempel API key di sini", color = AiMuted) },
                        visualTransformation = if (showKey) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Sembunyi" else "Lihat", fontSize = 13.sp) }
                        }
                    )
                    AnimatedVisibility(state.providerId == "custom") {
                        Column {
                            Spacer(Modifier.height(16.dp))
                            FieldLabel("Base URL", "Alamat server OpenAI-compatible milikmu.")
                            OutlinedTextField(
                                value = state.baseUrl,
                                onValueChange = { state.setBaseField(it) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                singleLine = true,
                                placeholder = { Text("https://api.openai.com/v1", color = AiMuted) }
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    FieldLabel("Model")
                    OutlinedTextField(
                        value = state.model,
                        onValueChange = { state.setModelField(it) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        placeholder = { Text(p.models.first(), color = AiMuted) }
                    )
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (m in p.models) {
                            PillChip(m, m == state.model) { state.selectModel(p.id, m) }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { state.testConnection() },
                        enabled = !state.testing,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = AiAccent, contentColor = Color.White)
                    ) {
                        if (state.testing) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(19.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Menghubungi provider…", fontSize = 15.sp)
                        } else {
                            Text("Tes koneksi", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    AnimatedVisibility(state.testStatus.isNotBlank()) {
                        val ok = state.testStatus.startsWith("Terhubung")
                        Row(
                            Modifier.padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(if (ok) AiOkBg else AiErrorBg).padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(if (ok) Icons.Filled.Check else Icons.Filled.Info, contentDescription = null, tint = if (ok) AiOkInk else AiErrorInk, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(9.dp))
                            Text(state.testStatus, fontSize = 13.sp, lineHeight = 18.sp, color = if (ok) AiOkInk else AiErrorInk)
                        }
                    }
                }
            }
            item {
                SectionTitle("Chat")
                Spacer(Modifier.height(12.dp))
                SettingsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Temperature", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AiInk, modifier = Modifier.weight(1f))
                        Surface(color = AiSurface2, shape = RoundedCornerShape(50)) {
                            Text(String.format(Locale.US, "%.1f", state.temperature), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AiInk, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                        }
                    }
                    Slider(
                        value = state.temperature,
                        onValueChange = { state.setTemp(it) },
                        valueRange = 0f..2f,
                        colors = SliderDefaults.colors(thumbColor = AiAccent, activeTrackColor = AiAccent, inactiveTrackColor = AiSurface2)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Akurat", fontSize = 12.sp, color = AiMuted)
                        Text("Seimbang", fontSize = 12.sp, color = AiMuted)
                        Text("Kreatif", fontSize = 12.sp, color = AiMuted)
                    }
                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = AiHair)
                    Spacer(Modifier.height(18.dp))
                    FieldLabel("System prompt", "Instruksi tetap yang mendampingi setiap percakapan.")
                    OutlinedTextField(
                        value = state.systemPrompt,
                        onValueChange = { state.setSys(it) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        minLines = 3
                    )
                }
            }
            item {
                SectionTitle("Umum")
                Spacer(Modifier.height(12.dp))
                SettingsCard {
                    FieldLabel("Nama kamu", "Dipakai untuk sapaan di layar chat.")
                    OutlinedTextField(
                        value = state.userNameTxt,
                        onValueChange = { state.setUserName(it) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        placeholder = { Text("Nama kamu", color = AiMuted) }
                    )
                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = AiHair)
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Streaming jawaban", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AiInk)
                            Spacer(Modifier.height(3.dp))
                            Text("Jawaban muncul kata per kata saat tiba.", fontSize = 13.sp, color = AiMuted, lineHeight = 18.sp)
                        }
                        Switch(
                            checked = state.streamingOn,
                            onCheckedChange = { state.applyStreaming(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AiAccent)
                        )
                    }
                }
            }
            item {
                SectionTitle("Data")
                Spacer(Modifier.height(12.dp))
                SettingsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Riwayat chat", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AiInk, modifier = Modifier.weight(1f))
                        Text(state.conversations.size.toString() + " percakapan", fontSize = 13.sp, color = AiMuted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Semua percakapan dan API key tersimpan lokal di perangkat ini.", fontSize = 13.sp, color = AiMuted, lineHeight = 18.sp)
                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = AiHair)
                    Spacer(Modifier.height(18.dp))
                    OutlinedButton(
                        onClick = { confirmWipe = true },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AiErrorInk)
                    ) { Text("Hapus semua data lokal", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.height(16.dp))
                Text("AI Chat v" + versionName + " · com.damar.aichat", fontSize = 12.sp, color = AiMuted, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Hapus semua data?") },
            text = { Text("Semua percakapan, API key, dan pengaturan di perangkat ini akan dihapus permanen.") },
            confirmButton = {
                TextButton(onClick = { confirmWipe = false; state.wipe() }) { Text("Hapus semua", color = AiErrorInk) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Batal") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(state: ChatState) {
    BackHandler { state.screen = "chat" }
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID")) }
    Column(Modifier.fillMaxSize().background(AiBg)) {
        ScreenHeader("Riwayat", onBack = { state.screen = "chat" }) {
            Button(
                onClick = { state.newChat() },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = AiAccent, contentColor = Color.White),
                modifier = Modifier.padding(end = 8.dp).height(46.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("Chat baru", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (state.conversations.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(Modifier.size(72.dp).background(AiSurface2, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Menu, contentDescription = null, tint = AiMuted, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(20.dp))
                Text("Belum ada percakapan", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AiInk)
                Spacer(Modifier.height(8.dp))
                Text("Chat yang kamu mulai akan muncul di sini.", fontSize = 14.sp, color = AiMuted)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                items(state.conversations) { conv ->
                    val provName = Providers.byId(conv.providerId).name
                    val dateStr = remember(conv.updatedAt) {
                        try { dateFmt.format(Date(conv.updatedAt)) } catch (e: Exception) { "" }
                    }
                    Surface(
                        color = AiSurface, shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, AiHair, RoundedCornerShape(24.dp))
                            .clickable { state.openConversation(conv) }
                            .then(Modifier.animateItem())
                    ) {
                        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 15.dp, bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(conv.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AiInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    provName + " · " + conv.model + " · " + dateStr,
                                    fontSize = 13.sp, color = AiMuted, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { state.deleteConversation(conv) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Hapus percakapan", tint = AiMuted, modifier = Modifier.size(21.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
