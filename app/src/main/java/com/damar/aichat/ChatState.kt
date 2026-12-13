package com.damar.aichat

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class ChatStateFactory(private val store: Store) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = ChatState(store) as T
}

class ChatState(val store: Store) : ViewModel() {

    var screen by mutableStateOf("chat")
        private set
    var providerId by mutableStateOf(store.activeProvider)
        private set
    var apiKey by mutableStateOf("")
        private set
    var baseUrl by mutableStateOf("")
        private set
    var model by mutableStateOf("")
        private set
    var temperature by mutableStateOf(store.temperature)
        private set
    var systemPrompt by mutableStateOf(store.systemPrompt)
        private set
    var userNameTxt by mutableStateOf(store.userName)
        private set
    var streamingOn by mutableStateOf(store.streamingEnabled)
        private set
    var testStatus by mutableStateOf("")
        private set
    var testOk by mutableStateOf(false)
        private set
    var testing by mutableStateOf(false)
        private set
    var streaming by mutableStateOf(false)
        private set
    var showKeyDialog by mutableStateOf(false)
        private set
    var draft by mutableStateOf("")
        private set
    var themeMode by mutableStateOf(store.themeMode)
        private set
    var convId: String? = null
        private set
    var thinkingLevel by mutableStateOf(store.thinking)
        private set
    var showReasoning by mutableStateOf(store.showReasoning)
        private set
    var allowBlob by mutableStateOf(store.allowBlob)
        private set
    var allowHtml by mutableStateOf(store.allowHtml)
        private set
    var allowWidget by mutableStateOf(store.allowWidget)
        private set

    val messages = mutableStateListOf<Msg>()
    val conversations = mutableStateListOf<Conversation>()
    val attachments = mutableStateListOf<Attachment>()

    private var handle: ApiHandle? = null
    private var testToken = 0
    private val main = Handler(Looper.getMainLooper())
    private val widgetVars = mutableMapOf<String, SnapshotStateMap<String, DilVal>>()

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

    // ---------- navigasi ----------
    fun go(target: String) {
        if (target == "chat") showKeyDialog = false
        screen = target
    }

    fun dismissKeyDialog() { showKeyDialog = false }

    fun onDraft(v: String) { draft = v }

    override fun onCleared() {
        handle?.cancel()
        super.onCleared()
    }

    // ---------- provider & pengaturan ----------
    fun selectProvider(id: String) {
        if (id == providerId) return
        providerId = id
        store.activeProvider = id
        testStatus = ""
        testOk = false
        reloadProviderFields()
    }

    fun selectModel(pid: String, m: String) {
        if (pid != providerId) selectProvider(pid)
        model = m
        store.setModel(pid, m)
    }

    fun setKeyField(v: String) {
        apiKey = v
        store.setKey(providerId, v)
    }

    fun setBaseField(v: String) {
        baseUrl = v
        store.setBase(providerId, v)
    }

    fun setModelField(v: String) {
        model = v
        store.setModel(providerId, v)
    }

    fun setTemp(v: Float) {
        temperature = v.coerceIn(0f, 2f)
    }

    fun commitTemp() {
        store.temperature = temperature
    }

    fun setSys(v: String) {
        systemPrompt = v
        store.systemPrompt = v
    }

    fun setUserName(v: String) {
        userNameTxt = v
        store.userName = v
    }

    fun applyStreaming(v: Boolean) {
        streamingOn = v
        store.streamingEnabled = v
    }

    fun setTheme(mode: String) {
        themeMode = mode
        store.themeMode = mode
    }

    fun setThinking(level: String) {
        thinkingLevel = level
        store.thinking = level
    }

    fun applyReasoning(v: Boolean) {
        showReasoning = v
        store.showReasoning = v
    }

    fun applyBlob(v: Boolean) { allowBlob = v; store.allowBlob = v }
    fun applyHtml(v: Boolean) { allowHtml = v; store.allowHtml = v }
    fun applyWidget(v: Boolean) { allowWidget = v; store.allowWidget = v }

    fun testConnection() {
        if (testing) return
        testing = true
        testStatus = ""
        val p = provider()
        val token = ++testToken
        ApiClient.testConnection(baseUrl, apiKey, model, p.anthropic) { result, ok ->
            main.post {
                if (token != testToken) return@post
                testing = false
                testStatus = result
                testOk = ok
            }
        }
    }

    // ---------- lampiran ----------
    fun addAttachment(a: Attachment) {
        if (attachments.size >= 6) return
        attachments.add(a)
    }

    fun removeAttachment(id: String) {
        attachments.removeAll { it.id == id }
    }

    fun clearAttachments() { attachments.clear() }

    // ---------- state widget ----------
    fun dilVars(key: String, doc: DilDoc): SnapshotStateMap<String, DilVal> {
        widgetVars[key]?.let { return it }
        val map = mutableStateMapOf<String, DilVal>()
        map.putAll(DilParser.initVars(doc))
        widgetVars[key] = map
        return map
    }

    // ---------- chat ----------
    fun sendText(text: String) {
        val t = text.trim()
        if ((t.isEmpty() && attachments.isEmpty()) || streaming) return
        if (provider().requiresKey && apiKey.isBlank()) {
            showKeyDialog = true
            return
        }
        val atts = attachments.toList()
        var bubble = t
        if (atts.isNotEmpty()) {
            val note = atts.joinToString("\n") { "📎 " + it.name }
            bubble = if (t.isBlank()) note else t + "\n\n" + note
        }
        messages.add(Msg(role = "user", content = bubble, providerId = providerId, atts = atts))
        draft = ""
        attachments.clear()
        sendInternal()
    }

    fun regenerate() {
        if (streaming) return
        if (provider().requiresKey && apiKey.isBlank()) {
            showKeyDialog = true
            return
        }
        var lastUser = -1
        for (i in messages.indices) if (messages[i].role == "user") lastUser = i
        if (lastUser < 0) return
        while (messages.size > lastUser + 1) messages.removeAt(messages.size - 1)
        sendInternal()
    }

    fun dismissError(msg: Msg) {
        messages.removeAll { it.id == msg.id }
    }

    private fun apiText(m: Msg): String {
        if (m.atts.isEmpty()) return m.content
        val sb = StringBuilder(m.content)
        for (a in m.atts) {
            if (a.kind == "text" && a.text.isNotBlank()) {
                sb.append("\n\n--- berkas: ").append(a.name).append(" ---\n").append(a.text)
            }
        }
        return sb.toString()
    }

    private fun buildSystem(): String {
        val sb = StringBuilder(
            "Kamu TIDAK punya akses ke berkas, folder, kamera, atau internet di perangkat pengguna. " +
                "Jangan pernah mengaku bisa membuka atau membaca folder perangkat; " +
                "pengguna hanya bisa melampirkan berkas lewat tombol +.\n\n"
        )
        sb.append(systemPrompt)
        val caps = capabilityInstructions()
        if (caps.isNotBlank()) sb.append("\n\n").append(caps)
        val p = provider()
        if (p.reasoning == "prompt" && thinkingLevel != "auto") {
            sb.append("\n\n").append(thinkingPrompt())
        }
        return sb.toString()
    }

    private fun thinkingPrompt(): String {
        val depth = when (thinkingLevel) {
            "low" -> "singkat dan langsung"
            "high" -> "mendalam, pertimbangkan beberapa sudut pandang dan periksa ulang"
            else -> "secukupnya, fokus pada langkah penting"
        }
        return "Sebelum menjawab, berpikirlah $depth. Tulis proses berpikir itu di dalam tag <thinking> dan </thinking>, " +
            "lalu tulis jawaban final SETELAH tag penutup. Jangan pernah menyebut tag atau proses ini kepada pengguna."
    }

    private fun capabilityInstructions(): String {
        val sb = StringBuilder()
        sb.append("Kamu bisa menyisipkan blok khusus di jawabanmu. Gunakan hanya kalau benar-benar membantu, jangan menyebut nama blok ke pengguna.\n")
        if (allowBlob) {
            sb.append("- Teks atau kode panjang yang perlu disalin/diunduh: gunakan fence bertanda blob dengan title berisi nama berkas, contoh:\n")
            sb.append("\u0060\u0060\u0060blob title=\"catatan.md\" lang=markdown\n...isi...\n\u0060\u0060\u0060\n")
        }
        if (allowHtml) {
            sb.append("- Halaman HTML siap tampil (laporan, tabel, halaman sederhana): gunakan fence html dengan title nama berkas .html, isi HTML lengkap. Jangan pakai JavaScript untuk mengakses internet.\n")
            sb.append("\u0060\u0060\u0060html title=\"laporan.html\"\n<!doctype html>...\n\u0060\u0060\u0060\n")
        }
        if (allowWidget) {
            sb.append("- Widget statis atau interaktif: gunakan fence widget berisi DIL. Untuk tema gelap gunakan background=\"dark\" pada box terluar. Untuk indikator statis gunakan <progress label=\"Penyimpanan\" value={68} /> tanpa slider atau state. Contoh interaktif:\n")
            sb.append("\u0060\u0060\u0060widget title=\"Kontrol\"\n")
            sb.append("{@body const [count, setCount] = DIL.useState(0)}\n")
            sb.append("{@body const [active, setActive] = DIL.useState(true)}\n")
            sb.append("{@body const [volume, setVolume] = DIL.useState(50)}\n")
            sb.append("<box border radius=\"2xl\" padding={3} gap={3}>\n")
            sb.append("  <row justify=\"between\">**Judul**<badge color=\"success\">Aktif</badge></row>\n")
            sb.append("  <title size=\"2xl\">{count}</title>\n")
            sb.append("  <button onClick={() => setCount(count + 1)}>Tambah</button>\n")
            sb.append("  <checkbox checked={active} onChange={setActive}>Pilihan</checkbox>\n")
            sb.append("  <text>Volume {volume}%</text>\n")
            sb.append("  <slider min={0} max={100} step={1} value={volume} onChange={setVolume} />\n")
            sb.append("</box>\n\u0060\u0060\u0060\n")
            sb.append("Tag: box row col grid grid-item title text badge button checkbox slider progress divider spacer. Atribut: border radius padding gap justify align columns size color weight variant background width height checked min max value step label. Jangan pakai HTML, map, loop, atau fetch di dalam widget.\n")
            sb.append("ATURAN PENTING: tulis deklarasi state HANYA satu per baris dengan format {@body const [nama, setNama] = DIL.useState(nilai)}. Jangan membuat objek {}, fungsi dengan kurung kurawal, JSON.stringify, map, loop, if, atau push. Nilai awal harus angka, teks, atau true/false sederhana.\n")
        }
        return sb.toString().trim()
    }

    private fun sendInternal() {
        val streamOn = streamingOn
        val activeProvider = providerId
        val p = provider()
        val promptThink = p.reasoning == "prompt" && thinkingLevel != "auto"
        val contentBuf = StringBuilder()
        val reasoningBuf = StringBuilder()
        val rawBuf = StringBuilder()
        var thinkMs = 0L
        val startedAt = System.currentTimeMillis()

        messages.add(Msg(role = "assistant", content = "", providerId = activeProvider))
        streaming = true
        val h = ApiHandle()
        handle = h

        val history = mutableListOf<ChatMsg>()
        val sys = buildSystem()
        if (sys.isNotBlank()) history.add(ChatMsg("system", sys))
        val visible = messages.dropLast(1).filter { it.role == "user" || it.role == "assistant" }
        for (m in visible) {
            if (m.content.isBlank() && m.atts.isEmpty()) continue
            val images = if (m.role == "user") m.atts.filter { it.isImage }.map { it.mime to it.base64 } else emptyList()
            history.add(ChatMsg(m.role, apiText(m), images))
        }

        fun pushUi() {
            main.post {
                if (handle !== h) return@post
                val idx = messages.lastIndex
                if (idx >= 0 && messages[idx].role == "assistant") {
                    val c = if (promptThink) contentBuf.toString() else contentBuf.toString()
                    messages[idx] = messages[idx].copy(
                        content = c,
                        reasoning = reasoningBuf.toString().trim(),
                        thinkMs = thinkMs
                    )
                }
            }
        }

        ApiClient.streamChat(
            baseUrl, apiKey, model, history, temperature, thinkingLevel, p, h,
            onToken = { token ->
                rawBuf.append(token)
                if (promptThink) {
                    val parts = splitThinking(rawBuf.toString())
                    if (parts.third && thinkMs == 0L) thinkMs = System.currentTimeMillis() - startedAt
                    contentBuf.setLength(0)
                    contentBuf.append(parts.first)
                    reasoningBuf.setLength(0)
                    reasoningBuf.append(parts.second)
                } else {
                    contentBuf.append(token)
                }
                if (streamOn) pushUi()
            },
            onReasoning = { chunk ->
                if (thinkMs == 0L) thinkMs = System.currentTimeMillis() - startedAt
                if (!promptThink) reasoningBuf.append(chunk)
                if (streamOn) pushUi()
            },
            onDone = {
                main.post {
                    if (handle !== h) return@post
                    streaming = false
                    handle = null
                    val idx = messages.lastIndex
                    if (idx >= 0 && messages[idx].role == "assistant") {
                        val finalContent = contentBuf.toString()
                        if (thinkMs == 0L && reasoningBuf.isNotEmpty()) thinkMs = System.currentTimeMillis() - startedAt
                        if (finalContent.isBlank() && reasoningBuf.isBlank()) {
                            messages[idx] = Msg(
                                role = "error",
                                content = "Provider tidak mengirim jawaban. Coba lagi, atau ganti model.",
                                providerId = activeProvider
                            )
                        } else {
                            messages[idx] = messages[idx].copy(
                                content = finalContent,
                                reasoning = reasoningBuf.toString().trim(),
                                thinkMs = thinkMs
                            )
                        }
                    }
                    saveCurrent()
                }
            },
            onError = { err ->
                main.post {
                    if (handle !== h) return@post
                    streaming = false
                    handle = null
                    val idx = messages.lastIndex
                    val text = contentBuf.toString()
                    if (idx >= 0 && messages[idx].role == "assistant") {
                        if (text.isBlank() && reasoningBuf.isBlank()) {
                            messages[idx] = Msg(role = "error", content = err, providerId = activeProvider)
                        } else {
                            messages[idx] = messages[idx].copy(
                                content = text, reasoning = reasoningBuf.toString().trim(), thinkMs = thinkMs
                            )
                            messages.add(Msg(role = "error", content = err, providerId = activeProvider))
                        }
                    } else {
                        messages.add(Msg(role = "error", content = err, providerId = activeProvider))
                    }
                    saveCurrent()
                }
            }
        )
    }

    fun stopStreaming() {
        val h = handle
        handle = null
        h?.cancel()
        streaming = false
        val idx = messages.lastIndex
        if (idx >= 0 && messages[idx].role == "assistant") {
            val m = messages[idx]
            if (m.content.isBlank() && m.reasoning.isBlank()) messages.removeAt(idx)
            else messages[idx] = m.copy(content = m.content + if (m.content.isBlank()) "" else "\n\n_(dihentikan)_")
        }
        saveCurrent()
    }

    fun saveCurrent() {
        val snapshot = messages.filter { it.role != "error" && (it.content.isNotBlank() || it.reasoning.isNotBlank()) }
        if (snapshot.isEmpty()) return
        val firstUser = snapshot.firstOrNull { it.role == "user" }?.content ?: "Chat baru"
        val title = firstUser.replace("\n", " ").take(46)
        val now = System.currentTimeMillis()
        val existing = conversations.firstOrNull { it.id == convId }
        if (existing != null) {
            conversations.remove(existing)
            existing.title = title
            existing.providerId = providerId
            existing.model = model
            existing.updatedAt = now
            existing.messages.clear()
            existing.messages.addAll(snapshot)
            conversations.add(0, existing)
        } else {
            val id = now.toString()
            convId = id
            conversations.add(0, Conversation(id, title, providerId, model, now, snapshot.toMutableList()))
        }
        while (conversations.size > Store.MAX_CONVERSATIONS) {
            val removed = conversations.removeAt(conversations.size - 1)
            if (removed.id == convId) convId = null
        }
        store.saveConversations(conversations)
    }

    fun newChat() {
        handle?.cancel()
        handle = null
        streaming = false
        testing = false
        testStatus = ""
        convId = null
        messages.clear()
        attachments.clear()
        widgetVars.clear()
        draft = ""
        screen = "chat"
    }

    fun openConversation(c: Conversation) {
        handle?.cancel()
        handle = null
        streaming = false
        convId = c.id
        providerId = c.providerId
        store.activeProvider = c.providerId
        reloadProviderFields()
        if (c.model.isNotBlank()) model = c.model
        messages.clear()
        messages.addAll(c.messages)
        attachments.clear()
        widgetVars.clear()
        draft = ""
        screen = "chat"
    }

    fun deleteConversation(c: Conversation) {
        conversations.removeAll { it.id == c.id }
        if (convId == c.id) {
            convId = null
            if (messages.isNotEmpty()) messages.clear()
        }
        store.saveConversations(conversations)
    }

    fun wipe() {
        handle?.cancel()
        handle = null
        streaming = false
        testing = false
        testStatus = ""
        store.wipeAll()
        conversations.clear()
        messages.clear()
        attachments.clear()
        widgetVars.clear()
        convId = null
        draft = ""
        providerId = "deepseek"
        temperature = 0.7f
        systemPrompt = Providers.DEFAULT_SYSTEM_PROMPT
        userNameTxt = Providers.DEFAULT_USER_NAME
        streamingOn = true
        thinkingLevel = "auto"
        showReasoning = true
        allowBlob = true
        allowHtml = true
        allowWidget = true
        themeMode = store.themeMode
        reloadProviderFields()
        screen = "chat"
    }
}

private val openThinkRe = Regex("<thinking>", RegexOption.IGNORE_CASE)
private val closeThinkRe = Regex("</thinking>", RegexOption.IGNORE_CASE)

/** Pisahkan tag <thinking>...</thinking> dari jawaban. */
fun splitThinking(raw: String): Triple<String, String, Boolean> {
    val open = openThinkRe.find(raw) ?: return Triple(raw, "", true)
    val after = raw.substring(open.range.last + 1)
    val close = closeThinkRe.find(after)
    return if (close == null) {
        Triple("", after.trim(), false)
    } else {
        Triple(after.substring(close.range.last + 1).trimStart(), after.substring(0, close.range.first).trim(), true)
    }
}
