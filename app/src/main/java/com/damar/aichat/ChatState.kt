package com.damar.aichat

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    val messages = mutableStateListOf<Msg>()
    val conversations = mutableStateListOf<Conversation>()

    private var handle: ApiHandle? = null
    private val main = Handler(Looper.getMainLooper())
    private val pendingSaves = mutableMapOf<String, Runnable>()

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

    // ---------- draft composer ----------
    fun setDraft(v: String) { draft = v }

    // ---------- penyimpanan tertunda ----------
    private fun scheduleSave(tag: String, action: () -> Unit) {
        pendingSaves.remove(tag)?.let { main.removeCallbacks(it) }
        val r = Runnable {
            pendingSaves.remove(tag)
            action()
        }
        pendingSaves[tag] = r
        main.postDelayed(r, 380)
    }

    private fun flushSaves() {
        val copy = pendingSaves.toMap()
        pendingSaves.clear()
        copy.forEach { (_, r) -> main.removeCallbacks(r); r.run() }
    }

    override fun onCleared() {
        flushSaves()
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
        scheduleSave("model") { store.setModel(pid, m) }
    }

    fun setKeyField(v: String) {
        apiKey = v
        scheduleSave("key") { store.setKey(providerId, v) }
    }

    fun setBaseField(v: String) {
        baseUrl = v
        scheduleSave("base") { store.setBase(providerId, v) }
    }

    fun setModelField(v: String) {
        model = v
        scheduleSave("model") { store.setModel(providerId, v) }
    }

    fun setTemp(v: Float) {
        temperature = v
        store.temperature = v
    }

    fun setSys(v: String) {
        systemPrompt = v
        scheduleSave("sys") { store.systemPrompt = v }
    }

    fun setUserName(v: String) {
        userNameTxt = v
        scheduleSave("name") { store.userName = v }
    }

    fun applyStreaming(v: Boolean) {
        streamingOn = v
        store.streamingEnabled = v
    }

    fun setTheme(mode: String) {
        themeMode = mode
        store.themeMode = mode
    }

    fun testConnection() {
        if (testing) return
        testing = true
        testStatus = ""
        val p = provider()
        ApiClient.testConnection(baseUrl, apiKey, model, p.anthropic) { result, ok ->
            main.post {
                testing = false
                testStatus = result
                testOk = ok
            }
        }
    }

    // ---------- chat ----------
    fun sendText(text: String) {
        val t = text.trim()
        if (t.isEmpty() || streaming) return
        if (provider().requiresKey && apiKey.isBlank()) {
            showKeyDialog = true
            return
        }
        messages.add(Msg(role = "user", content = t, providerId = providerId))
        draft = ""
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

    private fun sendInternal() {
        val streamOn = streamingOn
        val pending = StringBuilder()
        val activeProvider = providerId
        messages.add(Msg(role = "assistant", content = "", providerId = activeProvider))
        streaming = true
        val h = ApiHandle()
        handle = h

        val history = mutableListOf<Pair<String, String>>()
        if (systemPrompt.isNotBlank()) history.add(Pair("system", systemPrompt))
        for (m in messages) {
            if (m.role == "user" || m.role == "assistant") {
                if (m.content.isNotBlank()) history.add(Pair(m.role, m.content))
            }
        }

        ApiClient.streamChat(
            baseUrl, apiKey, model, history, temperature, provider().anthropic, h,
            onToken = { token ->
                main.post {
                    if (handle !== h) return@post
                    if (streamOn) {
                        val idx = messages.lastIndex
                        if (idx >= 0 && messages[idx].role == "assistant") {
                            messages[idx] = messages[idx].copy(content = messages[idx].content + token)
                        }
                    } else {
                        pending.append(token)
                    }
                }
            },
            onDone = {
                main.post {
                    if (handle !== h) return@post
                    streaming = false
                    handle = null
                    val idx = messages.lastIndex
                    if (idx >= 0 && messages[idx].role == "assistant") {
                        val text = if (streamOn) messages[idx].content else pending.toString()
                        if (text.isBlank()) {
                            messages.removeAt(idx)
                        } else {
                            messages[idx] = messages[idx].copy(content = text)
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
                    if (idx >= 0 && messages[idx].role == "assistant") {
                        val text = if (streamOn) messages[idx].content else pending.toString()
                        if (text.isBlank()) {
                            messages[idx] = Msg(role = "error", content = err, providerId = activeProvider)
                        } else {
                            messages[idx] = messages[idx].copy(content = text)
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
            if (messages[idx].content.isBlank()) messages.removeAt(idx)
            else messages[idx] = messages[idx].copy(content = messages[idx].content + "\n\n_(dihentikan)_")
        }
        saveCurrent()
    }

    fun saveCurrent() {
        val snapshot = messages.filter { it.role != "error" && it.content.isNotBlank() }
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
        convId = null
        draft = ""
        providerId = "deepseek"
        temperature = 0.7f
        systemPrompt = Providers.DEFAULT_SYSTEM_PROMPT
        userNameTxt = Providers.DEFAULT_USER_NAME
        streamingOn = true
        themeMode = store.themeMode
        reloadProviderFields()
        screen = "chat"
    }
}