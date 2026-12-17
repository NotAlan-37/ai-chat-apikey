package project.alan.aichat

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

/** Panggilan tool dari model (OpenAI-compatible function calling). */
data class ToolCall(
    val id: String,
    val name: String,
    val arguments: String
)

/** Satu pesan yang dikirim ke provider. Gambar hanya untuk pesan terakhir. */
data class ChatMsg(
    val role: String,
    val text: String,
    val images: List<Pair<String, String>> = emptyList(),
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String = ""
)

object ApiClient {

    private const val FREE_BUSY = "Mode gratis sedang penuh/limit, coba lagi nanti atau gunakan API key sendiri di Pengaturan."

    fun friendlyError(code: Int, body: String, free: Boolean = false): String {
        val snippet = body.trim().take(240).replace("\n", " ")
        return when (code) {
            400 -> "Permintaan ditolak (400). Mungkin nama model salah." + if (snippet.isNotEmpty()) " " + snippet else ""
            401 -> "API key ditolak atau tidak valid (401). Periksa kembali key di Pengaturan."
            403 -> "Akses ditolak (403). Key ini tidak punya izin untuk model tersebut."
            404 -> "Model atau alamat provider tidak ditemukan (404). Periksa nama model dan Base URL."
            411 -> "Server menolak karena panjang body tidak diketahui (411). Coba lagi."
            413 -> "Lampiran terlalu besar (413). Coba gambar yang lebih kecil."
            429 -> if (free) FREE_BUSY else "Kuota atau rate limit tercapai (429). Tunggu sebentar lalu coba lagi."
            503 -> if (free) FREE_BUSY else "Provider sedang bermasalah (503). Coba lagi beberapa saat."
            in 500..599 -> "Provider sedang bermasalah (" + code + "). Coba lagi beberapa saat."
            else -> if (snippet.isNotEmpty()) "HTTP " + code + ": " + snippet else "HTTP " + code
        }
    }

    private fun budget(level: String): Int = when (level) {
        "low" -> 2048
        "high" -> 16384
        else -> 8192
    }

    private fun open(
        baseUrl: String, apiKey: String, anthropic: Boolean, path: String
    ): HttpURLConnection {
        val url = URL(baseUrl.trim().trimEnd('/') + path)
        return (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 300000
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

    private fun dataUrl(mime: String, b64: String): String {
        val m = if (mime.isBlank()) "image/jpeg" else mime
        return "data:" + m + ";base64," + b64
    }

    private fun openAiMessages(messages: List<ChatMsg>): JSONArray {
        val arr = JSONArray()
        for (m in messages) {
            val o = JSONObject().put("role", m.role)
            if (m.role == "tool") {
                o.put("tool_call_id", m.toolCallId)
                o.put("content", m.text)
            } else if (m.role == "assistant" && m.toolCalls.isNotEmpty()) {
                o.put("content", if (m.text.isBlank()) JSONObject.NULL else m.text)
                val tc = JSONArray()
                for (c in m.toolCalls) {
                    tc.put(
                        JSONObject().put("id", c.id).put("type", "function").put(
                            "function",
                            JSONObject().put("name", c.name).put("arguments", c.arguments.ifBlank { "{}" })
                        )
                    )
                }
                o.put("tool_calls", tc)
            } else if (m.images.isEmpty()) {
                o.put("content", m.text)
            } else {
                val parts = JSONArray()
                if (m.text.isNotBlank()) {
                    parts.put(JSONObject().put("type", "text").put("text", m.text))
                }
                for ((mime, b64) in m.images) {
                    parts.put(
                        JSONObject().put("type", "image_url")
                            .put("image_url", JSONObject().put("url", dataUrl(mime, b64)))
                    )
                }
                o.put("content", parts)
            }
            arr.put(o)
        }
        return arr
    }

    private fun anthropicMessages(messages: List<ChatMsg>): JSONArray {
        val arr = JSONArray()
        for (m in messages) {
            val o = JSONObject().put("role", m.role)
            if (m.images.isEmpty()) {
                o.put("content", m.text)
            } else {
                val parts = JSONArray()
                for ((mime, b64) in m.images) {
                    parts.put(
                        JSONObject().put("type", "image").put(
                            "source",
                            JSONObject().put("type", "base64")
                                .put("media_type", if (mime.isBlank()) "image/jpeg" else mime)
                                .put("data", b64)
                        )
                    )
                }
                if (m.text.isNotBlank()) parts.put(JSONObject().put("type", "text").put("text", m.text))
                o.put("content", parts)
            }
            arr.put(o)
        }
        return arr
    }

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMsg>,
        temperature: Float,
        thinking: String,
        provider: ProviderConfig,
        handle: ApiHandle,
        onToken: (String) -> Unit,
        onReasoning: (String) -> Unit,
        onUsage: (Int) -> Unit = {},
        onDone: () -> Unit,
        onError: (String) -> Unit,
        tools: JSONArray? = null,
        onToolCalls: (List<ToolCall>) -> Unit = {}
    ) {
        val anthropic = provider.anthropic
        Thread {
            val free = provider.id == Providers.FREE_PROVIDER_ID
            var conn: HttpURLConnection? = null
            try {
                val path = if (anthropic) "/messages" else "/chat/completions"
                val c = open(baseUrl, apiKey, anthropic, path)
                conn = c
                handle.conn = c
                c.requestMethod = "POST"
                c.setRequestProperty("Accept", "text/event-stream")
                c.doOutput = true

                val payload = JSONObject().put("model", model).put("stream", true)
                val systemText = messages.firstOrNull { it.role == "system" }?.text
                val rest = messages.filter { it.role != "system" }

                if (anthropic) {
                    if (!systemText.isNullOrBlank()) payload.put("system", systemText)
                    payload.put("messages", anthropicMessages(rest))
                    val want = thinking != "auto"
                    var maxTokens = 8192
                    if (want) {
                        val b = budget(thinking)
                        maxTokens = b + 4096
                        payload.put(
                            "thinking",
                            JSONObject().put("type", "enabled").put("budget_tokens", b)
                        )
                        payload.put("temperature", 1.0)
                    } else {
                        payload.put("temperature", temperature.toDouble())
                    }
                    payload.put("max_tokens", maxTokens)
                } else {
                    payload.put("messages", openAiMessages(messages))
                    payload.put("temperature", temperature.toDouble())
                    if (!free) payload.put("stream_options", JSONObject().put("include_usage", true))
                    if (thinking != "auto" && provider.reasoning == "effort") {
                        payload.put("reasoning_effort", thinking)
                    }
                    if (thinking != "auto" && provider.id == "gemini") {
                        payload.put("reasoning_effort", thinking)
                    }
                    if (tools != null && tools.length() > 0) payload.put("tools", tools)
                }

                c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                val code = c.responseCode
                if (code !in 200..299) {
                    val err = runCatching { c.errorStream?.bufferedReader()?.use { r -> r.readText() } ?: "" }
                        .getOrDefault("")
                    if (!handle.stopped) onError(friendlyError(code, err, free))
                    return@Thread
                }

                val ctype = c.contentType ?: ""
                val reader = BufferedReader(InputStreamReader(c.inputStream, Charsets.UTF_8))
                if (!ctype.contains("event-stream", ignoreCase = true)) {
                    val whole = reader.use { it.readText() }
                    if (!handle.stopped) {
                        val r = extractReasoning(whole, anthropic)
                        if (!r.isNullOrEmpty()) onReasoning(r)
                        val ut = usageOf(whole, anthropic)
                        if (ut > 0) onUsage(ut)
                        val text = extractFullText(whole, anthropic)
                        val tcs: List<ToolCall> = if (anthropic) emptyList() else extractToolCalls(whole)
                        if (!text.isNullOrBlank() || tcs.isNotEmpty()) {
                            if (!text.isNullOrBlank()) onToken(text)
                            if (tcs.isNotEmpty()) onToolCalls(tcs)
                            onDone()
                        } else onError(plainError(whole))
                    }
                    return@Thread
                }
                var gotText = false
                var sawDone = false
                var streamErr: String? = null
                var usedTokens = 0
                val raw = StringBuilder()
                val tcAcc = sortedMapOf<Int, ToolAccum>()
                reader.use { r ->
                    while (true) {
                        val line = r.readLine() ?: break
                        if (handle.stopped) break
                        if (!line.startsWith("data:")) continue
                        val data = line.substring(5).trim()
                        if (data == "[DONE]") {
                            sawDone = true
                            break
                        }
                        if (data.isEmpty()) continue
                        val err = streamError(data)
                        if (err != null) {
                            streamErr = err
                            break
                        }
                        if (raw.length < 40000) raw.append(data).append('\n')
                        val uu = usageOf(data, anthropic)
                        if (uu > 0) usedTokens = uu
                        if (isStreamDone(data, anthropic)) sawDone = true
                        val d = parseDelta(data, anthropic)
                        val rsn = d.reasoning
                        if (!rsn.isNullOrEmpty()) onReasoning(rsn)
                        val txt = d.text
                        if (!txt.isNullOrEmpty()) {
                            gotText = true
                            onToken(txt)
                        }
                        for (tc in d.toolCalls) {
                            val acc = tcAcc.getOrPut(tc.index) { ToolAccum() }
                            if (!tc.id.isNullOrBlank()) acc.id = tc.id
                            if (!tc.name.isNullOrBlank() && acc.name.isBlank()) acc.name = tc.name
                            if (!tc.args.isNullOrEmpty()) acc.args.append(tc.args)
                        }
                    }
                }
                if (usedTokens > 0) onUsage(usedTokens)
                val toolCalls: List<ToolCall> = tcAcc.values.mapIndexed { i, a ->
                    ToolCall(
                        id = a.id.ifBlank { "call_" + i },
                        name = a.name.trim(),
                        arguments = a.args.toString().ifBlank { "{}" }
                    )
                }.filter { it.name.isNotBlank() }
                if (!handle.stopped) {
                    val se = streamErr
                    if (se != null) {
                        onError(se)
                    } else if (toolCalls.isNotEmpty()) {
                        if (!gotText) {
                            val rescued = salvage(raw.toString())
                            if (!rescued.isNullOrBlank()) onToken(rescued)
                        }
                        onToolCalls(toolCalls)
                        onDone()
                    } else {
                        when {
                            sawDone -> {
                                if (!gotText) {
                                    val rescued = salvage(raw.toString())
                                    if (!rescued.isNullOrBlank()) onToken(rescued)
                                }
                                onDone()
                            }
                            !gotText -> {
                                val rescued = salvage(raw.toString())
                                if (!rescued.isNullOrBlank()) {
                                    onToken(rescued)
                                    onDone()
                                } else {
                                    val snip = raw.toString().replace("\n", " ").take(160)
                                    onError(
                                        "Koneksi terputus sebelum provider mengirim jawaban" +
                                            (if (snip.isBlank()) "." else ". Cuplikan balasan: " + snip)
                                    )
                                }
                            }
                            else -> onError("Koneksi terputus sebelum jawaban selesai. Jawaban mungkin terpotong.")
                        }
                    }
                }
            } catch (e: Exception) {
                if (!handle.stopped) {
                    val msg = e.message ?: ""
                    if (free && (e is java.net.SocketTimeoutException ||
                            msg.contains("timed out", true) || msg.contains("timeout", true))
                    ) {
                        onError(FREE_BUSY)
                    } else {
                        onError("Gagal terhubung: " + (e.message ?: "jaringan bermasalah") + ". Periksa internet dan Base URL.")
                    }
                }
            } finally {
                runCatching { conn?.disconnect() }
            }
        }.start()
    }

    private class ToolAccum(var id: String = "", var name: String = "", val args: StringBuilder = StringBuilder())

    private data class ToolCallDelta(
        val index: Int,
        val id: String?,
        val name: String?,
        val args: String?
    )

    private data class Delta(
        val text: String?,
        val reasoning: String?,
        val toolCalls: List<ToolCallDelta> = emptyList()
    )

    private fun parseDelta(data: String, anthropic: Boolean): Delta = runCatching {
        val obj = JSONObject(data)
        if (anthropic) {
            val type = obj.optString("type", "")
            if (type == "content_block_delta") {
                val d = obj.optJSONObject("delta")
                if (d != null) {
                    when (d.optString("type")) {
                        "thinking_delta" -> return@runCatching Delta(null, d.optString("thinking", ""))
                        "text_delta" -> return@runCatching Delta(d.optString("text", ""), null)
                    }
                }
            }
            if (type == "content_block_start") {
                val b = obj.optJSONObject("content_block")
                if (b != null && b.optString("type") == "thinking") {
                    return@runCatching Delta(null, b.optString("thinking", ""))
                }
            }
            return@runCatching Delta(null, null)
        }
        val choices = obj.optJSONArray("choices")
        if (choices != null && choices.length() > 0) {
            val c0 = choices.getJSONObject(0)
            val delta = c0.optJSONObject("delta")
            if (delta != null) {
                val reason = jstr(delta, "reasoning_content").ifBlank { jstr(delta, "reasoning") }
                return@runCatching Delta(
                    jstr(delta, "content").ifEmpty { null },
                    reason.ifBlank { null },
                    parseToolCalls(delta.optJSONArray("tool_calls"))
                )
            }
            val msg = c0.optJSONObject("message")
            if (msg != null) {
                val r = jstr(msg, "reasoning_content")
                return@runCatching Delta(jstr(msg, "content").ifEmpty { null }, r.ifBlank { null })
            }
        }
        // beberapa gateway mengirim {delta:{...}} langsung
        obj.optJSONObject("delta")?.let { d ->
            if (d.optString("type") == "text_delta") return@runCatching Delta(d.optString("text", ""), null)
        }
        Delta(null, null)
    }.getOrDefault(Delta(null, null))

    /** Ambil string dengan aman: field JSON null tidak boleh jadi teks "null". */
    private fun jstr(o: JSONObject?, key: String): String =
        if (o == null || o.isNull(key)) "" else o.optString(key, "")

    private fun parseToolCalls(arr: JSONArray?): List<ToolCallDelta> {
        if (arr == null) return emptyList()
        val out = mutableListOf<ToolCallDelta>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val fn = o.optJSONObject("function")
            val idx = if (o.has("index")) o.optInt("index", i) else i
            val id = if (o.has("id") && !o.isNull("id")) o.optString("id", "") else null
            val name = fn?.let { if (it.has("name") && !it.isNull("name")) it.optString("name", "") else null }
            val args = fn?.let { if (it.has("arguments") && !it.isNull("arguments")) it.optString("arguments", "") else null }
            out.add(ToolCallDelta(idx, id, name, args))
        }
        return out
    }

    /** Tool call pada balasan non-streaming: choices[0].message.tool_calls. */
    private fun extractToolCalls(body: String): List<ToolCall> = runCatching {
        val obj = JSONObject(body)
        val msg = obj.optJSONArray("choices")?.takeIf { it.length() > 0 }
            ?.getJSONObject(0)?.optJSONObject("message") ?: return@runCatching emptyList()
        val arr = msg.optJSONArray("tool_calls") ?: return@runCatching emptyList()
        val out = mutableListOf<ToolCall>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val fn = o.optJSONObject("function") ?: continue
            val name = fn.optString("name", "").trim()
            if (name.isBlank()) continue
            val args = fn.opt("arguments")?.let { if (it is JSONObject) it.toString() else it.toString() } ?: "{}"
            out.add(ToolCall(o.optString("id", "call_" + i).ifBlank { "call_" + i }, name, args.ifBlank { "{}" }))
        }
        out
    }.getOrDefault(emptyList())

    /** Pesan error yang dikirim provider di dalam event SSE. */
    private fun streamError(data: String): String? = runCatching {
        val o = JSONObject(data)
        if (o.has("error") && !o.isNull("error")) {
            val e = o.opt("error")
            val msg = when (e) {
                is JSONObject -> e.optString("message", "").ifBlank { e.optString("type", "") }
                is String -> e
                else -> ""
            }
            return@runCatching msg.ifBlank { "Provider mengembalikan error." }
        }
        if (o.optString("type", "") == "error") {
            return@runCatching o.optString("message", "").ifBlank { "Provider mengembalikan error." }
        }
        null
    }.getOrNull()

    /** Tanda selesai normal: [DONE] ditangani terpisah, finish_reason / message_stop di sini. */
    private fun isStreamDone(data: String, anthropic: Boolean): Boolean = runCatching {
        val o = JSONObject(data)
        if (anthropic) {
            val type = o.optString("type", "")
            if (type == "message_stop") return@runCatching true
            if (type == "message_delta") {
                val delta = o.optJSONObject("delta")
                if (delta != null && !delta.isNull("stop_reason") &&
                    delta.optString("stop_reason", "").isNotBlank()
                ) return@runCatching true
            }
            false
        } else {
            val choices = o.optJSONArray("choices") ?: return@runCatching false
            var done = false
            for (i in 0 until choices.length()) {
                val c = choices.optJSONObject(i) ?: continue
                if (!c.isNull("finish_reason") && c.optString("finish_reason", "").isNotBlank()) {
                    done = true
                    break
                }
            }
            done
        }
    }.getOrDefault(false)

    private fun extractFullText(body: String, anthropic: Boolean): String? = runCatching {
        val obj = JSONObject(body)
        if (anthropic) {
            val arr = obj.optJSONArray("content")
            if (arr != null) {
                val sb = StringBuilder()
                for (i in 0 until arr.length()) {
                    val part = arr.getJSONObject(i)
                    if (part.optString("type") == "text") sb.append(part.optString("text", ""))
                }
                if (sb.isNotEmpty()) return@runCatching sb.toString()
            }
        }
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
        null
    }.getOrNull()

    private fun extractReasoning(body: String, anthropic: Boolean): String? = runCatching {
        val obj = JSONObject(body)
        if (anthropic) {
            val arr = obj.optJSONArray("content") ?: return@runCatching null
            val sb = StringBuilder()
            for (i in 0 until arr.length()) {
                val part = arr.getJSONObject(i)
                if (part.optString("type") == "thinking") sb.append(part.optString("thinking", ""))
            }
            return@runCatching if (sb.isEmpty()) null else sb.toString()
        }
        val msg = obj.optJSONArray("choices")?.takeIf { it.length() > 0 }?.getJSONObject(0)?.optJSONObject("message")
        val r = msg?.optString("reasoning_content", "") ?: ""
        if (r.isBlank()) null else r
    }.getOrNull()

    /** Ambil teks dari balasan yang formatnya tidak dikenal (gateway custom). */
    private fun salvage(raw: String): String? {
        if (raw.isBlank()) return null
        val sb = StringBuilder()
        for (ln in raw.split('\n')) {
            val o = runCatching { JSONObject(ln.trim()) }.getOrNull() ?: continue
            collectText(o, sb)
        }
        val out = sb.toString().trim()
        return if (out.isEmpty()) null else out
    }

    private fun collectText(o: JSONObject, sb: StringBuilder) {
        for (k in o.keys()) {
            if (k != "content" && k != "text" && k != "output_text" && k != "response" && k != "delta") continue
            when (val v = o.opt(k)) {
                is String -> if (v.isNotBlank()) sb.append(v)
                is JSONObject -> collectText(v, sb)
                is JSONArray -> for (i in 0 until v.length()) {
                    val e = v.opt(i)
                    if (e is String) sb.append(e) else if (e is JSONObject) collectText(e, sb)
                }
            }
        }
    }

    private fun plainError(body: String): String {
        val msg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message", "") ?: ""
        }.getOrDefault("")
        return if (msg.isNotBlank()) msg else "Provider membalas format yang tidak dikenal: " + body.take(160)
    }

    /** Tes koneksi: coba /models; kalau tidak ada, kirim satu token percobaan. */
    fun testConnection(
        baseUrl: String, apiKey: String, model: String, anthropic: Boolean, callback: (String, Boolean) -> Unit,
        free: Boolean = false
    ) {
        Thread {
            val started = System.currentTimeMillis()
            if (!anthropic) {
                try {
                    val c = open(baseUrl, apiKey, false, "/models")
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
            }
            try {
                val path = if (anthropic) "/messages" else "/chat/completions"
                val c2 = open(baseUrl, apiKey, anthropic, path)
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
                    callback(friendlyError(code, err, free), false)
                }
                runCatching { c2.disconnect() }
            } catch (e: Exception) {
                val msg = e.message ?: ""
                if (free && (e is java.net.SocketTimeoutException ||
                        msg.contains("timed out", true) || msg.contains("timeout", true))
                ) {
                    callback(FREE_BUSY, false)
                } else {
                    callback("Gagal terhubung: " + (e.message ?: "jaringan bermasalah"), false)
                }
            }
        }.start()
    }

    private fun usageOf(data: String, anthropic: Boolean): Int = runCatching {
        val o = JSONObject(data)
        val u = o.optJSONObject("usage") ?: return@runCatching 0
        if (anthropic) u.optInt("output_tokens", 0) else u.optInt("completion_tokens", 0)
    }.getOrDefault(0)

    /** Daftar model dari provider (OpenAI /models, Anthropic /models, Gemini ?key=). */
    fun listModels(provider: ProviderConfig, apiKey: String, callback: (List<String>, String?) -> Unit) {
        Thread {
            var c: HttpURLConnection? = null
            try {
                val base = provider.baseUrl.trimEnd('/')
                val url = when {
                    provider.id == Providers.FREE_PROVIDER_ID -> URL("https://text.pollinations.ai/models")
                    provider.apiType == "gemini" && apiKey.isNotBlank() ->
                        URL(base + "/models?key=" + java.net.URLEncoder.encode(apiKey, "UTF-8"))
                    else -> URL(base + "/models")
                }
                c = url.openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 20000
                c.setRequestProperty("Accept", "application/json")
                // Jangan kirim Authorization kalau API key kosong (provider gratis tanpa key).
                if (apiKey.isNotBlank() && provider.apiType != "gemini") {
                    c.setRequestProperty("Authorization", "Bearer " + apiKey)
                }
                if (provider.anthropic && apiKey.isNotBlank()) {
                    c.setRequestProperty("x-api-key", apiKey)
                    c.setRequestProperty("anthropic-version", "2023-06-01")
                }
                val code = c.responseCode
                val body = (if (code in 200..299) c.inputStream else c.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    val friendly = friendlyError(code, body, provider.id == Providers.FREE_PROVIDER_ID)
                    callback(emptyList(), "Gagal memuat model (" + code + "). " + friendly.take(160))
                    return@Thread
                }
                val names = mutableListOf<String>()
                val trimmed = body.trim()
                if (trimmed.startsWith("[")) {
                    val arr = JSONArray(trimmed)
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        var n = o.optString("name", "")
                        if (n.isBlank()) n = o.optString("id", "")
                        if (provider.apiType == "gemini") n = n.removePrefix("models/")
                        if (n.isNotBlank()) names.add(n)
                    }
                } else {
                    val root = JSONObject(trimmed)
                    val arr = root.optJSONArray("data") ?: root.optJSONArray("models")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            var n = o.optString("id", "")
                            if (n.isBlank()) n = o.optString("name", "")
                            if (provider.apiType == "gemini") n = n.removePrefix("models/")
                            if (n.isNotBlank()) names.add(n)
                        }
                    }
                }
                val out = names.distinct().sorted()
                callback(out, if (out.isEmpty()) "Provider tidak mengembalikan model" else null)
            } catch (e: Exception) {
                callback(emptyList(), "Gagal memuat model: " + (e.message ?: "jaringan"))
            } finally {
                runCatching { c?.disconnect() }
            }
        }.start()
    }

    /** Uji satu model (blocking). Dipakai worker pool agar batas paralel benar-benar berlaku. */
    fun testModelBlocking(provider: ProviderConfig, apiKey: String, model: String): Triple<Boolean, Long, String> {
        val started = System.currentTimeMillis()
        var c: HttpURLConnection? = null
        return try {
            val anthropic = provider.anthropic
            val base = provider.baseUrl.trimEnd('/')
            c = URL(base + (if (anthropic) "/messages" else "/chat/completions")).openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 40000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            if (apiKey.isNotBlank()) {
                c.setRequestProperty("Authorization", "Bearer " + apiKey)
                if (anthropic) {
                    c.setRequestProperty("x-api-key", apiKey)
                    c.setRequestProperty("anthropic-version", "2023-06-01")
                }
            }
            val payload = JSONObject()
                .put("model", model)
                .put("max_tokens", 8)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "ping")))
            c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            val ms = System.currentTimeMillis() - started
            if (code in 200..299) Triple(true, ms, ms.toString() + " ms")
            else Triple(false, ms, friendlyError(code, text, provider.id == Providers.FREE_PROVIDER_ID).take(90))
        } catch (e: Exception) {
            Triple(false, System.currentTimeMillis() - started, e.message ?: "gagal")
        } finally {
            runCatching { c?.disconnect() }
        }
    }

    /** Uji satu model dengan permintaan sangat kecil, ukur waktunya. */
    fun testModel(provider: ProviderConfig, apiKey: String, model: String, callback: (Boolean, Long, String) -> Unit) {
        Thread {
            val r = testModelBlocking(provider, apiKey, model)
            callback(r.first, r.second, r.third)
        }.start()
    }
}
