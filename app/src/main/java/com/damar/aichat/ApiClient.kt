package com.damar.aichat

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class ApiHandle {
    @Volatile var stopped: Boolean = false
    @Volatile var conn: HttpURLConnection? = null

    fun cancel() {
        stopped = true
        try { conn?.disconnect() } catch (e: Exception) { }
    }
}

object ApiClient {

    fun friendlyError(code: Int, body: String): String {
        val snippet = body.trim().take(240).replace("\n", " ")
        return when (code) {
            400 -> "Permintaan ditolak (400). Mungkin nama model salah." + if (snippet.isNotEmpty()) " " + snippet else ""
            401 -> "API key ditolak atau tidak valid (401). Periksa kembali key di Pengaturan."
            403 -> "Akses ditolak (403). Key ini tidak punya izin untuk model tersebut."
            404 -> "Model atau alamat provider tidak ditemukan (404). Periksa nama model dan Base URL."
            411 -> "Server menolak karena panjang body tidak diketahui (411). Coba lagi."
            429 -> "Kuota atau rate limit tercapai (429). Tunggu sebentar lalu coba lagi."
            in 500..599 -> "Provider sedang bermasalah (" + code + "). Coba lagi beberapa saat."
            else -> if (snippet.isNotEmpty()) "HTTP " + code + ": " + snippet else "HTTP " + code
        }
    }

    private fun open(
        baseUrl: String, apiKey: String, anthropic: Boolean, path: String
    ): HttpURLConnection {
        val url = URL(baseUrl.trim().trimEnd('/') + path)
        return (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 180000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) {
                if (anthropic) {
                    setRequestProperty("x-api-key", apiKey)
                    setRequestProperty("anthropic-version", "2023-06-01")
                    setRequestProperty("Authorization", "Bearer " + apiKey)
                } else {
                    setRequestProperty("Authorization", "Bearer " + apiKey)
                }
            }
        }
    }

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Pair<String, String>>,
        temperature: Float,
        anthropic: Boolean,
        handle: ApiHandle,
        onToken: (String) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        Thread {
            var conn: HttpURLConnection? = null
            try {
                val c = open(baseUrl, apiKey, anthropic, "/chat/completions")
                conn = c
                handle.conn = c
                c.requestMethod = "POST"
                c.setRequestProperty("Accept", "text/event-stream")
                c.doOutput = true

                val arr = JSONArray()
                for ((role, content) in messages) {
                    arr.put(JSONObject().put("role", role).put("content", content))
                }
                val payload = JSONObject()
                    .put("model", model)
                    .put("stream", true)
                    .put("temperature", temperature.toDouble())
                    .put("messages", arr)

                c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                val code = c.responseCode
                if (code !in 200..299) {
                    val err = runCatching { c.errorStream?.bufferedReader()?.use { r -> r.readText() } ?: "" }
                        .getOrDefault("")
                    if (!handle.stopped) onError(friendlyError(code, err))
                    return@Thread
                }

                val ctype = c.contentType ?: ""
                val reader = BufferedReader(InputStreamReader(c.inputStream, Charsets.UTF_8))
                if (!ctype.contains("event-stream", ignoreCase = true)) {
                    // Provider membalas JSON biasa, bukan SSE.
                    val whole = reader.use { it.readText() }
                    if (!handle.stopped) {
                        val text = extractFullText(whole)
                        if (text != null) onToken(text)
                        if (text != null) onDone() else onError(plainError(whole))
                    }
                    return@Thread
                }
                reader.use { r ->
                    while (true) {
                        val line = r.readLine() ?: break
                        if (handle.stopped) break
                        if (!line.startsWith("data:")) continue
                        val data = line.substring(5).trim()
                        if (data == "[DONE]") break
                        if (data.isEmpty()) continue
                        parseDelta(data)?.let { tok -> if (tok.isNotEmpty()) onToken(tok) }
                    }
                }
                if (!handle.stopped) onDone()
            } catch (e: Exception) {
                if (!handle.stopped) {
                    onError("Gagal terhubung: " + (e.message ?: "jaringan bermasalah") + ". Periksa internet dan Base URL.")
                }
            } finally {
                runCatching { conn?.disconnect() }
            }
        }.start()
    }

    private fun parseDelta(data: String): String? = runCatching {
        val obj = JSONObject(data)
        obj.optJSONArray("choices")?.let { choices ->
            if (choices.length() > 0) {
                val delta = choices.getJSONObject(0).optJSONObject("delta")
                if (delta != null) return@runCatching delta.optString("content", "")
                val msg = choices.getJSONObject(0).optJSONObject("message")
                if (msg != null) return@runCatching msg.optString("content", "")
            }
        }
        // Anthropic-style SSE event
        obj.optJSONObject("delta")?.let { d ->
            if (d.optString("type") == "text_delta") return@runCatching d.optString("text", "")
        }
        ""
    }.getOrNull()

    private fun extractFullText(body: String): String? = runCatching {
        val obj = JSONObject(body)
        obj.optJSONArray("choices")?.let { choices ->
            if (choices.length() > 0) {
                val c0 = choices.getJSONObject(0)
                val msg = c0.optJSONObject("message")
                if (msg != null) return@runCatching msg.optString("content", "")
                val txt = c0.optString("text", "")
                if (txt.isNotEmpty()) return@runCatching txt
            }
        }
        obj.optJSONArray("content")?.let { content ->
            if (content.length() > 0) {
                val sb = StringBuilder()
                for (i in 0 until content.length()) {
                    val part = content.getJSONObject(i)
                    if (part.optString("type") == "text") sb.append(part.optString("text", ""))
                }
                if (sb.isNotEmpty()) return@runCatching sb.toString()
            }
        }
        val err = obj.optJSONObject("error")?.optString("message", "")
        if (!err.isNullOrEmpty()) return@runCatching null
        null
    }.getOrNull()

    private fun plainError(body: String): String {
        val msg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message", "") ?: ""
        }.getOrDefault("")
        return if (msg.isNotBlank()) msg else "Provider membalas format yang tidak dikenal: " + body.take(160)
    }

    /** Tes koneksi: coba /models; kalau tidak ada, kirim satu token percobaan. */
    fun testConnection(
        baseUrl: String, apiKey: String, model: String, anthropic: Boolean, callback: (String, Boolean) -> Unit
    ) {
        Thread {
            val started = System.currentTimeMillis()
            try {
                val c = open(baseUrl, apiKey, anthropic, "/models")
                c.requestMethod = "GET"
                val code = c.responseCode
                val ms = System.currentTimeMillis() - started
                if (code in 200..299) {
                    runCatching { c.inputStream?.close() }
                    callback("Terhubung · " + ms + " ms", true)
                    return@Thread
                }
                runCatching { c.errorStream?.close() }
                runCatching { c.disconnect() }
            } catch (e: Exception) {
                // lanjut ke uji chat
            }
            try {
                val c2 = open(baseUrl, apiKey, anthropic, "/chat/completions")
                c2.requestMethod = "POST"
                c2.doOutput = true
                val body = JSONObject()
                    .put("model", model)
                    .put("max_tokens", 8)
                    .put("stream", false)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "ping")))
                c2.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = c2.responseCode
                val ms = System.currentTimeMillis() - started
                if (code in 200..299) {
                    runCatching { c2.inputStream?.close() }
                    callback("Terhubung · model " + model + " merespons · " + ms + " ms", true)
                } else {
                    val err = runCatching { c2.errorStream?.bufferedReader()?.use { it.readText() } ?: "" }
                        .getOrDefault("")
                    callback(friendlyError(code, err), false)
                }
                runCatching { c2.disconnect() }
            } catch (e: Exception) {
                callback("Gagal terhubung: " + (e.message ?: "jaringan bermasalah"), false)
            }
        }.start()
    }
}