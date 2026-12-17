package project.alan.aichat

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ToolContext(
    val store: Store,
    val memory: MemoryStore,
    val sessionId: String,
    val socialEndpoint: String,
    val socialToken: String,
    val onStatus: (String) -> Unit = {}
)

/**
 * Local tools untuk function calling OpenAI-compatible. Semua implementasi memakai
 * HttpURLConnection + org.json + SQLite bawaan Android supaya tidak menambah dependensi.
 */
object LocalTools {
    private const val UA = "bloom-android/0.8.5"
    private const val TREE_TTL_MS = 20 * 60 * 1000L
    private const val MAX_TREE_CHARS = 12000
    private const val MAX_FILE_CHARS = 12000
    private const val MAX_TOOL_CHARS = 10000

    // ---------- definisi tool (format OpenAI tools) ----------

    fun definitions(github: Boolean, web: Boolean, social: Boolean, memory: Boolean): JSONArray {
        val arr = JSONArray()
        if (github) {
            arr.put(
                fn(
                    "github_list_files",
                    "Daftar seluruh file dalam repo GitHub publik (recursive tree). Hasil di-cache lokal 20 menit per repo. Gunakan sekali di awal saat mengenal repo baru atau saat user minta cek update dengan force_refresh=true; setelah tahu path, pakai github_read_file.",
                    obj(
                        "owner" to str("Pemilik repo, mis. octocat"),
                        "repo" to str("Nama repo"),
                        "branch" to str("Branch (opsional; default coba main lalu master)"),
                        "force_refresh" to bool("true untuk memaksa ambil ulang dan mengabaikan cache")
                    ),
                    listOf("owner", "repo")
                )
            )
            arr.put(
                fn(
                    "github_read_file",
                    "Baca isi file teks dari repo GitHub publik lewat raw.githubusercontent.com (tanpa kuota API, tanpa perlu daftar file kalau path sudah diketahui).",
                    obj(
                        "owner" to str("Pemilik repo"),
                        "repo" to str("Nama repo"),
                        "path" to str("Path file di dalam repo, mis. app/src/main/Main.kt"),
                        "branch" to str("Branch (opsional; default main lalu master)")
                    ),
                    listOf("owner", "repo", "path")
                )
            )
        }
        if (web) {
            arr.put(
                fn(
                    "read_webpage",
                    "Baca isi sebuah URL halaman web dan kembalikan teks bersih / Markdown yang ringkas dan hemat token.",
                    obj("url" to str("URL halaman yang akan dibaca")),
                    listOf("url")
                )
            )
        }
        if (social) {
            arr.put(
                fn(
                    "fetch_social_video",
                    "Ambil metadata dan transkrip video YouTube/TikTok lewat endpoint crawler yang diatur pengguna (yt-dlp / Apify / Remote MCP). Kalau endpoint belum diatur, tool mengembalikan instruksi singkat untuk disampaikan ke pengguna.",
                    obj(
                        "url" to str("URL video YouTube/TikTok"),
                        "platform" to str("Platform: youtube, tiktok, atau auto")
                    ),
                    listOf("url")
                )
            )
        }
        if (memory) {
            arr.put(
                fn(
                    "update_core_memory",
                    "Simpan atau perbarui fakta PERMANEN tentang pengguna di memori inti (selalu masuk system prompt, total maks 1000 karakter). Hanya untuk fakta permanen tentang user, bukan info sementara.",
                    obj(
                        "key" to str("Kunci singkat, mis. nama, bahasa, preferensi_kode"),
                        "content" to str("Isi fakta yang ringkas")
                    ),
                    listOf("key", "content")
                )
            )
            arr.put(
                fn(
                    "save_note",
                    "Simpan catatan proyek/keputusan penting ke memori sesi (tidak selalu masuk prompt; dicari saat relevan). Gunakan saat user bilang 'ingat ini' atau ada keputusan/progres penting.",
                    obj(
                        "title" to str("Judul singkat catatan"),
                        "content" to str("Isi catatan yang jelas"),
                        "tags" to str("Tag dipisah koma (opsional)")
                    ),
                    listOf("title", "content")
                )
            )
            arr.put(
                fn(
                    "search_notes",
                    "Cari catatan memori sesi berdasarkan kata kunci pada judul, isi, atau tag. Panggil ini dulu saat user merujuk obrolan/proyek lama.",
                    obj("query" to str("Kata kunci pencarian")),
                    listOf("query")
                )
            )
            arr.put(
                fn(
                    "list_recent_notes",
                    "Tampilkan catatan memori sesi yang terbaru. Panggil saat user merujuk obrolan/proyek lama tanpa kata kunci jelas.",
                    obj("limit" to int("Jumlah catatan (1-20, default 8)"))
                )
            )
            arr.put(
                fn(
                    "delete_note",
                    "Hapus satu catatan memori sesi berdasarkan id.",
                    obj("id" to int("ID catatan")),
                    listOf("id")
                )
            )
        }
        return arr
    }

    // ---------- eksekusi ----------

    fun execute(name: String, args: JSONObject, ctx: ToolContext): String {
        val result = try {
            when (name) {
                "github_list_files" -> githubList(args, ctx)
                "github_read_file" -> githubRead(args, ctx)
                "read_webpage" -> readWebPage(args, ctx)
                "fetch_social_video" -> socialVideo(args, ctx)
                "update_core_memory" -> updateCore(args, ctx)
                "save_note" -> saveNote(args, ctx)
                "search_notes" -> searchNotes(args, ctx)
                "list_recent_notes" -> listRecent(args, ctx)
                "delete_note" -> deleteNote(args, ctx)
                else -> "Tool tidak dikenal: " + name
            }
        } catch (e: Exception) {
            "Tool " + name + " gagal: " + (e.message ?: "kesalahan tidak diketahui")
        }
        return trimResult(result, MAX_TOOL_CHARS)
    }

    // ---------- GitHub ----------

    private fun githubList(args: JSONObject, ctx: ToolContext): String {
        val owner = args.optString("owner").trim().trim('/')
        val repo = args.optString("repo").trim().trim('/').removeSuffix(".git")
        val branchArg = args.optString("branch").trim()
        val force = args.optBoolean("force_refresh", false)
        if (owner.isBlank() || repo.isBlank()) return "Parameter owner dan repo wajib diisi."
        val cacheKey = ((owner + "/" + repo).lowercase() + (if (branchArg.isNotBlank()) "@" + branchArg.lowercase() else ""))
        if (!force) {
            val cached = ctx.store.getGithubCache(cacheKey)
            if (cached != null) {
                return "[cache lokal, berlaku 20 menit] Daftar file " + owner + "/" + repo +
                    " (branch " + cached.first + "):\n" + cached.second
            }
        }
        val branches = if (branchArg.isNotBlank()) listOf(branchArg) else listOf("main", "master")
        var lastErr = ""
        for (b in branches) {
            ctx.onStatus("Membaca daftar file GitHub " + owner + "/" + repo + " (" + b + ")…")
            val url = "https://api.github.com/repos/" + enc(owner) + "/" + enc(repo) +
                "/git/trees/" + encPath(b) + "?recursive=1"
            val res = request(url, headers = mapOf("Accept" to "application/vnd.github+json"))
            if (res.code == 200) {
                val obj = runCatching { JSONObject(res.body) }.getOrNull()
                    ?: return "Balasan GitHub tidak bisa dibaca."
                val tree = obj.optJSONArray("tree") ?: JSONArray()
                val files = mutableListOf<String>()
                for (i in 0 until tree.length()) {
                    val e = tree.optJSONObject(i) ?: continue
                    if (e.optString("type") == "blob") {
                        val p = e.optString("path", "")
                        if (p.isNotBlank()) files.add(p)
                    }
                }
                files.sort()
                val truncated = obj.optBoolean("truncated", false)
                val sb = StringBuilder()
                sb.append("Repo: ").append(owner).append("/").append(repo)
                    .append(" · branch: ").append(b).append(" · ").append(files.size).append(" file")
                if (truncated) sb.append(" (tree dari GitHub terpotong)")
                sb.append("\n")
                var used = 0
                var shown = 0
                for (f in files) {
                    if (used + f.length + 1 > MAX_TREE_CHARS) break
                    sb.append(f).append("\n")
                    used += f.length + 1
                    shown++
                }
                if (shown < files.size) {
                    sb.append("…(").append(files.size - shown)
                        .append(" file lain tidak ditampilkan; panggil github_read_file dengan path spesifik)")
                }
                val data = sb.toString().trim()
                ctx.store.putGithubCache(cacheKey, b, data)
                return data
            }
            lastErr = when (res.code) {
                404 -> "Repo atau branch tidak ditemukan (404): " + owner + "/" + repo + " branch " + b
                403, 429 -> "Rate limit GitHub API tercapai (" + res.code + "). Coba lagi beberapa menit, atau panggil github_read_file untuk path yang sudah diketahui."
                else -> "GitHub API error " + res.code + ": " + res.body.take(180).replace("\n", " ")
            }
            if (res.code == 403 || res.code == 429) break
        }
        return lastErr.ifBlank { "Gagal mengambil daftar file dari GitHub." }
    }

    private fun githubRead(args: JSONObject, ctx: ToolContext): String {
        val owner = args.optString("owner").trim().trim('/')
        val repo = args.optString("repo").trim().trim('/').removeSuffix(".git")
        val path = args.optString("path").trim().trimStart('/')
        val branchArg = args.optString("branch").trim()
        if (owner.isBlank() || repo.isBlank() || path.isBlank()) return "Parameter owner, repo, dan path wajib diisi."
        val branches = if (branchArg.isNotBlank()) listOf(branchArg) else listOf("main", "master")
        for (b in branches) {
            ctx.onStatus("Membaca file GitHub " + path + "…")
            val url = "https://raw.githubusercontent.com/" + enc(owner) + "/" + enc(repo) + "/" +
                encPath(b) + "/" + encPath(path)
            val res = request(url, headers = mapOf("Accept" to "text/plain, */*"))
            if (res.code == 200) {
                val head = "File: " + owner + "/" + repo + "/" + path + " (branch " + b + ", " + res.body.length + " karakter)\n\n"
                return head + trimResult(res.body, MAX_FILE_CHARS)
            }
            if (res.code != 404) {
                return "Gagal membaca file GitHub (HTTP " + res.code + "): " + res.body.take(160).replace("\n", " ")
            }
        }
        return "File tidak ditemukan: " + owner + "/" + repo + "/" + path +
            (if (branchArg.isNotBlank()) " di branch " + branchArg else " di branch main maupun master")
    }

    // ---------- Web reader ----------

    private fun readWebPage(args: JSONObject, ctx: ToolContext): String {
        var url = args.optString("url").trim()
        if (url.isBlank()) return "Parameter url wajib diisi."
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url
        ctx.onStatus("Membaca halaman web…")
        val jina = request(
            "https://r.jina.ai/" + url,
            headers = mapOf("Accept" to "text/plain", "X-Return-Format" to "markdown"),
            connectTimeout = 9000,
            readTimeout = 16000,
            maxBytes = 1024 * 1024
        )
        if (jina.code in 200..299) {
            val clean = cleanReaderText(jina.body)
            if (clean.length > 60) return trimResult("Sumber: " + url + "\n\n" + clean, 6500)
        }
        val local = runCatching { WebTools.readPage(url, 6000) }.getOrNull()
        if (!local.isNullOrBlank()) return trimResult("Sumber: " + url + "\n\n" + local, 6500)
        val why = if (jina.code !in 200..299) "HTTP " + jina.code else "konten kosong"
        return "Gagal membaca halaman (" + why + "). Periksa URL atau coba lagi nanti."
    }

    private fun cleanReaderText(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("Title:")) {
            val marker = s.indexOf("Markdown Content:")
            if (marker >= 0) s = s.substring(marker + "Markdown Content:".length).trim()
        }
        return s.replace(Regex("\n{3,}"), "\n\n")
    }

    // ---------- Social crawler (endpoint eksternal opsional) ----------

    private fun socialVideo(args: JSONObject, ctx: ToolContext): String {
        val endpoint = ctx.socialEndpoint.trim()
        if (endpoint.isBlank()) {
            return "Crawler video sosial belum diatur di aplikasi. Sampaikan ke pengguna dengan singkat: buka Pengaturan > Kemampuan AI > Endpoint video sosial, lalu isi URL server crawler (yt-dlp/Apify/Remote MCP). Tanpa endpoint itu metadata/transkrip YouTube atau TikTok tidak bisa diambil; sebagai gantinya minta pengguna menempelkan transkrip atau gunakan read_webpage bila memungkinkan."
        }
        val url = args.optString("url").trim()
        if (url.isBlank()) return "Parameter url wajib diisi."
        var platform = args.optString("platform").trim().lowercase()
        if (platform.isBlank() || platform == "auto") {
            platform = when {
                url.contains("tiktok", true) -> "tiktok"
                url.contains("youtu", true) -> "youtube"
                else -> "umum"
            }
        }
        val headers = mutableMapOf("Accept" to "application/json, text/plain")
        if (ctx.socialToken.isNotBlank()) {
            headers["Authorization"] = "Bearer " + ctx.socialToken
            headers["X-API-Key"] = ctx.socialToken
        }
        ctx.onStatus("Mengambil data video " + platform + "…")
        val res: HttpResult = if (endpoint.contains("{url}") || endpoint.contains("{platform}") || endpoint.contains("{token}")) {
            val u = endpoint
                .replace("{url}", URLEncoder.encode(url, "UTF-8"))
                .replace("{platform}", URLEncoder.encode(platform, "UTF-8"))
                .replace("{token}", URLEncoder.encode(ctx.socialToken, "UTF-8"))
            request(u, headers = headers, connectTimeout = 15000, readTimeout = 60000)
        } else {
            val payload = JSONObject().put("url", url).put("platform", platform).toString()
            request(
                endpoint, method = "POST", body = payload,
                headers = headers + ("Content-Type" to "application/json"),
                connectTimeout = 15000, readTimeout = 60000
            )
        }
        if (res.code !in 200..299) {
            return "Crawler sosial error (HTTP " + res.code + "): " + res.body.take(200).replace("\n", " ")
        }
        return trimResult(compactSocial(res.body), 6500)
    }

    private fun compactSocial(body: String): String {
        val o = runCatching { JSONObject(body) }.getOrNull() ?: return body
        val sb = StringBuilder()
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        for (k in o.keys()) {
            val v = o.opt(k) ?: continue
            when (v) {
                is String -> if (v.isNotBlank()) sb.append(k).append(": ").append(v.take(2200)).append("\n")
                is Number, is Boolean -> sb.append(k).append(": ").append(v.toString()).append("\n")
                is JSONArray -> {
                    val parts = mutableListOf<String>()
                    for (i in 0 until minOf(v.length(), 60)) {
                        val e = v.opt(i)
                        val item = when (e) {
                            is String -> e
                            is JSONObject -> e.optString("text").ifBlank { e.optString("content") }
                                .ifBlank { e.optString("caption") }.ifBlank { e.optString("title") }
                                .ifBlank { e.optString("name") }.ifBlank { e.toString() }
                            else -> e?.toString() ?: ""
                        }
                        if (item.isNotBlank()) parts.add(item)
                    }
                    if (parts.isNotEmpty()) sb.append(k).append(":\n").append(parts.joinToString("\n")).append("\n")
                }
                is JSONObject -> sb.append(k).append(": ").append(v.toString().take(1800)).append("\n")
            }
        }
        if (sb.isEmpty()) return body
        // Pastikan field yang tersedia tetap ringkas; waktu tidak dipakai sebagai isi utama.
        if (sb.contains("timestamp")) { /* biarkan, hanya field dari endpoint */ }
        return sb.toString().trim()
    }

    // ---------- Memori ----------

    private fun updateCore(args: JSONObject, ctx: ToolContext): String {
        val key = args.optString("key").trim()
        val content = args.optString("content").trim()
        if (key.isBlank()) return "Parameter key wajib diisi."
        if (content.isBlank()) return "Parameter content wajib diisi. Untuk menghapus entri, gunakan menu Memori di Pengaturan."
        val ok = ctx.memory.upsertCore(key, content)
        if (!ok) return "Gagal menyimpan memori inti."
        val total = ctx.memory.coreAll().sumOf { it.key.length + it.content.length + 4 }
        return "Memori inti '" + key + "' disimpan. Total memori inti ~" + total + "/1000 karakter." +
            (if (total > 1000) " PERINGATAN: melebihi 1000 karakter; ringkas atau hapus entri lain lewat update_core_memory agar semuanya masuk system prompt." else "")
    }

    private fun saveNote(args: JSONObject, ctx: ToolContext): String {
        val title = args.optString("title").trim().ifBlank { "Catatan tanpa judul" }
        val content = args.optString("content").trim()
        if (content.isBlank()) return "Parameter content wajib diisi."
        val tags = args.optString("tags").trim()
        val id = ctx.memory.saveNote(ctx.sessionId, title, content, tags)
        if (id <= 0) return "Gagal menyimpan catatan."
        return "Catatan #" + id + " disimpan: " + title +
            (if (tags.isNotBlank()) " [" + tags + "]" else "") + "."
    }

    private fun searchNotes(args: JSONObject, ctx: ToolContext): String {
        val query = args.optString("query").trim()
        if (query.isBlank()) return "Parameter query wajib diisi."
        val notes = ctx.memory.searchNotes(query, 8)
        if (notes.isEmpty()) return "Tidak ada catatan yang cocok dengan '" + query + "'."
        return "Ditemukan " + notes.size + " catatan untuk '" + query + "':\n\n" +
            notes.joinToString("\n\n---\n\n") { fmtNote(it) }
    }

    private fun listRecent(args: JSONObject, ctx: ToolContext): String {
        val limit = args.optInt("limit", 8).coerceIn(1, 20)
        val notes = ctx.memory.recentNotes(limit)
        if (notes.isEmpty()) return "Belum ada catatan tersimpan."
        return "Catatan terbaru (" + notes.size + " dari total " + ctx.memory.noteCount() + "):\n\n" +
            notes.joinToString("\n\n---\n\n") { fmtNote(it) }
    }

    private fun deleteNote(args: JSONObject, ctx: ToolContext): String {
        val raw = args.opt("id")?.toString()?.trim() ?: ""
        val id = raw.toLongOrNull() ?: raw.removePrefix("#").toLongOrNull()
            ?: return "Parameter id harus berupa angka."
        return if (ctx.memory.deleteNote(id)) "Catatan #" + id + " dihapus."
        else "Catatan #" + id + " tidak ditemukan."
    }

    private fun fmtNote(n: MemoryNote): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder()
        sb.append("#").append(n.id).append(" ").append(n.title)
        if (n.tags.isNotBlank()) sb.append(" [").append(n.tags).append("]")
        sb.append(" (").append(df.format(Date(n.updatedAt))).append(")\n")
        sb.append(n.content.take(1400))
        if (n.content.length > 1400) sb.append("…")
        return sb.toString()
    }

    // ---------- helper JSON ----------

    private fun fn(name: String, desc: String, properties: JSONObject, required: List<String> = emptyList()): JSONObject {
        val params = JSONObject().put("type", "object").put("properties", properties)
        if (required.isNotEmpty()) {
            val req = JSONArray()
            for (r in required) req.put(r)
            params.put("required", req)
        }
        return JSONObject().put("type", "function").put(
            "function",
            JSONObject().put("name", name).put("description", desc).put("parameters", params)
        )
    }

    private fun str(desc: String): JSONObject = JSONObject().put("type", "string").put("description", desc)
    private fun bool(desc: String): JSONObject = JSONObject().put("type", "boolean").put("description", desc)
    private fun int(desc: String): JSONObject = JSONObject().put("type", "integer").put("description", desc)
    private fun obj(vararg pairs: Pair<String, Any>): JSONObject {
        val o = JSONObject()
        for ((k, v) in pairs) o.put(k, v)
        return o
    }

    // ---------- helper jaringan ----------

    private class HttpResult(val code: Int, val body: String)

    private fun request(
        url: String,
        method: String = "GET",
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
        connectTimeout: Int = 15000,
        readTimeout: Int = 25000,
        maxBytes: Int = 512 * 1024
    ): HttpResult {
        var c: HttpURLConnection? = null
        try {
            c = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                this.connectTimeout = connectTimeout
                this.readTimeout = readTimeout
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                for ((k, v) in headers) setRequestProperty(k, v)
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            if (body != null) c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val bytes = stream?.use { readUpTo(it, maxBytes) } ?: ByteArray(0)
            return HttpResult(code, String(bytes, Charsets.UTF_8))
        } catch (e: Exception) {
            return HttpResult(-1, e.message ?: "jaringan bermasalah")
        } finally {
            runCatching { c?.disconnect() }
        }
    }

    private fun readUpTo(input: java.io.InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (total < max) {
            val n = input.read(buf, 0, minOf(buf.size, max - total))
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun encPath(s: String): String = s.split("/").joinToString("/") { enc(it) }

    private fun trimResult(s: String, max: Int): String {
        val t = s.trim()
        return if (t.length <= max) t else t.take(max) + "\n…(dipotong agar hemat token; total " + t.length + " karakter)"
    }
}
