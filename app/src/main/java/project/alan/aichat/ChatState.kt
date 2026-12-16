package project.alan.aichat

import android.content.Context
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

    var updateAuto by mutableStateOf(store.updateCheck)
        private set
    var updateRelease by mutableStateOf<UpdateRelease?>(null)
        private set
    var updateChecking by mutableStateOf(false)
        private set
    var updateStatus by mutableStateOf("")
        private set
    private var startupChecked = false

    var screen by mutableStateOf("chat")
        private set
    var drawerOpen by mutableStateOf(false)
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
    var editId by mutableStateOf<String?>(null)
        private set
    var setupPrompt by mutableStateOf(false)
        private set
    var setupPromptDismissed by mutableStateOf(store.setupPromptDismissed)
        private set
    var autoTest by mutableStateOf(store.autoTestModels)
        private set
    var allowWebSearch by mutableStateOf(store.allowWebSearch)
        private set
    var fetchingModels by mutableStateOf(false)
        private set
    var fetchingModelsFor by mutableStateOf<String?>(null)
        private set
    var testingModelsFor by mutableStateOf<String?>(null)
        private set
    var updateReadyVersion by mutableStateOf(store.updateVersion)
        private set

    /** Status hasil muat/uji model per provider supaya tidak tercampur antar provider. */
    private val modelStatusByProvider = mutableStateMapOf<String, String>()
    private val singleTestCounts = mutableStateMapOf<String, Int>()

    /** Naik saat semua data dihapus; callback async dari generasi lama diabaikan. */
    var epoch: Int = 0
        private set

    var messages by mutableStateOf(mutableStateListOf<Msg>(), androidx.compose.runtime.referentialEqualityPolicy())
        private set
    val conversations = mutableStateListOf<Conversation>()
    val attachments = mutableStateListOf<Attachment>()

    /** Daftar pesan per percakapan yang punya proses AI berjalan (tetap hidup saat sesi diganti). */
    private val liveLists = mutableMapOf<String, androidx.compose.runtime.snapshots.SnapshotStateList<Msg>>()

    var runningConvId by mutableStateOf<String?>(null)
        private set

    private var handle: ApiHandle? = null
    private var testToken = 0
    private val main = Handler(Looper.getMainLooper())
    private val widgetVars = mutableMapOf<String, SnapshotStateMap<String, DilVal>>()

    init {
        Providers.replaceAll(store.loadProviders())
        if (Providers.list.none { it.id == providerId }) providerId = Providers.list.first().id
        conversations.addAll(store.loadConversations())
        reloadProviderFields()
    }

    fun providers(): List<ProviderConfig> = Providers.list

    fun provider(): ProviderConfig = Providers.byId(providerId)

    fun providerName(id: String): String = Providers.byId(id).name

    private val modelHealthVersions = mutableMapOf<String, Int>()

    fun modelWorking(pid: String, name: String): Boolean {
        val p = Providers.list.firstOrNull { it.id == pid } ?: return false
        return p.enabled && p.baseUrl.isNotBlank() &&
            (!p.requiresKey || (if (pid == providerId) apiKey else store.getKey(pid)).isNotBlank()) &&
            p.models.firstOrNull { it.name == name }?.ok == true
    }

    private fun healthVersion(pid: String): Int = modelHealthVersions[pid] ?: 0

    private fun healthCurrent(p: ProviderConfig, version: Int): Boolean =
        Providers.list.firstOrNull { it.id == p.id } === p && healthVersion(p.id) == version

    private fun invalidateModelHealth(pid: String) {
        modelHealthVersions[pid] = healthVersion(pid) + 1
        val p = Providers.list.firstOrNull { it.id == pid } ?: return
        for (i in p.models.indices) p.models[i] = p.models[i].copy(ok = null, ms = 0L, note = "")
        saveProviders()
    }

    fun isConfigured(): Boolean {
        val p = provider()
        return p.baseUrl.isNotBlank() && model.isNotBlank() && (!p.requiresKey || apiKey.isNotBlank())
    }

    fun reloadProviderFields() {
        val p = provider()
        apiKey = store.getKey(p.id)
        baseUrl = p.baseUrl
        val stored = store.getModel(p.id, "")
        model = if (stored.isNotBlank()) stored
        else (p.visibleModels().firstOrNull()?.name ?: p.models.firstOrNull()?.name ?: "")
    }

    // ---------- navigasi ----------
    fun go(target: String) {
        if (target == "history") {
            showKeyDialog = false
            screen = "chat"
            drawerOpen = true
            return
        }
        if (target == "chat") showKeyDialog = false
        drawerOpen = false
        screen = target
    }

    fun openDrawer() { drawerOpen = true }
    fun closeDrawer() { drawerOpen = false }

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

    /** Simpan API key; false kalau enkripsi gagal (nilai lama tidak diubah). */
    fun setKeyField(v: String): Boolean {
        if (!store.setKey(providerId, v)) return false
        if (v != apiKey) invalidateModelHealth(providerId)
        apiKey = v
        return true
    }

    fun setBaseField(v: String) {
        if (v != baseUrl) invalidateModelHealth(providerId)
        baseUrl = v
        store.setBase(providerId, v)
    }

    fun setModelField(v: String) {
        model = v
        store.setModel(providerId, v)
    }

    fun saveProviders() { store.saveProviders(Providers.list) }

    fun setProviderName(id: String, name: String) {
        if (name.isBlank()) return
        Providers.byId(id).name = name.trim()
        saveProviders()
    }

    fun setProviderBase(id: String, url: String) {
        if (Providers.byId(id).baseUrl != url.trim()) invalidateModelHealth(id)
        Providers.byId(id).baseUrl = url.trim()
        if (id == providerId) baseUrl = url.trim()
        saveProviders()
    }

    fun setProviderType(id: String, type: String) {
        if (Providers.byId(id).apiType != type) invalidateModelHealth(id)
        Providers.byId(id).apiType = type
        saveProviders()
    }

    fun setProviderRequiresKey(id: String, v: Boolean) {
        if (Providers.byId(id).requiresKey != v) invalidateModelHealth(id)
        Providers.byId(id).requiresKey = v
        saveProviders()
    }

    fun addProvider(name: String, base: String, type: String): String {
        val id = "p" + System.currentTimeMillis().toString().takeLast(6)
        Providers.list.add(ProviderConfig(id, name.ifBlank { "Provider baru" }, base.trim(), type, true))
        saveProviders()
        return id
    }

    fun removeProvider(id: String) {
        if (Providers.list.size <= 1) return
        Providers.list.removeAll { it.id == id }
        if (providerId == id) {
            providerId = Providers.list.first().id
            store.activeProvider = providerId
            reloadProviderFields()
        }
        saveProviders()
    }

    fun addModel(pid: String, name: String): Boolean {
        val ok = Providers.byId(pid).addModel(name)
        if (ok) saveProviders()
        return ok
    }

    fun setModelVisible(pid: String, name: String, visible: Boolean) {
        Providers.byId(pid).toggleModel(name, visible)
        if (pid == providerId && !visible && model == name) {
            model = Providers.byId(pid).visibleModels().firstOrNull()?.name ?: ""
            store.setModel(pid, model)
        }
        saveProviders()
    }

    fun removeModel(pid: String, name: String) {
        val c = Providers.byId(pid)
        c.models.removeAll { it.name == name }
        if (pid == providerId && model == name) {
            model = c.visibleModels().firstOrNull()?.name ?: ""
            store.setModel(pid, model)
        }
        saveProviders()
    }

    fun modelStatusFor(pid: String): String = modelStatusByProvider[pid] ?: ""

    /** Sibuk kalau ada muat model / uji semua yang berjalan, atau uji satu model di provider ini. */
    fun isModelBusy(pid: String): Boolean =
        fetchingModels || testingModelsFor != null || (singleTestCounts[pid] ?: 0) > 0

    fun fetchModels(pid: String) {
        if (fetchingModels || testingModelsFor != null) return
        if ((singleTestCounts[pid] ?: 0) > 0) return
        val myEpoch = epoch
        fetchingModels = true
        fetchingModelsFor = pid
        modelStatusByProvider[pid] = "Memuat model…"
        val p = Providers.byId(pid)
        val key = store.getKey(p.id)
        ApiClient.listModels(p, key) { names, err ->
            main.post {
                if (myEpoch != epoch) return@post
                fetchingModels = false
                fetchingModelsFor = null
                if (err != null) {
                    modelStatusByProvider[pid] = err
                } else {
                    for (n in names) p.addModel(n)
                    modelStatusByProvider[pid] = names.size.toString() + " model ditemukan"
                    saveProviders()
                    if (pid == providerId && model.isBlank()) {
                        model = p.visibleModels().firstOrNull()?.name ?: ""
                        store.setModel(pid, model)
                    }
                    if (autoTest) testAllModels(pid)
                }
            }
        }
    }

    fun testModel(pid: String, name: String) {
        val p = Providers.byId(pid)
        val version = healthVersion(pid)
        val key = store.getKey(p.id)
        val myEpoch = epoch
        singleTestCounts[pid] = (singleTestCounts[pid] ?: 0) + 1
        p.setModelStatus(name, null, 0L, "menguji")
        ApiClient.testModel(p, key, name) { ok, ms, note ->
            main.post {
                val left = ((singleTestCounts[pid] ?: 1) - 1).coerceAtLeast(0)
                if (left == 0) singleTestCounts.remove(pid) else singleTestCounts[pid] = left
                if (myEpoch != epoch) return@post
                if (!healthCurrent(p, version)) return@post
                p.setModelStatus(name, ok, ms, note)
                saveProviders()
            }
        }
    }

    fun testAllModels(pid: String) {
        if (testingModelsFor != null || fetchingModels) return
        if ((singleTestCounts[pid] ?: 0) > 0) return
        val p = Providers.byId(pid)
        val version = healthVersion(pid)
        if (p.models.isEmpty()) return
        val myEpoch = epoch
        testingModelsFor = pid
        modelStatusByProvider[pid] = "Menguji model…"
        val key = store.getKey(p.id)
        val names = p.models.map { it.name }
        val total = names.size
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val pool = java.util.concurrent.Executors.newFixedThreadPool(3)
        for (n in names) {
            pool.execute {
                // Blocking di dalam pool: maksimal 3 permintaan uji berjalan bersamaan.
                val r = runCatching { ApiClient.testModelBlocking(p, key, n) }
                    .getOrElse { Triple(false, 0L, it.message ?: "gagal") }
                main.post {
                    if (myEpoch != epoch) return@post
                    val current = healthCurrent(p, version)
                    if (current) p.setModelStatus(n, r.first, r.second, r.third)
                    val d = done.incrementAndGet()
                    if (d >= total) {
                        if (testingModelsFor == pid) testingModelsFor = null
                        if (current) {
                            modelStatusByProvider[pid] = total.toString() + " model diuji"
                            saveProviders()
                        } else {
                            modelStatusByProvider.remove(pid)
                        }
                    } else if (current) {
                        modelStatusByProvider[pid] = "Menguji " + d + "/" + total
                    }
                }
            }
        }
        pool.shutdown()
    }

    fun applyAutoTest(v: Boolean) {
        autoTest = v
        store.autoTestModels = v
    }

    fun dismissSetupPrompt(remember: Boolean) {
        setupPrompt = false
        if (remember) {
            setupPromptDismissed = true
            store.setupPromptDismissed = true
        }
    }

    fun openSetup() {
        setupPrompt = false
        screen = "providers"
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
    fun applyWebSearch(v: Boolean) {
        allowWebSearch = v
        store.allowWebSearch = v
    }

    fun applyWidget(v: Boolean) { allowWidget = v; store.allowWidget = v }

    fun testConnection() {
        if (testing) return
        testing = true
        testStatus = ""
        val p = provider()
        val token = ++testToken
        val testedModel = model
        val version = healthVersion(p.id)
        ApiClient.testConnection(baseUrl, apiKey, model, p.anthropic) { result, ok ->
            main.post {
                if (token != testToken) return@post
                testing = false
                testStatus = result
                testOk = ok
                if (healthCurrent(p, version)) {
                    p.setModelStatus(testedModel, ok, note = result)
                    saveProviders()
                }
            }
        }
    }

    // ---------- lampiran ----------
    fun addAttachment(a: Attachment, fromEpoch: Int = epoch) {
        if (fromEpoch != epoch || attachments.size >= 8) {
            // Hasil muat tertunda setelah wipe / saat penuh: jangan biarkan berkasnya yatim.
            if (a.path.isNotBlank()) pruneUnusedImages()
            return
        }
        attachments.add(a)
    }

    fun removeAttachment(id: String) {
        attachments.removeAll { it.id == id }
        pruneUnusedImages()
    }

    fun clearAttachments() { attachments.clear() }

    private fun referencedAttachmentPaths(): Set<String> {
        val out = mutableSetOf<String>()
        fun collect(msgs: List<Msg>) {
            for (m in msgs) for (a in m.atts) if (a.path.isNotBlank()) out.add(a.path)
        }
        for (c in conversations) collect(c.messages)
        for (l in liveLists.values) collect(l)
        for (a in attachments) if (a.path.isNotBlank()) out.add(a.path)
        return out
    }

    private fun pruneUnusedImages() {
        store.pruneAttachmentFiles(referencedAttachmentPaths())
    }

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
        if ((t.isEmpty() && attachments.isEmpty()) || streaming || runningConvId != null) return
        if (!isConfigured()) {
            messages.add(Msg(role = "error", content = "Isi API key dan pilih model terlebih dahulu.", providerId = providerId))
            if (!setupPromptDismissed) setupPrompt = true
            return
        }
        val atts = attachments.toList()
        var bubble = t
        if (atts.isNotEmpty()) {
            val note = atts.joinToString("\n") { "📎 " + it.name }
            bubble = if (t.isBlank()) note else t + "\n\n" + note
        }
        val editing = editId
        val user = Msg(role = "user", content = bubble, providerId = providerId, atts = atts)
        if (editing != null) {
            val idx = messages.indexOfFirst { it.id == editing }
            if (idx >= 0) {
                while (messages.size > idx) messages.removeAt(messages.size - 1)
                messages.add(user)
            } else {
                messages.add(user)
            }
            editId = null
        } else {
            messages.add(user)
        }
        draft = ""
        attachments.clear()
        sendInternal()
    }

    fun startEdit(msg: Msg) {
        if (streaming || runningConvId != null) return
        editId = msg.id
        draft = msg.content.split("\n").filterNot { it.trim().startsWith("📎") }.joinToString("\n").trim()
        attachments.clear()
        attachments.addAll(msg.atts)
        screen = "chat"
    }

    fun cancelEdit() { editId = null }

    fun revertTo(msg: Msg) {
        if (streaming || runningConvId != null) return
        val idx = messages.indexOfFirst { it.id == msg.id }
        if (idx < 0) return
        while (messages.size > idx) messages.removeAt(messages.size - 1)
        draft = msg.content.split("\n").filterNot { it.trim().startsWith("📎") }.joinToString("\n").trim()
        attachments.clear()
        attachments.addAll(msg.atts)
        editId = null
        saveCurrent()
        pruneUnusedImages()
    }

    fun regenerateAt(index: Int) {
        if (streaming || runningConvId != null) return
        if (!isConfigured()) {
            setupPrompt = true
            return
        }
        if (index < 0 || index >= messages.size) return
        while (messages.size > index) messages.removeAt(messages.size - 1)
        sendInternal()
    }

    fun regenerateAt(id: String) {
        regenerateAt(messages.indexOfFirst { it.id == id })
    }

    fun regenerate() {
        if (streaming) return
        val idx = messages.indexOfLast { it.role == "assistant" }
        if (idx < 0) return
        regenerateAt(idx)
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

    /** Baris "@@web topik@@" dari jawaban model; null kalau tidak ada. */
    private fun webQuery(text: String): String? {
        val m = Regex("@@web\\s*([^@\\n]{1,180})@@").find(text) ?: return null
        val q = m.groupValues[1].trim()
        return q.ifBlank { null }
    }

    private fun stripWebMarkers(text: String): String =
        text.replace(Regex("@@web[^@\n]{0,180}@@"), "").replace(Regex("\n{3,}"), "\n\n").trim()

    private fun buildSystem(): String {
        val noNet = if (allowWebSearch) "" else ", atau internet"
        val sb = StringBuilder(
            "Kamu TIDAK punya akses ke berkas, folder, kamera$noNet di perangkat pengguna. " +
                "Jangan pernah mengaku bisa membuka atau membaca folder perangkat; " +
                "pengguna hanya bisa melampirkan berkas lewat tombol +.\n\n"
        )
        sb.append(systemPrompt)
        val caps = capabilityInstructions()
        if (caps.isNotBlank()) sb.append("\n\n").append(caps)
        sb.append("\n\n").append(LiveInfo.nowContext())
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
        if (allowWebSearch) {
            sb.append("- Kamu punya akses pencarian web. Kalau butuh informasi terbaru, fakta yang bisa berubah, atau pengguna meminta, jangan menjawab dari ingatan. Tulis tepat satu baris: @@web topik pencarian@@ lalu berhenti menulis.\n")
            sb.append("Setelah hasil pencarian masuk, jawab memakai hasil itu dan sebutkan sumbernya berupa tautan. Kamu boleh meminta satu pencarian lanjutan dengan cara yang sama, maksimal dua kali per jawaban. Jangan pernah menyebut mekanisme ini; cukup lakukan.\n")
        }
        return sb.toString().trim()
    }

    private fun sendInternal() {
        val streamOn = streamingOn
        val activeProvider = providerId
        val runProvider = providerId
        val runModel = model
        val endpoint = baseUrl
        val runKey = apiKey
        val p = provider()
        val runHealthVersion = healthVersion(runProvider)
        val promptThink = p.reasoning == "prompt" && thinkingLevel != "auto"
        val contentBuf = StringBuilder()
        val reasoningBuf = StringBuilder()
        val rawBuf = StringBuilder()
        var thinkMs = 0L
        var tokensUsed = 0
        var round = 0
        val startedAt = System.currentTimeMillis()
        val searchLog = StringBuilder()
        var lastPersist = 0L

        val runConv = convId ?: System.currentTimeMillis().toString().also { convId = it }
        val runList = messages
        liveLists[runConv] = runList
        runningConvId = runConv
        runList.add(Msg(role = "assistant", content = "", providerId = activeProvider))
        streaming = true
        val h = ApiHandle()
        handle = h
        // Simpan pesan pengguna lebih awal supaya percakapan langsung ada di riwayat.
        persistRun(runConv, runList, runProvider, runModel)

        val history = mutableListOf<ChatMsg>()
        val sys = buildSystem()
        if (sys.isNotBlank()) history.add(ChatMsg("system", sys))
        val visible = runList.dropLast(1).filter { it.role == "user" || it.role == "assistant" }
        for (m in visible) {
            if (m.content.isBlank() && m.atts.isEmpty()) continue
            val images = if (m.role == "user") m.atts.filter { it.isImage }.mapNotNull { a -> val d = store.imageBase64(a); if (d.isBlank()) null else a.mime to d } else emptyList()
            history.add(ChatMsg(m.role, apiText(m), images))
        }

        fun patch(block: (Msg) -> Msg) {
            main.post {
                if (handle !== h) return@post
                val idx = runList.lastIndex
                if (idx >= 0 && runList[idx].role == "assistant") runList[idx] = block(runList[idx])
            }
        }

        fun pushUi() {
            // Snapshot on the producer thread. The next token can arrive before main runs.
            val content = stripWebMarkers(contentBuf.toString())
            val reasoning = reasoningBuf.toString().trim()
            val elapsed = thinkMs
            patch { it.copy(content = content, reasoning = reasoning, thinkMs = elapsed) }
            val nowPersist = System.currentTimeMillis()
            if (nowPersist - lastPersist > 2000L) {
                lastPersist = nowPersist
                main.post { if (handle === h) persistRun(runConv, runList, runProvider, runModel) }
            }
        }

        fun setStatus(text: String) {
            main.post {
                if (handle !== h) return@post
                val idx = runList.lastIndex
                if (idx >= 0 && runList[idx].role == "assistant") runList[idx] = runList[idx].copy(status = text)
            }
        }

        fun recordModelHealth(ok: Boolean) {
            if (!healthCurrent(p, runHealthVersion)) return
            p.setModelStatus(runModel, ok, note = if (ok) "Berhasil menjawab" else "Gagal menjawab")
            saveProviders()
        }

        fun fail(msg: String) {
            main.post {
                if (handle !== h) return@post
                recordModelHealth(false)
                handle = null
                runningConvId = null
                if (convId == runConv) streaming = false
                val idx = runList.lastIndex
                if (idx >= 0 && runList[idx].role == "assistant") {
                    if (contentBuf.isBlank() && reasoningBuf.isBlank()) {
                        runList[idx] = Msg(role = "error", content = msg, providerId = activeProvider)
                    } else {
                        runList[idx] = runList[idx].copy(
                            content = stripWebMarkers(contentBuf.toString()),
                            reasoning = reasoningBuf.toString().trim(),
                            thinkMs = thinkMs,
                            tokens = if (tokensUsed > 0) tokensUsed else (contentBuf.length / 4),
                            genMs = System.currentTimeMillis() - startedAt,
                            status = ""
                        )
                        runList.add(Msg(role = "error", content = msg, providerId = activeProvider))
                    }
                } else {
                    runList.add(Msg(role = "error", content = msg, providerId = activeProvider))
                }
                persistRun(runConv, runList, runProvider, runModel)
            }
        }

        fun finish() {
            main.post {
                if (handle !== h) return@post
                handle = null
                runningConvId = null
                if (convId == runConv) streaming = false
                val idx = runList.lastIndex
                if (idx >= 0 && runList[idx].role == "assistant") {
                    val finalContent = stripWebMarkers(contentBuf.toString())
                    recordModelHealth(finalContent.isNotBlank() || reasoningBuf.isNotBlank())
                    if (thinkMs == 0L && reasoningBuf.isNotEmpty()) thinkMs = System.currentTimeMillis() - startedAt
                    if (finalContent.isBlank() && reasoningBuf.isBlank()) {
                        runList[idx] = Msg(
                            role = "error",
                            content = "Provider tidak mengirim jawaban. Coba lagi, atau ganti model.",
                            providerId = activeProvider
                        )
                    } else {
                        val outTokens = if (tokensUsed > 0) tokensUsed else (finalContent.length / 4)
                        runList[idx] = runList[idx].copy(
                            content = finalContent,
                            reasoning = reasoningBuf.toString().trim(),
                            thinkMs = thinkMs,
                            tokens = outTokens,
                            genMs = System.currentTimeMillis() - startedAt,
                            status = ""
                        )
                    }
                }
                persistRun(runConv, runList, runProvider, runModel)
            }
        }

        fun runRound() {
            contentBuf.setLength(0)
            reasoningBuf.setLength(0)
            rawBuf.setLength(0)
            thinkMs = 0L
            setStatus("")
            ApiClient.streamChat(
                endpoint, runKey, runModel, history, temperature, thinkingLevel, p, h,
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
                onUsage = { n ->
                    if (n > 0) tokensUsed = n
                },
                onDone = {
                    if (handle !== h) return@streamChat
                    val text = contentBuf.toString()
                    val q = webQuery(text)
                    if (allowWebSearch && q != null && round < 2) {
                        round++
                        contentBuf.setLength(0)
                        reasoningBuf.setLength(0)
                        main.post {
                            if (handle !== h) return@post
                            val idx = runList.lastIndex
                            if (idx >= 0 && runList[idx].role == "assistant") {
                                runList[idx] = runList[idx].copy(content = "", reasoning = "", status = "Mencari di web: " + q)
                            }
                        }
                        Thread {
                            val result = runCatching { WebTools.context(q) }.getOrDefault("Pencarian gagal.")
                            searchLog.append("\n\n[hasil pencarian untuk \"").append(q).append("\"]\n").append(result)
                            main.post {
                                if (handle !== h) return@post
                                history.add(ChatMsg("user", "Hasil pencarian web untuk \"" + q + "\":\n" + result + "\n\nJawab sekarang memakai hasil itu. Jangan tampilkan proses pencarian."))
                                runRound()
                            }
                        }.start()
                    } else {
                        finish()
                    }
                },
                onError = { err -> fail(err) }
            )
        }

        runRound()
    }

    fun stopStreaming() {
        val h = handle
        handle = null
        h?.cancel()
        runningConvId = null
        streaming = false
        val idx = messages.lastIndex
        if (idx >= 0 && messages[idx].role == "assistant") {
            val m = messages[idx]
            if (m.content.isBlank() && m.reasoning.isBlank()) messages.removeAt(idx)
            else messages[idx] = m.copy(content = m.content + if (m.content.isBlank()) "" else "\n\n_(dihentikan)_")
        }
        if (convId != null) {
            liveLists[convId!!] = messages
            persistRun(convId!!, messages, providerId, model)
        }
    }

    private fun persistRun(id: String, src: List<Msg>, prov: String, mod: String) {
        val snapshot = src.filter { it.role != "error" && (it.content.isNotBlank() || it.reasoning.isNotBlank()) }
        if (snapshot.isEmpty()) {
            // Percakapan kosong (mis. revert pesan pertama) harus ikut terhapus dari penyimpanan.
            val removed = conversations.removeAll { it.id == id }
            if (removed) store.saveConversations(conversations)
            return
        }
        val firstUser = snapshot.firstOrNull { it.role == "user" }?.content ?: "Chat baru"
        val title = firstUser.replace("\n", " ").take(46)
        val now = System.currentTimeMillis()
        val existing = conversations.firstOrNull { it.id == id }
        if (existing != null) {
            conversations.remove(existing)
            if (!existing.titleLocked) existing.title = title
            existing.providerId = prov
            existing.model = mod
            existing.updatedAt = now
            existing.messages.clear()
            existing.messages.addAll(snapshot)
            conversations.add(0, existing)
        } else {
            conversations.add(0, Conversation(id, title, prov, mod, now, snapshot.toMutableList()))
        }
        while (conversations.size > Store.MAX_CONVERSATIONS) {
            val removed = conversations.removeAt(conversations.size - 1)
            if (removed.id == convId) convId = null
        }
        store.saveConversations(conversations)
    }

    fun saveCurrent() {
        val id = convId ?: System.currentTimeMillis().toString().also { convId = it }
        liveLists[id] = messages
        persistRun(id, messages, providerId, model)
    }

    fun newChat() {
        // Proses AI di sesi lain tetap berjalan di background.
        saveCurrent()
        testing = false
        testStatus = ""
        convId = null
        messages = mutableStateListOf()
        streaming = false
        editId = null
        attachments.clear()
        pruneUnusedImages()
        widgetVars.clear()
        draft = ""
        drawerOpen = false
        screen = "chat"
    }

    fun openConversation(c: Conversation) {
        saveCurrent()
        val live = liveLists[c.id]
        messages = live ?: mutableStateListOf<Msg>().apply { addAll(c.messages) }.also { liveLists[c.id] = it }
        convId = c.id
        providerId = c.providerId
        store.activeProvider = c.providerId
        reloadProviderFields()
        if (c.model.isNotBlank()) model = c.model
        streaming = runningConvId == c.id
        editId = null
        attachments.clear()
        pruneUnusedImages()
        widgetVars.clear()
        draft = ""
        drawerOpen = false
        screen = "chat"
    }

    /** Buka percakapan yang sedang dijawab AI (dipakai banner di composer). */
    fun openRunningConversation() {
        val id = runningConvId ?: return
        val c = conversations.firstOrNull { it.id == id } ?: return
        openConversation(c)
    }

    fun togglePin(c: Conversation) {
        c.pinned = !c.pinned
        val idx = conversations.indexOf(c)
        if (idx >= 0) {
            conversations.removeAt(idx)
            conversations.add(0, c)
        }
        store.saveConversations(conversations)
    }

    fun renameConversation(c: Conversation, name: String) {
        val n = name.trim()
        if (n.isBlank()) return
        c.title = n.take(80)
        c.titleLocked = true
        store.saveConversations(conversations)
    }

    fun applyUpdateAuto(on: Boolean) {
        updateAuto = on
        store.updateCheck = on
    }

    fun downloadedUpdateVersion(): String = store.updateVersion

    /** Sinkronkan status unduhan dari penyimpanan; buang kalau APK hilang atau versi sudah usang. */
    fun refreshUpdateState() {
        val ready = store.updateVersion
        if (ready.isNotBlank() && (!store.updateApkExists() || !Updates.isNewer(ready, BuildConfig.VERSION_NAME))) {
            store.clearDownloadedUpdate()
            updateReadyVersion = ""
        } else {
            updateReadyVersion = ready
        }
    }

    /** Tampilkan dialog pasang untuk pembaruan yang sudah terunduh (mis. dari notifikasi). */
    fun showReadyUpdate() {
        refreshUpdateState()
        val ready = updateReadyVersion
        if (ready.isBlank()) return
        val cur = updateRelease
        if (cur == null || cur.version != ready) {
            updateRelease = UpdateRelease(ready, "", store.updateNotes)
            updateStatus = ""
        }
    }

    fun dismissUpdate() {
        updateRelease = null
        updateStatus = ""
    }

    fun startupUpdateCheck(context: Context) {
        if (startupChecked) return
        startupChecked = true
        refreshUpdateState()
        if (updateAuto) checkUpdate(context, false)
    }

    fun checkUpdate(context: Context, manual: Boolean) {
        if (updateChecking) return
        updateChecking = true
        updateStatus = ""
        Updates.latest { rel, err ->
            updateChecking = false
            if (err != null) {
                if (manual) updateStatus = err
                return@latest
            }
            if (rel == null) {
                if (manual) updateStatus = "Rilis belum tersedia."
                return@latest
            }
            refreshUpdateState()
            if (Updates.isNewer(rel.version, BuildConfig.VERSION_NAME)) {
                updateRelease = rel
            } else if (manual) {
                updateStatus = "Kamu sudah memakai versi terbaru (" + BuildConfig.VERSION_NAME + ")."
            }
        }
    }

    /** True kalau percakapan ini masih punya proses AI yang berjalan. */
    fun isRunning(id: String?): Boolean = id != null && runningConvId == id

    fun deleteConversation(c: Conversation) {
        conversations.removeAll { it.id == c.id }
        liveLists.remove(c.id)
        if (runningConvId == c.id) {
            handle?.cancel()
            handle = null
            runningConvId = null
            streaming = false
        }
        if (convId == c.id) {
            convId = null
            messages = mutableStateListOf()
            streaming = false
            testing = false
            testStatus = ""
            editId = null
            draft = ""
            attachments.clear()
        }
        store.saveConversations(conversations)
        pruneUnusedImages()
    }

    fun wipe() {
        epoch += 1
        testToken += 1
        handle?.cancel()
        handle = null
        runningConvId = null
        liveLists.clear()
        streaming = false
        testing = false
        testStatus = ""
        fetchingModels = false
        fetchingModelsFor = null
        testingModelsFor = null
        singleTestCounts.clear()
        modelStatusByProvider.clear()
        conversations.clear()
        messages = mutableStateListOf()
        attachments.clear()
        widgetVars.clear()
        convId = null
        editId = null
        draft = ""
        drawerOpen = false
        updateRelease = null
        updateStatus = ""
        updateChecking = false
        updateReadyVersion = ""
        store.wipeAll()
        Providers.replaceAll(store.loadProviders())
        providerId = Providers.list.first().id
        store.activeProvider = providerId
        temperature = 0.7f
        systemPrompt = Providers.DEFAULT_SYSTEM_PROMPT
        userNameTxt = Providers.DEFAULT_USER_NAME
        streamingOn = true
        thinkingLevel = store.thinking
        showReasoning = true
        allowBlob = true
        allowHtml = true
        allowWidget = true
        allowWebSearch = store.allowWebSearch
        autoTest = store.autoTestModels
        updateAuto = store.updateCheck
        setupPromptDismissed = store.setupPromptDismissed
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
