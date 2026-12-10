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
        val snippet = body.trim().take(220)
        return when (code) {
            401 -> "API key ditolak atau tidak valid (401). Periksa kembali key di Pengaturan."
            403 -> "Akses ditolak (403). Mungkin key tidak punya izin untuk model ini."
            404 -> "Model atau alamat provider tidak ditemukan (404). Periksa nama model dan Base URL di Pengaturan."
            429 -> "Kuota atau rate limit tercapai (429). Tunggu sebentar lalu coba lagi."
            else -> if (snippet.isNotEmpty()) "HTTP " + code + ": " + snippet else "HTTP " + code
        }
    }

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Pair<String, String>>,
        temperature: Float,
        handle: ApiHandle,
        onToken: (String) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        Thread {
            try {
                val url = URL(baseUrl.trim().trimEnd('/') + "/chat/completions")
                val conn = url.openConnection() as HttpURLConnection
                handle.conn = conn
                conn.requestMethod = "POST"
                conn.connectTimeout = 20000
                conn.readTimeout = 120000
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Accept", "text/event-stream")
                if (apiKey.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer " + apiKey)
                conn.doOutput = true
                val arr = JSONArray()
                for ((role, content) in messages) arr.put(JSONObject().put("role", role).put("content", content))
                val body = JSONObject()
                    .put("model", model)
                    .put("stream", true)
                    .put("temperature", temperature.toDouble())
                    .put("messages", arr)
                val out = conn.outputStream
                out.write(body.toString().toByteArray(Charsets.UTF_8))
                out.close()
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = try { conn.errorStream?.bufferedReader()?.readText() ?: "" } catch (e: Exception) { "" }
                    if (!handle.stopped) onError(friendlyError(code, err))
                    return@Thread
                }
                val reader = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    if (handle.stopped) break
                    if (!line.startsWith("data:")) continue
                    val data = line.substring(5).trim()
                    if (data == "[DONE]") break
                    if (data.isEmpty()) continue
                    try {
                        val obj = JSONObject(data)
                        val choices = obj.optJSONArray("choices")
                        if (choices != null && choices.length() > 0) {
                            val delta = choices.getJSONObject(0).optJSONObject("delta")
                            if (delta != null) {
                                val c = delta.optString("content", "")
                                if (c.isNotEmpty()) onToken(c)
                            }
                        }
                    } catch (e: Exception) { }
                }
                if (!handle.stopped) onDone()
            } catch (e: Exception) {
                if (!handle.stopped) onError("Gagal terhubung ke provider: " + (e.message ?: "network error"))
            }
        }.start()
    }

    fun testConnection(baseUrl: String, apiKey: String, callback: (String) -> Unit) {
        Thread {
            val started = System.currentTimeMillis()
            try {
                val url = URL(baseUrl.trim().trimEnd('/') + "/models")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                if (apiKey.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer " + apiKey)
                val code = conn.responseCode
                val ms = System.currentTimeMillis() - started
                if (code in 200..299) {
                    callback("Terhubung · " + ms + " ms")
                } else {
                    val err = try { conn.errorStream?.bufferedReader()?.readText() ?: "" } catch (e: Exception) { "" }
                    callback(friendlyError(code, err))
                }
            } catch (e: Exception) {
                callback("Gagal terhubung: " + (e.message ?: "network error"))
            }
        }.start()
    }
}
