package com.damar.aichat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ProviderDef(
    val id: String,
    val name: String,
    val defaultBase: String,
    val models: List<String>,
    val requiresKey: Boolean = true
)

object Providers {
    val list: List<ProviderDef> = listOf(
        ProviderDef("deepseek", "DeepSeek", "https://api.deepseek.com/v1", listOf("deepseek-chat", "deepseek-reasoner")),
        ProviderDef("openai", "OpenAI", "https://api.openai.com/v1", listOf("gpt-4o-mini", "gpt-4o")),
        ProviderDef("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", listOf("gemini-2.0-flash", "gemini-2.5-flash")),
        ProviderDef("claude", "Claude", "https://api.anthropic.com/v1", listOf("claude-sonnet-4-5", "claude-haiku-4-5")),
        ProviderDef("custom", "OpenAI-compatible", "https://api.openai.com/v1", listOf("gpt-4o-mini"), requiresKey = false)
    )
    fun byId(id: String): ProviderDef = list.firstOrNull { it.id == id } ?: list.first()
}

data class Msg(val role: String, val content: String)

data class Conversation(
    var id: String,
    var title: String,
    var providerId: String,
    var model: String,
    var updatedAt: Long,
    val messages: MutableList<Msg>
)

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("aichat_store", Context.MODE_PRIVATE)

    fun getKey(providerId: String): String = prefs.getString("key_" + providerId, "") ?: ""
    fun setKey(providerId: String, value: String) { prefs.edit().putString("key_" + providerId, value).apply() }

    fun getBase(providerId: String, def: String): String = prefs.getString("base_" + providerId, def) ?: def
    fun setBase(providerId: String, value: String) { prefs.edit().putString("base_" + providerId, value).apply() }

    fun getModel(providerId: String, def: String): String = prefs.getString("model_" + providerId, def) ?: def
    fun setModel(providerId: String, value: String) { if (value.isNotBlank()) prefs.edit().putString("model_" + providerId, value).apply() }

    var activeProvider: String
        get() = prefs.getString("active_provider", "deepseek") ?: "deepseek"
        set(v) { prefs.edit().putString("active_provider", v).apply() }

    var temperature: Float
        get() = prefs.getFloat("temperature", 0.7f)
        set(v) { prefs.edit().putFloat("temperature", v).apply() }

    var systemPrompt: String
        get() = prefs.getString("system_prompt", "Kamu adalah asisten AI yang membantu. Jawab dalam Bahasa Indonesia kecuali pengguna memakai bahasa lain.") ?: ""
        set(v) { prefs.edit().putString("system_prompt", v).apply() }

    var userName: String
        get() = prefs.getString("user_name", "Damar") ?: "Damar"
        set(v) { prefs.edit().putString("user_name", v).apply() }

    var streamingEnabled: Boolean
        get() = prefs.getBoolean("streaming", true)
        set(v) { prefs.edit().putBoolean("streaming", v).apply() }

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
                        msgs.add(Msg(m.optString("role", "user"), m.optString("content", "")))
                    }
                }
                out.add(Conversation(
                    o.optString("id", i.toString()),
                    o.optString("title", "Chat baru"),
                    o.optString("provider", "deepseek"),
                    o.optString("model", ""),
                    o.optLong("updatedAt", 0L),
                    msgs
                ))
            }
        } catch (e: Exception) { }
        return out
    }

    fun saveConversations(list: List<Conversation>) {
        val arr = JSONArray()
        for (c in list) {
            val ma = JSONArray()
            for (m in c.messages) ma.put(JSONObject().put("role", m.role).put("content", m.content))
            arr.put(JSONObject()
                .put("id", c.id)
                .put("title", c.title)
                .put("provider", c.providerId)
                .put("model", c.model)
                .put("updatedAt", c.updatedAt)
                .put("messages", ma))
        }
        prefs.edit().putString("conversations", arr.toString()).apply()
    }

    fun wipeAll() { prefs.edit().clear().apply() }
}
