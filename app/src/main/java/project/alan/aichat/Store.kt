package project.alan.aichat

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ModelConfig(
    val name: String,
    val visible: Boolean = true,
    val ok: Boolean? = null,
    val ms: Long = 0L,
    val note: String = ""
)

class ProviderConfig(
    val id: String,
    name: String,
    baseUrl: String,
    apiType: String = "openai",
    requiresKey: Boolean = true,
    enabled: Boolean = true
) {
    var name by mutableStateOf(name)
    var baseUrl by mutableStateOf(baseUrl)

    /** openai | claude | gemini | openai-compatible */
    var apiType by mutableStateOf(apiType)
    var requiresKey by mutableStateOf(requiresKey)
    var enabled by mutableStateOf(enabled)

    val models = mutableStateListOf<ModelConfig>()

    val anthropic: Boolean get() = apiType == "claude"
    val images: Boolean get() = apiType != "openai-compatible"

    /** cara meminta penalaran: "native", "anthropic", "effort", "prompt" */
    val reasoning: String
        get() = when (apiType) {
            "claude" -> "anthropic"
            "openai" -> "effort"
            else -> "prompt"
        }

    fun visibleModels(): List<ModelConfig> = models.filter { it.visible }

    fun setModelStatus(name: String, ok: Boolean?, ms: Long = 0L, note: String = "") {
        val i = models.indexOfFirst { it.name == name }
        if (i < 0) return
        val m = models[i]
        models[i] = m.copy(ok = ok, ms = ms, note = note)
    }

    fun toggleModel(name: String, visible: Boolean) {
        val i = models.indexOfFirst { it.name == name }
        if (i < 0) return
        models[i] = models[i].copy(visible = visible)
    }

    fun addModel(name: String): Boolean {
        val n = name.trim()
        if (n.isBlank() || models.any { it.name == n }) return false
        models.add(ModelConfig(n))
        return true
    }
}

object Providers {
    const val DEFAULT_SYSTEM_PROMPT =
        "Kamu adalah asisten AI yang membantu. Jawab dalam Bahasa Indonesia kecuali pengguna memakai bahasa lain."
    const val DEFAULT_USER_NAME = ""

    val list = mutableStateListOf<ProviderConfig>()
    private val fallback = ProviderConfig("custom", "Server sendiri", "", "openai-compatible", false)

    fun byId(id: String): ProviderConfig = list.firstOrNull { it.id == id } ?: list.firstOrNull() ?: fallback

    fun replaceAll(items: List<ProviderConfig>) {
        list.clear()
        list.addAll(items)
    }

    /** Daftar bawaan untuk migrasi dari versi lama. */
    fun defaults(baseOf: (String, String) -> String): MutableList<ProviderConfig> {
        fun make(id: String, name: String, def: String, apiType: String, key: Boolean = true): ProviderConfig {
            val c = ProviderConfig(id, name, baseOf(id, def), apiType, key)
            return c
        }
        return mutableListOf(
            make("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "openai"),
            make("openai", "OpenAI", "https://api.openai.com/v1", "openai"),
            make("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini"),
            make("claude", "Claude", "https://api.anthropic.com/v1", "claude"),
            make("custom", "Server sendiri", "", "openai-compatible", false)
        )
    }
}

/** Lampiran di composer. Gambar hanya hidup selama sesi (tidak disimpan). */
data class Attachment(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mime: String = "",
    val kind: String = "text",
    val text: String = "",
    val base64: String = "",
    val bytes: Int = 0,
    /** Berkas gambar di penyimpanan internal supaya tetap ada setelah app ditutup. */
    val path: String = ""
) {
    val isImage: Boolean get() = kind == "image"
}

data class Msg(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val content: String,
    val providerId: String = "",
    val reasoning: String = "",
    val thinkMs: Long = 0L,
    val tokens: Int = 0,
    val genMs: Long = 0L,
    val status: String = "",
    val atts: List<Attachment> = emptyList()
)

data class Conversation(
    var id: String,
    var title: String,
    var providerId: String,
    var model: String,
    var updatedAt: Long,
    val messages: MutableList<Msg>,
    var pinned: Boolean = false,
    var titleLocked: Boolean = false
)

/** Enkripsi API key dengan kunci AES-GCM di AndroidKeyStore. */
object SecretBox {
    private const val ALIAS = "aichat_secret_v1"
    private const val PREFIX = "enc1:"
    private const val LEGACY_PLAIN = "plain:"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    /** Melempar exception kalau enkripsi gagal; pemanggil tidak boleh menyimpan plaintext. */
    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val enc = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(enc, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (stored.startsWith(LEGACY_PLAIN)) return stored.removePrefix(LEGACY_PLAIN)
        if (!stored.startsWith(PREFIX)) return stored
        return try {
            val parts = stored.removePrefix(PREFIX).split(":")
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(c.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }
}

class Store(context: Context) {
    private val appCtx = context.applicationContext
    private val prefs = appCtx.getSharedPreferences("aichat_store", Context.MODE_PRIVATE)

    /** Base64 gambar; dibaca ulang dari berkas kalau sesi sudah berganti. */
    fun imageBase64(a: Attachment): String {
        if (a.base64.isNotBlank()) return a.base64
        if (a.path.isBlank()) return ""
        return runCatching {
            val f = java.io.File(a.path)
            if (!f.exists()) "" else Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun getKey(providerId: String): String =
        SecretBox.decrypt(prefs.getString("key_" + providerId, "") ?: "")

    /** Simpan API key terenkripsi. Mengembalikan false tanpa mengubah nilai lama kalau enkripsi gagal. */
    fun setKey(providerId: String, value: String): Boolean {
        return try {
            val enc = SecretBox.encrypt(value.trim())
            prefs.edit().putString("key_" + providerId, enc).apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    fun getBase(providerId: String, def: String): String =
        prefs.getString("base_" + providerId, def) ?: def

    fun setBase(providerId: String, value: String) {
        prefs.edit().putString("base_" + providerId, value.trim()).apply()
    }

    fun getModel(providerId: String, def: String): String =
        prefs.getString("model_" + providerId, def) ?: def

    fun setModel(providerId: String, value: String) {
        if (value.isNotBlank()) prefs.edit().putString("model_" + providerId, value.trim()).apply()
    }

    var activeProvider: String
        get() = prefs.getString("active_provider", "deepseek") ?: "deepseek"
        set(v) { prefs.edit().putString("active_provider", v).apply() }

    // ---------- provider & model (v2) ----------
    fun loadProviders(): MutableList<ProviderConfig> {
        val raw = prefs.getString("providers_v2", "") ?: ""
        val out = mutableListOf<ProviderConfig>()
        if (raw.isNotBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val c = ProviderConfig(
                        id = o.optString("id", "p" + i),
                        name = o.optString("name", "Provider"),
                        baseUrl = o.optString("baseUrl", ""),
                        apiType = o.optString("apiType", "openai"),
                        requiresKey = o.optBoolean("requiresKey", true),
                        enabled = o.optBoolean("enabled", true)
                    )
                    val ma = o.optJSONArray("models")
                    if (ma != null) {
                        for (j in 0 until ma.length()) {
                            val m = ma.getJSONObject(j)
                            c.models.add(
                                ModelConfig(
                                    name = m.optString("name", ""),
                                    visible = m.optBoolean("visible", true),
                                    ok = if (m.has("ok")) m.optBoolean("ok") else null,
                                    ms = m.optLong("ms", 0L),
                                    note = m.optString("note", "")
                                )
                            )
                        }
                    }
                    if (c.name.isNotBlank()) out.add(c)
                }
            } catch (e: Exception) { out.clear() }
        }
        if (out.isEmpty()) {
            out.addAll(Providers.defaults { id, def -> getBase(id, def) })
            for (c in out) {
                val saved = getModel(c.id, "")
                if (saved.isNotBlank()) c.models.add(ModelConfig(saved))
            }
            saveProviders(out)
        }
        return out
    }

    fun saveProviders(list: List<ProviderConfig>) {
        val arr = JSONArray()
        for (c in list) {
            val ma = JSONArray()
            for (m in c.models) {
                ma.put(
                    JSONObject()
                        .put("name", m.name)
                        .put("visible", m.visible)
                        .put("ok", if (m.ok == null) JSONObject.NULL else m.ok)
                        .put("ms", m.ms)
                        .put("note", m.note)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("baseUrl", c.baseUrl)
                    .put("apiType", c.apiType)
                    .put("requiresKey", c.requiresKey)
                    .put("enabled", c.enabled)
                    .put("models", ma)
            )
        }
        prefs.edit().putString("providers_v2", arr.toString()).apply()
    }

    var autoTestModels: Boolean
        get() = prefs.getBoolean("auto_test_models", true)
        set(v) { prefs.edit().putBoolean("auto_test_models", v).apply() }

    var setupPromptDismissed: Boolean
        get() = prefs.getBoolean("setup_prompt_dismissed", false)
        set(v) { prefs.edit().putBoolean("setup_prompt_dismissed", v).apply() }

    var updateCheck: Boolean
        get() = prefs.getBoolean("update_check", true)
        set(v) { prefs.edit().putBoolean("update_check", v).apply() }

    var updateVersion: String
        get() = prefs.getString("update_ver", "") ?: ""
        set(v) { prefs.edit().putString("update_ver", v).apply() }

    var updateNotes: String
        get() = prefs.getString("update_notes", "") ?: ""
        set(v) { prefs.edit().putString("update_notes", v).apply() }

    fun updateApkExists(): Boolean = Updates.apkFile(appCtx).exists()

    fun clearDownloadedUpdate() {
        Updates.clearDownload(appCtx)
        updateVersion = ""
        updateNotes = ""
    }

    var temperature: Float
        get() = prefs.getFloat("temperature", 0.7f).coerceIn(0f, 2f)
        set(v) { prefs.edit().putFloat("temperature", v.coerceIn(0f, 2f)).apply() }

    var systemPrompt: String
        get() = prefs.getString("system_prompt", Providers.DEFAULT_SYSTEM_PROMPT) ?: ""
        set(v) { prefs.edit().putString("system_prompt", v).apply() }

    var userName: String
        get() = prefs.getString("user_name", Providers.DEFAULT_USER_NAME) ?: ""
        set(v) { prefs.edit().putString("user_name", v).apply() }

    var streamingEnabled: Boolean
        get() = prefs.getBoolean("streaming", true)
        set(v) { prefs.edit().putBoolean("streaming", v).apply() }

    /** "system" | "light" | "dark" */
    var themeMode: String
        get() = prefs.getString("theme_mode", "system") ?: "system"
        set(v) { prefs.edit().putString("theme_mode", v).apply() }

    /** "auto" | "low" | "medium" | "high" */
    var thinking: String
        get() {
            val v = prefs.getString("thinking", "low") ?: "low"
            return if (v == "auto" || v == "low" || v == "medium" || v == "high") v else "low"
        }
        set(v) {
            val level = if (v == "auto" || v == "low" || v == "medium" || v == "high") v else "low"
            prefs.edit().putString("thinking", level).apply()
        }

    var showReasoning: Boolean
        get() = prefs.getBoolean("show_reasoning", true)
        set(v) { prefs.edit().putBoolean("show_reasoning", v).apply() }

    var allowBlob: Boolean
        get() = prefs.getBoolean("allow_blob", true)
        set(v) { prefs.edit().putBoolean("allow_blob", v).apply() }

    var allowHtml: Boolean
        get() = prefs.getBoolean("allow_html", true)
        set(v) { prefs.edit().putBoolean("allow_html", v).apply() }

    var allowWidget: Boolean
        get() = prefs.getBoolean("allow_widget", true)
        set(v) { prefs.edit().putBoolean("allow_widget", v).apply() }

    var allowWebSearch: Boolean
        get() = prefs.getBoolean("allow_web_search", true)
        set(v) { prefs.edit().putBoolean("allow_web_search", v).apply() }

    private fun parseAtts(arr: JSONArray?): List<Attachment> {
        if (arr == null) return emptyList()
        val out = mutableListOf<Attachment>()
        for (k in 0 until arr.length()) {
            val a = arr.optJSONObject(k) ?: continue
            val name = a.optString("name", "")
            if (name.isBlank()) continue
            out.add(
                Attachment(
                    id = a.optString("id", "a" + k),
                    name = name,
                    mime = a.optString("mime", ""),
                    kind = a.optString("kind", "text"),
                    text = a.optString("text", ""),
                    bytes = a.optInt("bytes", 0),
                    path = a.optString("path", "")
                )
            )
        }
        return out
    }

    fun loadConversations(): MutableList<Conversation> {
        val out = mutableListOf<Conversation>()
        val raw = prefs.getString("conversations", "") ?: ""
        if (raw.isBlank()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val msgs = mutableListOf<Msg>()
                val ma = o.optJSONArray("messages")
                if (ma != null) {
                    for (j in 0 until ma.length()) {
                        val m = ma.getJSONObject(j)
                        msgs.add(Msg(
                            id = m.optString("id", "m" + i + "_" + j),
                            role = m.optString("role", "user"),
                            content = m.optString("content", ""),
                            providerId = m.optString("provider", o.optString("provider", "")),
                            reasoning = m.optString("reasoning", ""),
                            thinkMs = m.optLong("thinkMs", 0L),
                            tokens = m.optInt("tokens", 0),
                            genMs = m.optLong("genMs", 0L),
                            status = m.optString("status", ""),
                            atts = parseAtts(m.optJSONArray("atts"))
                        ))
                    }
                }
                out.add(Conversation(
                    id = o.optString("id", i.toString()),
                    title = o.optString("title", "Chat baru"),
                    providerId = o.optString("provider", "deepseek"),
                    model = o.optString("model", ""),
                    updatedAt = o.optLong("updatedAt", 0L),
                    messages = msgs,
                    pinned = o.optBoolean("pinned", false),
                    titleLocked = o.optBoolean("titleLocked", false)
                ))
            }
        } catch (e: Exception) {
            prefs.edit().putString("conversations_backup", raw).apply()
            out.clear()
        }
        return out
    }

    // ---------- penyimpanan riwayat di thread latar ----------
    private val saver = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "aichat-save").apply { isDaemon = true }
    }
    private class SaveJob(val gen: Long, val payload: String)
    private val pendingSave = java.util.concurrent.atomic.AtomicReference<SaveJob?>(null)
    private val saveGeneration = java.util.concurrent.atomic.AtomicLong(0L)

    /**
     * Serialisasi + tulis riwayat di luar main thread. Kalau ada beberapa
     * penyimpanan beruntun, hanya yang terbaru yang benar-benar ditulis.
     * Simpanan dari generasi lama (sebelum wipe) diabaikan.
     */
    fun saveConversations(list: List<Conversation>) {
        val job = SaveJob(saveGeneration.get(), buildJson(list))
        pendingSave.set(job)
        saver.execute {
            val latest = pendingSave.getAndSet(null) ?: return@execute
            if (latest.gen != saveGeneration.get()) return@execute
            try { prefs.edit().putString("conversations", latest.payload).apply() } catch (e: Exception) { }
        }
    }

    private fun attsJson(atts: List<Attachment>): JSONArray {
        val arr = JSONArray()
        for (a in atts) {
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("mime", a.mime)
                    .put("kind", a.kind)
                    .put("bytes", a.bytes)
                    .put("path", a.path)
                    .put("text", if (a.kind == "text") a.text else "")
            )
        }
        return arr
    }

    private fun buildJson(list: List<Conversation>): String {
        val arr = JSONArray()
        for (c in list.take(MAX_CONVERSATIONS)) {
            val ma = JSONArray()
            for (m in c.messages) {
                ma.put(
                    JSONObject()
                        .put("id", m.id)
                        .put("role", m.role)
                        .put("content", m.content)
                        .put("provider", m.providerId)
                        .put("reasoning", m.reasoning)
                        .put("thinkMs", m.thinkMs)
                        .put("tokens", m.tokens)
                        .put("genMs", m.genMs)
                        .put("status", m.status)
                        .put("atts", attsJson(m.atts))
                )
            }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("title", c.title)
                    .put("provider", c.providerId)
                    .put("model", c.model)
                    .put("updatedAt", c.updatedAt)
                    .put("pinned", c.pinned)
                    .put("titleLocked", c.titleLocked)
                    .put("messages", ma)
            )
        }
        return arr.toString()
    }

    /** Tunggu penyimpanan yang masih berjalan selesai (dipakai sebelum wipe). */
    fun flushSaves() {
        val latest = pendingSave.getAndSet(null)
        if (latest != null && latest.gen == saveGeneration.get()) {
            try { prefs.edit().putString("conversations", latest.payload).apply() } catch (e: Exception) { }
        }
        try { saver.submit { }.get(3, java.util.concurrent.TimeUnit.SECONDS) } catch (e: Exception) { }
    }

    /** Hapus berkas gambar lampiran yang tidak lagi dirujuk percakapan mana pun. */
    fun pruneAttachmentFiles(referenced: Set<String>) {
        val dir = java.io.File(appCtx.filesDir, "attach")
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (!f.isFile || !f.name.startsWith("img_")) continue
            val abs = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
            val stillUsed = referenced.any { ref ->
                ref.isNotBlank() && (ref == f.absolutePath || runCatching { java.io.File(ref).canonicalPath }.getOrNull() == abs)
            }
            if (!stillUsed) runCatching { f.delete() }
        }
    }

    fun wipeAll() {
        // Naikkan generasi dulu supaya simpanan lama yang masih antre tidak menulis ulang data.
        saveGeneration.incrementAndGet()
        flushSaves()
        prefs.edit().clear().apply()
        pruneAttachmentFiles(emptySet())
    }

    companion object {
        const val MAX_CONVERSATIONS = 80
    }
}