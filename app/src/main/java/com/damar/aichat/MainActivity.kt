package com.damar.aichat

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF4D6BFE),
                    background = Color(0xFFF7F7F5),
                    surface = Color.White,
                    surfaceVariant = Color(0xFFEDEDEB),
                    onSurface = Color(0xFF17181C)
                )
            ) { AiChatApp() }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, Modifier.padding(top = 30.dp, bottom = 10.dp), fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun CodeAwareText(text: String, onCopy: (String) -> Unit) {
    val parts = text.split("```")
    parts.forEachIndexed { idx, part ->
        if (idx % 2 == 1) {
            val trimmed = part.trim()
            val nl = trimmed.indexOf(10.toChar())
            var lang = "code"
            var body = trimmed
            if (nl > 0) {
                val first = trimmed.substring(0, nl).trim()
                if (first.length <= 24 && !first.contains(" ")) {
                    lang = first
                    body = trimmed.substring(nl + 1).trim()
                }
            }
            Surface(color = Color(0xFF17181C), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(lang, color = Color(0xFF9BA1AB), fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { onCopy(body) }) { Text("Salin kode", color = Color.White) }
                    }
                    SelectionContainer {
                        Text(body, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 14.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(14.dp))
                    }
                }
            }
        } else if (part.isNotBlank()) {
            SelectionContainer {
                Text(part.trim(), fontSize = 16.5.sp, lineHeight = 24.sp)
            }
        }
    }
}

@Composable
fun MessageBubble(msg: Msg, assistantName: String, onCopy: (String) -> Unit) {
    when (msg.role) {
        "user" -> Row(Modifier.fillMaxWidth(), Arrangement.End) {
            Surface(color = Color(0xFFEDEDEB), shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(0.86f)) {
                Text(msg.content, Modifier.padding(16.dp), fontSize = 16.5.sp, lineHeight = 23.sp)
            }
        }
        "error" -> Surface(color = Color(0xFFFDECEA), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Text(msg.content, Modifier.padding(14.dp), color = Color(0xFF9B2C2C), fontSize = 15.sp, lineHeight = 21.sp)
        }
        else -> Column(Modifier.fillMaxWidth()) {
            Text(assistantName, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF8A8F98))
            Spacer(Modifier.height(4.dp))
            if (msg.content.isBlank()) {
                Text("Menulis…", fontSize = 16.sp, color = Color(0xFF8A8F98))
            } else {
                CodeAwareText(msg.content, onCopy)
                Row {
                    TextButton(onClick = { onCopy(msg.content) }) { Text("Salin") }
                }
            }
        }
    }
}

fun appVersionLabel(ctx: android.content.Context): String {
    return try {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        "AI Chat " + (pi.versionName ?: "") + " (" + pi.versionCode + ")"
    } catch (e: Exception) { "AI Chat" }
}

@Composable
fun AiChatApp() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val clipboard = LocalClipboardManager.current
    var screen by remember { mutableStateOf("chat") }
    var activeProvider by remember { mutableStateOf(store.activeProvider) }
    var apiKeys by remember { mutableStateOf(Providers.list.associate { it.id to store.getKey(it.id) }) }
    var baseUrls by remember { mutableStateOf(Providers.list.associate { it.id to store.getBase(it.id, it.defaultBase) }) }
    var models by remember { mutableStateOf(Providers.list.associate { it.id to store.getModel(it.id, it.models.first()) }) }
    var temperature by remember { mutableStateOf(store.temperature) }
    var systemPrompt by remember { mutableStateOf(store.systemPrompt) }
    var userName by remember { mutableStateOf(store.userName) }
    var streamingOn by remember { mutableStateOf(store.streamingEnabled) }
    val conversations = remember { mutableStateListOf<Conversation>().apply { addAll(store.loadConversations()) } }
    var currentId by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf<List<Msg>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var handleRef by remember { mutableStateOf<ApiHandle?>(null) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showKeyNeeded by remember { mutableStateOf(false) }
    var showWipe by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID")) }
    val def = Providers.byId(activeProvider)
    val curModel = models[activeProvider] ?: def.models.first()
    val suggestions = listOf(
        "Jelaskan konsep ini dengan sederhana",
        "Tulis contoh kode JavaScript untuk menghitung jumlah kata dalam teks.",
        "Buatkan draf email yang sopan untuk meminta perpanjangan tenggat.",
        "Berikan 5 ide konten media sosial untuk kedai kopi kecil"
    );

    fun toast(msg: String) { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
    fun onCopyText(t: String) { clipboard.setText(AnnotatedString(t)); toast("Disalin") }

    fun persist() {
        val cid = currentId.ifEmpty { val n = UUID.randomUUID().toString(); currentId = n; n }
        val clean = messages.filter { it.role != "error" }
        if (clean.isEmpty()) { store.saveConversations(conversations.toList()); return }
        val title = clean.firstOrNull { it.role == "user" }?.content?.take(48) ?: "Chat baru"
        val existing = conversations.firstOrNull { it.id == cid }
        if (existing == null) {
            conversations.add(0, Conversation(cid, title, activeProvider, curModel, System.currentTimeMillis(), clean.toMutableList()))
        } else {
            existing.title = title
            existing.providerId = activeProvider
            existing.model = curModel
            existing.updatedAt = System.currentTimeMillis()
            existing.messages.clear()
            existing.messages.addAll(clean)
        }
        store.saveConversations(conversations.toList())
    }

    fun newChat() {
        if (sending) { handleRef?.cancel(); sending = false; handleRef = null }
        currentId = ""
        messages = emptyList()
        input = ""
        screen = "chat"
    }

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || sending) return
        val key = apiKeys[activeProvider] ?: ""
        if (def.requiresKey && key.isBlank()) { showKeyNeeded = true; return }
        val history = messages.filter { it.role == "user" || it.role == "assistant" } + Msg("user", text)
        messages = history + Msg("assistant", "")
        input = ""
        sending = true
        val apiMsgs = mutableListOf<Pair<String, String>>()
        if (systemPrompt.isNotBlank()) apiMsgs.add("system" to systemPrompt)
        apiMsgs.addAll(history.map { it.role to it.content })
        val base = baseUrls[activeProvider] ?: def.defaultBase
        val handle = ApiHandle()
        handleRef = handle
        val sb = StringBuilder()
        fun applyAssistant() {
            val cur = messages
            if (cur.isNotEmpty()) messages = cur.dropLast(1) + Msg("assistant", sb.toString())
        }
        ApiClient.streamChat(base, key, curModel, apiMsgs, temperature, handle,
            onToken = { t -> synchronized(sb) { sb.append(t) }; if (streamingOn) applyAssistant() },
            onDone = { applyAssistant(); sending = false; handleRef = null; persist() },
            onError = { msg ->
                sending = false
                handleRef = null
                val hasText = synchronized(sb) { sb.isNotEmpty() }
                if (hasText) { applyAssistant(); messages = messages + Msg("error", msg) }
                else if (messages.isNotEmpty()) messages = messages.dropLast(1) + Msg("error", msg)
                persist()
            })
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) {
            try { listState.scrollToItem(messages.size - 1) } catch (e: Exception) { }
        }
    }

    BackHandler(enabled = screen != "chat") { screen = "chat" }

    Surface(Modifier.fillMaxSize(), color = Color(0xFFF7F7F5)) {
        when (screen) {
            "settings" -> {
                var showKey by remember(activeProvider) { mutableStateOf(false) }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { screen = "chat" }) { Icon(Icons.Filled.ArrowBack, "Kembali") }
                        Text("Pengaturan", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                    SectionTitle("Provider & API Key")
                    Text(def.name + " · " + curModel, color = Color(0xFF8A8F98), fontSize = 15.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        Providers.list.forEach { p ->
                            val sel = p.id == activeProvider
                            Button(
                                onClick = { activeProvider = p.id; store.activeProvider = p.id; testResult = "" },
                                modifier = Modifier.padding(end = 8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (sel) Color(0xFF4D6BFE) else Color(0xFFEDEDEB), contentColor = if (sel) Color.White else Color(0xFF17181C))
                            ) { Text(p.name) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = apiKeys[activeProvider] ?: "",
                        onValueChange = { v -> val m = apiKeys.toMutableMap(); m[activeProvider] = v; apiKeys = m; store.setKey(activeProvider, v) },
                        label = { Text("API key " + def.name) },
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = showKey, onCheckedChange = { showKey = it })
                        Text("Lihat key", fontSize = 15.sp)
                    }
                    OutlinedTextField(
                        value = baseUrls[activeProvider] ?: def.defaultBase,
                        onValueChange = { v -> val m = baseUrls.toMutableMap(); m[activeProvider] = v; baseUrls = m; store.setBase(activeProvider, v) },
                        label = { Text("Base URL") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = curModel,
                        onValueChange = { v -> val m = models.toMutableMap(); m[activeProvider] = v; models = m; store.setModel(activeProvider, v) },
                        label = { Text("Model") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        def.models.forEach { mname ->
                            val sel = mname == curModel
                            Button(
                                onClick = { val m = models.toMutableMap(); m[activeProvider] = mname; models = m; store.setModel(activeProvider, mname) },
                                modifier = Modifier.padding(end = 8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (sel) Color(0xFF17181C) else Color(0xFFEDEDEB), contentColor = if (sel) Color.White else Color(0xFF17181C))
                            ) { Text(mname) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            testResult = "Menguji koneksi…"
                            ApiClient.testConnection(baseUrls[activeProvider] ?: def.defaultBase, apiKeys[activeProvider] ?: "") { testResult = it }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Tes koneksi") }
                    if (testResult.isNotEmpty()) Text(testResult, Modifier.padding(top = 8.dp), fontSize = 15.sp, color = Color(0xFF555B63))
                    SectionTitle("Chat")
                    Text("Temperature · " + String.format("%.1f", temperature), fontSize = 16.sp)
                    Slider(value = temperature, onValueChange = { temperature = it; store.temperature = it }, valueRange = 0f..2f, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = systemPrompt,
                        onValueChange = { systemPrompt = it; store.systemPrompt = it },
                        label = { Text("System prompt") },
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        shape = RoundedCornerShape(18.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = userName,
                        onValueChange = { userName = it; store.userName = it },
                        label = { Text("Nama kamu") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Streaming jawaban", Modifier.weight(1f), fontSize = 16.sp)
                        Switch(checked = streamingOn, onCheckedChange = { streamingOn = it; store.streamingEnabled = it })
                    }
                    SectionTitle("Data")
                    Button(
                        onClick = { showWipe = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFDECEA), contentColor = Color(0xFF9B2C2C))
                    ) { Text("Hapus semua data lokal") }
                    Text(
                        appVersionLabel(ctx),
                        Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 40.dp),
                        fontSize = 14.sp,
                        color = Color(0xFF8A8F98)
                    )
                }
            }
            "history" -> {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { screen = "chat" }) { Icon(Icons.Filled.ArrowBack, "Kembali") }
                        Text("Riwayat", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Button(onClick = { newChat() }) { Text("Chat baru") }
                    }
                    if (conversations.isEmpty()) {
                        Text("Belum ada riwayat chat.", Modifier.padding(20.dp), color = Color(0xFF8A8F98), fontSize = 16.sp)
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(conversations, key = { it.id }) { c ->
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        Modifier.weight(1f).padding(10.dp)
                                    ) {
                                        Text(c.title, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                        Spacer(Modifier.height(3.dp))
                                        Text(Providers.byId(c.providerId).name + " · " + c.model + " · " + dateFmt.format(Date(c.updatedAt)), fontSize = 13.sp, color = Color(0xFF8A8F98), maxLines = 1)
                                    }
                                    TextButton(onClick = {
                                        currentId = c.id
                                        messages = c.messages.toList()
                                        activeProvider = c.providerId
                                        store.activeProvider = c.providerId
                                        screen = "chat"
                                    }) { Text("Buka") }
                                    IconButton(onClick = {
                                        conversations.remove(c)
                                        store.saveConversations(conversations.toList())
                                        if (currentId == c.id) newChat()
                                    }) { Icon(Icons.Filled.Delete, "Hapus riwayat") }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { screen = "history" }) { Icon(Icons.Filled.Menu, "Riwayat") }
                        TextButton(onClick = { showModelPicker = true }) {
                            Text(curModel, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF17181C), maxLines = 1)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { newChat() }) { Icon(Icons.Filled.Add, "Chat baru") }
                        TextButton(onClick = { screen = "settings" }) { Text("Pengaturan") }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (messages.isEmpty()) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp)) {
                                Text("Halo, " + userName.ifBlank { "kamu" } + ".", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(10.dp))
                                Text("Tanya apa saja, dengan API key milikmu.", fontSize = 17.sp, color = Color(0xFF8A8F98))
                                Spacer(Modifier.height(28.dp))
                                Text("Mulai dengan", fontSize = 15.sp, color = Color(0xFF8A8F98))
                                Spacer(Modifier.height(10.dp))
                                suggestions.forEach { s ->
                                    Surface(
                                        color = Color.White,
                                        shape = RoundedCornerShape(22.dp),
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                                    ) {
                                        TextButton(onClick = { send(s) }, modifier = Modifier.fillMaxWidth()) {
                                            Text(s, Modifier.fillMaxWidth(), fontSize = 16.sp, color = Color(0xFF17181C))
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                                items(messages) { m -> MessageBubble(m, def.name) { onCopyText(it) } }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            placeholder = { Text("Tanya apa saja…") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(28.dp),
                            maxLines = 5
                        )
                        Spacer(Modifier.width(8.dp))
                        if (sending) {
                            Button(onClick = { handleRef?.cancel(); sending = false; handleRef = null; persist() }) { Text("Stop") }
                        } else {
                            Button(onClick = { send(input) }, enabled = input.isNotBlank()) { Text("Kirim") }
                        }
                    }
                    Text(def.name + " · " + curModel, Modifier.fillMaxWidth().padding(bottom = 12.dp), fontSize = 13.sp, color = Color(0xFF8A8F98), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        if (showModelPicker) {
            AlertDialog(
                onDismissRequest = { showModelPicker = false },
                title = { Text("Pilih model") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Providers.list.forEach { p ->
                            Text(p.name, Modifier.padding(top = 14.dp, bottom = 4.dp), fontWeight = FontWeight.SemiBold, color = Color(0xFF4D6BFE))
                            p.models.forEach { mname ->
                                TextButton(
                                    onClick = {
                                        activeProvider = p.id
                                        store.activeProvider = p.id
                                        val mm = models.toMutableMap(); mm[p.id] = mname; models = mm
                                        store.setModel(p.id, mname)
                                        showModelPicker = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(mname, Modifier.fillMaxWidth()) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showModelPicker = false }) { Text("Tutup") } }
            )
        }
        if (showKeyNeeded) {
            AlertDialog(
                onDismissRequest = { showKeyNeeded = false },
                title = { Text("API key belum diatur") },
                text = { Text("Chat ini memakai API key milikmu sendiri. Atur key " + def.name + " dulu di Pengaturan.") },
                confirmButton = { TextButton(onClick = { showKeyNeeded = false; screen = "settings" }) { Text("Buka Pengaturan") } },
                dismissButton = { TextButton(onClick = { showKeyNeeded = false }) { Text("Nanti") } }
            )
        }
        if (showWipe) {
            AlertDialog(
                onDismissRequest = { showWipe = false },
                title = { Text("Hapus semua data?") },
                text = { Text("Semua API key, pengaturan, dan riwayat chat di perangkat ini akan dihapus.") },
                confirmButton = {
                    TextButton(onClick = {
                        store.wipeAll()
                        conversations.clear()
                        apiKeys = Providers.list.associate { it.id to "" }
                        baseUrls = Providers.list.associate { it.id to it.defaultBase }
                        models = Providers.list.associate { it.id to it.models.first() }
                        activeProvider = "deepseek"
                        messages = emptyList()
                        currentId = ""
                        showWipe = false
                        toast("Data lokal dihapus")
                    }) { Text("Hapus") }
                },
                dismissButton = { TextButton(onClick = { showWipe = false }) { Text("Batal") } }
            )
        }
    }
}
