package project.alan.aichat

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Pencarian web sederhana tanpa API key: DuckDuckGo HTML, lalu ambil isi
 * beberapa halaman teratas dan ubah jadi teks polos.
 */
object WebTools {

    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    data class Hit(val title: String, val url: String, val snippet: String)

    fun search(query: String, max: Int = 5): List<Hit> {
        val html = get("https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(query, "UTF-8"), 12000)
            ?: get("https://lite.duckduckgo.com/lite/?q=" + URLEncoder.encode(query, "UTF-8"), 12000)
            ?: return emptyList()
        val out = mutableListOf<Hit>()
        val linkRe = Regex("<a[^>]+class=\"[^\"]*result__a[^\"]*\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
        val liteRe = Regex("<a[^>]+href=\"(https?://[^\"]+)\"[^>]*class=\"[^\"]*result-link[^\"]*\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
        val matches = linkRe.findAll(html).toList().ifEmpty { liteRe.findAll(html).toList() }
        for (m in matches) {
            val raw = m.groupValues[1]
            val url = decodeDdg(raw)
            if (url.isBlank() || !url.startsWith("http")) continue
            val title = plain(m.groupValues[2])
            if (title.isBlank()) continue
            out.add(Hit(title, url, ""))
            if (out.size >= max) break
        }
        // sisipkan cuplikan dari blok teks hasil
        val snipRe = Regex("<a[^>]+class=\"[^\"]*result__snippet[^\"]*\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
        val snips = snipRe.findAll(html).map { plain(it.groupValues[1]) }.toList()
        return out.mapIndexed { i, h -> h.copy(snippet = snips.getOrElse(i) { "" }) }
    }

    fun readPage(url: String, limit: Int = 2600): String? {
        val raw = get(url, 14000) ?: return null
        var s = raw
        s = s.replace(Regex("(?is)<script.*?</script>"), " ")
        s = s.replace(Regex("(?is)<style.*?</style>"), " ")
        s = s.replace(Regex("(?is)<noscript.*?</noscript>"), " ")
        s = s.replace(Regex("(?is)<head.*?</head>"), " ")
        s = s.replace(Regex("(?is)<nav.*?</nav>"), " ")
        s = s.replace(Regex("(?is)<footer.*?</footer>"), " ")
        s = s.replace(Regex("(?s)<[^>]+>"), " ")
        s = plain(s)
        return s.take(limit).ifBlank { null }
    }

    /** Hasil siap tempel ke prompt. */
    fun context(query: String): String {
        val hits = search(query, 5)
        if (hits.isEmpty()) return "Hasil pencarian web untuk \"" + query + "\" kosong atau gagal dimuat."
        val sb = StringBuilder()
        sb.append("Hasil pencarian web untuk \"").append(query).append("\":\n")
        for ((i, h) in hits.withIndex()) {
            sb.append(i + 1).append(". ").append(h.title).append("\n   ").append(h.url).append("\n")
            if (h.snippet.isNotBlank()) sb.append("   ").append(h.snippet.take(300)).append("\n")
            val body = runCatching { readPage(h.url, 1400) }.getOrNull()
            if (!body.isNullOrBlank()) sb.append("   Isi: ").append(body).append("\n")
        }
        return sb.toString().take(7000)
    }

    private fun decodeDdg(raw: String): String {
        var url = raw
        val i = url.indexOf("uddg=")
        if (i >= 0) {
            url = url.substring(i + 5).substringBefore("&")
            url = runCatching { URLDecoder.decode(url, "UTF-8") }.getOrDefault(url)
        }
        if (url.startsWith("//")) url = "https:" + url
        return url
    }

    private fun plain(s: String): String {
        var t = s
        t = t.replace(Regex("(?s)<[^>]+>"), " ")
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
            .replace("&#x27;", "'").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
            .replace(Regex("&#x?[0-9a-fA-F]+;"), " ")
        t = t.replace(Regex("[ \\t\\u00a0]+"), " ")
        t = t.replace(Regex("\\n\\s*\\n\\s*\\n+"), "\n\n")
        return t.trim()
    }

    private fun get(url: String, timeoutMs: Int, maxBytes: Int = 256 * 1024): String? {
        var c: HttpURLConnection? = null
        return try {
            c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("Accept-Language", "id,en;q=0.8")
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream ?: return null
            // Batasi pembacaan supaya halaman raksasa tidak menghabiskan memori.
            val bytes = stream.use { readUpTo(it, maxBytes) }
            val text = String(bytes, Charsets.UTF_8)
            if (text.contains("charset=iso-8859-1", true) || text.contains("charset=windows-1252", true))
                String(bytes, Charsets.ISO_8859_1) else text
        } catch (e: Exception) {
            null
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
}
