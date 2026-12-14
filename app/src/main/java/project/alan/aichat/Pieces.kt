package project.alan.aichat

/** Jenis potongan di dalam jawaban asisten. */
enum class PieceKind { TEXT, CODE, BLOB, HTML, WIDGET }

data class Piece(
    val kind: PieceKind,
    val title: String,
    val lang: String,
    val body: String,
    val closed: Boolean,
    val index: Int
) {
    val isArtifact: Boolean
        get() = kind == PieceKind.BLOB || kind == PieceKind.HTML || kind == PieceKind.WIDGET

    fun fileName(): String = when (kind) {
        PieceKind.HTML -> safeFileName(title.ifBlank { "canvas" }, "html")
        PieceKind.WIDGET -> safeFileName(title.ifBlank { "widget" }, "dil")
        PieceKind.BLOB -> safeFileName(title.ifBlank { "catatan" }, langExtension(lang))
        else -> safeFileName(title.ifBlank { "catatan" }, langExtension(lang))
    }
}

fun langExtension(lang: String): String = when (lang.lowercase()) {
    "kotlin", "kt" -> "kt"
    "javascript", "js" -> "js"
    "typescript", "ts" -> "ts"
    "python", "py" -> "py"
    "json" -> "json"
    "sql" -> "sql"
    "html" -> "html"
    "css" -> "css"
    "xml" -> "xml"
    "java" -> "java"
    "bash", "sh", "shell" -> "sh"
    "yaml", "yml" -> "yml"
    "markdown", "md" -> "md"
    else -> "txt"
}

private val langRe = Regex("lang\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s]+))")
private val titleRe = Regex("title\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s]+))")

/** Ubah nama dari AI jadi nama file yang aman. */
fun safeFileName(raw: String, ext: String): String {
    var base = raw.trim().substringAfterLast('/').substringAfterLast('\\')
    val dot = base.lastIndexOf('.')
    if (dot > 0 && BaseNameHasNoSpace(base, dot)) base = base.substring(0, dot)
    base = base.filter { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_' || it == '.' }
        .replace(Regex("\\s+"), "-")
        .trim('-', '.', '_')
    if (base.length > 60) base = base.take(60).trim('-', '.', '_')
    if (base.isBlank()) base = "berkas"
    return base + "." + ext
}

private fun BaseNameHasNoSpace(s: String, dot: Int): Boolean = s.substring(dot + 1).length <= 5

/**
 * Pecah markdown jadi potongan. Fence yang belum ditutup ditandai closed=false
 * supaya UI bisa menampilkan animasi "sedang menulis".
 */
fun splitPieces(markdown: String): List<Piece> {
    if (!markdown.contains("\u0060\u0060\u0060")) {
        return if (markdown.isBlank()) emptyList()
        else listOf(Piece(PieceKind.TEXT, "", "", markdown, true, 0))
    }
    val out = mutableListOf<Piece>()
    val textBuf = StringBuilder()
    var idx = 0

    fun flushText() {
        val t = textBuf.toString()
        if (t.isNotBlank()) out.add(Piece(PieceKind.TEXT, "", "", t.trimEnd(), true, idx++))
        textBuf.setLength(0)
    }

    val lines = markdown.split("\n")
    var i = 0
    var inFence = false
    var kind = PieceKind.CODE
    var title = ""
    var lang = ""
    val body = StringBuilder()

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        if (!inFence) {
            if (trimmed.startsWith("\u0060\u0060\u0060")) {
                flushText()
                val info = trimmed.substring(3).trim()
                val m = titleRe.find(info)
                title = m?.let { it.groupValues[2].ifBlank { it.groupValues[3] }.ifBlank { it.groupValues[4] } } ?: ""
                val lm = langRe.find(info)
                val langAttr = lm?.let { it.groupValues[2].ifBlank { it.groupValues[3] }.ifBlank { it.groupValues[4] } } ?: ""
                val rest = info.replace(titleRe, " ").replace(langRe, " ").trim()
                    .split(Regex("\\s+")).filter { it.isNotEmpty() }
                val first = rest.firstOrNull() ?: ""
                val extra = rest.getOrNull(1) ?: ""
                when (first.lowercase()) {
                    "blob" -> { kind = PieceKind.BLOB; lang = langAttr.ifBlank { extra } }
                    "html" -> { kind = PieceKind.HTML; lang = "html" }
                    "widget" -> { kind = PieceKind.WIDGET; lang = "dil" }
                    else -> { kind = PieceKind.CODE; lang = langAttr.ifBlank { first } }
                }
                body.setLength(0)
                inFence = true
            } else {
                textBuf.append(line).append('\n')
            }
            i++
            continue
        }
        if (trimmed.startsWith("\u0060\u0060\u0060")) {
            out.add(Piece(kind, title, lang, body.toString().trimEnd('\n'), true, idx++))
            inFence = false
            i++
            continue
        }
        body.append(line).append('\n')
        i++
    }
    if (inFence) {
        out.add(Piece(kind, title, lang, body.toString().trimEnd('\n'), false, idx))
    } else {
        flushText()
    }
    return out
}


// Don't flash a code card while the opening fence is arriving one character at a time.
internal fun displayPieces(content: String, streaming: Boolean): List<Piece> {
    if (!streaming) return splitPieces(content)
    val tail = content.substringAfterLast('\n').trimStart()
    val pendingHeader = tail.isNotEmpty() && ("```".startsWith(tail) || tail.startsWith("```"))
    val pieces = splitPieces(content)
    val last = pieces.lastOrNull() ?: return pieces
    if (!last.closed && last.kind == PieceKind.WIDGET) {
        // Keep DIL out of the composition until complete, even for a split closing fence.
        return pieces.dropLast(1) + last.copy(body = "", title = "")
    }
    if (pendingHeader && (last.kind == PieceKind.TEXT || (!last.closed && last.body.isEmpty()))) {
        return splitPieces(content.substringBeforeLast('\n', "").trimEnd())
    }
    return pieces
}