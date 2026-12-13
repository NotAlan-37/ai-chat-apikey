package com.damar.aichat

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ProviderDef(
    val id: String,
    val name: String,
    val defaultBase: String,
    val models: List<String>,
    val requiresKey: Boolean = true,
    val anthropic: Boolean = false,
    /** cara meminta penalaran: "native", "anthropic", "effort", "prompt" */
    val reasoning: String = "prompt",
    /** model yang mendukung gambar (multimodal) */
    val images: Boolean = true
)

object Providers {
    const val DEFAULT_SYSTEM_PROMPT =
        "Kamu adalah asisten AI yang membantu. Jawab dalam Bahasa Indonesia kecuali pengguna memakai bahasa lain."
    const val DEFAULT_USER_NAME = "Damar"

    val list: List<ProviderDef> = listOf(
        ProviderDef("deepseek", "DeepSeek", "https://api.deepseek.com/v1",
            listOf("deepseek-chat", "deepseek-reasoner"), reasoning = "native"),
        ProviderDef("openai", "OpenAI", "https://api.openai.com/v1",
            listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini"), reasoning = "effort"),
        ProviderDef("gemini", "Gemini",
            "https://generativelanguage.googleapis.com/v1beta/openai",
            listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"), reasoning = "prompt"),
        ProviderDef("claude", "Claude", "https://api.anthropic.com/v1",
            listOf("claude-sonnet-4-6", "claude-haiku-4-5-20251001", "claude-opus-4-7"),
            anthropic = true, reasoning = "anthropic"),
        ProviderDef("custom", "Server sendiri", "http://192.168.1.10:11434/v1",
            listOf("llama3.1", "qwen2.5"), requiresKey = false, reasoning = "prompt", images = false)
    )

    fun byId(id: String): ProviderDef = list.firstOrNull { it.id == id } ?: list.first()
}

/** Lampiran di composer. Gambar hanya hidup selama sesi (tidak disimpan). */
data class Attachment(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mime: String = "",
    val kind: String = "text",
    val text: String = "",
    val base64: String = "",
    val bytes: Int = 0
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
    val atts: List<Attachment> = emptyList()
)

data class Conversation(
    var id: String,
    var title: String,
    var providerId: String,
    var model: String,
    var updatedAt: Long,
    val messages: MutableList<Msg>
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

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            val enc = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            PREFIX + Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(enc, Base64.NO_WRAP)
        } catch (e: Exception) {
            LEGACY_PLAIN + plain
        }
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
    private val prefs = context.getSharedPreferences("aichat_store", Context.MODE_PRIVATE)

    fun getKey(providerId: String): String =
        SecretBox.decrypt(prefs.getString("key_" + providerId, "") ?: "")

    fun setKey(providerId: String, value: String) {
        prefs.edit().putString("key_" + providerId, SecretBox.encrypt(value.trim())).apply()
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
        get() = prefs.getString("thinking", "auto") ?: "auto"
        set(v) { prefs.edit().putString("thinking", v).apply() }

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
                            thinkMs = m.optLong("thinkMs", 0L)
                        ))
                    }
                }
                out.add(Conversation(
                    id = o.optString("id", i.toString()),
                    title = o.optString("title", "Chat baru"),
                    providerId = o.optString("provider", "deepseek"),
                    model = o.optString("model", ""),
                    updatedAt = o.optLong("updatedAt", 0L),
                    messages = msgs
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
    private val pendingSave = java.util.concurrent.atomic.AtomicReference<String?>(null)

    /**
     * Serialisasi + tulis riwayat di luar main thread. Kalau ada beberapa
     * penyimpanan beruntun, hanya yang terbaru yang benar-benar ditulis.
     */
    fun saveConversations(list: List<Conversation>) {
        val payload = buildJson(list)
        pendingSave.set(payload)
        saver.execute {
            val latest = pendingSave.getAndSet(null) ?: return@execute
            try { prefs.edit().putString("conversations", latest).apply() } catch (e: Exception) { }
        }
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
                )
            }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("title", c.title)
                    .put("provider", c.providerId)
                    .put("model", c.model)
                    .put("updatedAt", c.updatedAt)
                    .put("messages", ma)
            )
        }
        return arr.toString()
    }

    /** Tunggu penyimpanan yang masih berjalan selesai (dipakai sebelum wipe). */
    fun flushSaves() {
        val latest = pendingSave.getAndSet(null)
        if (latest != null) {
            try { prefs.edit().putString("conversations", latest).apply() } catch (e: Exception) { }
        }
        try { saver.submit { }.get(3, java.util.concurrent.TimeUnit.SECONDS) } catch (e: Exception) { }
    }
    fun wipeAll() {
        flushSaves()
        prefs.edit().clear().apply()
        Providers.list.forEach { p -> prefs.edit().remove("key_" + p.id).apply() }
    }

    companion object {
        const val MAX_CONVERSATIONS = 80
    }
}