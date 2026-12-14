package project.alan.aichat

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.sp

private val emojiShortcodes: Map<String, String> = mapOf(
    "smile" to "😄", "grin" to "😁", "joy" to "😂", "wink" to "😉",
    "heart" to "❤️", "hearts" to "💕", "broken_heart" to "💔",
    "thumbsup" to "👍", "+1" to "👍", "thumbsdown" to "👎",
    "fire" to "🔥", "rocket" to "🚀", "tada" to "🎉", "sparkles" to "✨",
    "eyes" to "👀", "ok_hand" to "👌", "clap" to "👏", "pray" to "🙏",
    "wave" to "👋", "thinking" to "🤔", "sob" to "😭", "cry" to "😢",
    "warning" to "⚠️", "check" to "✅", "x" to "❌", "star" to "⭐",
    "100" to "💯", "sunglasses" to "😎", "coffee" to "☕", "pizza" to "🍕",
    "bulb" to "💡", "zap" to "⚡", "muscle" to "💪", "ok" to "🆗",
    "point_right" to "👉", "point_left" to "👈", "raised_hands" to "🙌",
    "question" to "❓", "exclamation" to "❗", "dart" to "🎯", "gem" to "💎"
)

fun mdInline(line: String, codeBg: Color, ink: Color, linkColor: Color = ink, refs: Map<String, String> = emptyMap()): AnnotatedString =
    buildAnnotatedString { mi(line, codeBg, ink, linkColor, refs) }

private fun AnnotatedString.Builder.addLink(url: String, color: Color, body: AnnotatedString.Builder.() -> Unit) {
    withLink(
        LinkAnnotation.Url(
            url,
            TextLinkStyles(style = SpanStyle(color = color, textDecoration = TextDecoration.Underline))
        )
    ) { body() }
}

private fun htmlStyle(tag: String): SpanStyle? = when (tag) {
    "b", "strong" -> SpanStyle(fontWeight = FontWeight.Bold)
    "i", "em" -> SpanStyle(fontStyle = FontStyle.Italic)
    "u" -> SpanStyle(textDecoration = TextDecoration.Underline)
    "s", "del", "strike" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
    "mark" -> SpanStyle(background = Color(0x33FFC400))
    "sub" -> SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 11.sp)
    "sup" -> SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 11.sp)
    "code" -> SpanStyle(fontFamily = FontFamily.Monospace)
    else -> null
}

private fun AnnotatedString.Builder.kbd(text: String, codeBg: Color, ink: Color) {
    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, color = ink, fontSize = 12.sp))
    append(" " + text + " ")
    pop()
}

private fun AnnotatedString.Builder.mi(text: String, codeBg: Color, ink: Color, linkColor: Color, refs: Map<String, String>) {
    var i = 0
    val n = text.length
    while (i < n) {
        val ch = text[i]

        if (ch == '\n') {
            append('\n')
            i++
            continue
        }

        // Escape karakter: \* \_ \| \$ dan lainnya
        if (ch == '\\' && i + 1 < n) {
            val nx = text[i + 1]
            if (!nx.isLetterOrDigit()) {
                append(nx)
                i += 2
                continue
            }
        }

        // Inline code / fenced inline code `x` atau ``x``
        if (ch == '`') {
            var ticks = 1
            while (i + ticks < n && text[i + ticks] == '`') ticks++
            val fence = "`".repeat(ticks)
            val end = text.indexOf(fence, i + ticks)
            if (end > i) {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, fontSize = 13.5.sp, color = ink))
                append(text.substring(i + ticks, end).trim())
                pop()
                i = end + ticks
                continue
            }
        }

        // Gambar ![alt](url)
        if (ch == '!' && i + 1 < n && text[i + 1] == '[') {
            val close = text.indexOf(']', i + 2)
            if (close > i && close + 1 < n && text[close + 1] == '(') {
                val urlEnd = text.indexOf(')', close + 2)
                if (urlEnd > close) {
                    val alt = text.substring(i + 2, close).ifBlank { "gambar" }
                    val raw = text.substring(close + 2, urlEnd).trim()
                    val url = raw.substringBefore(' ').trim('<', '>', '"')
                    pushStyle(SpanStyle(color = linkColor))
                    append("🖼 ")
                    if (url.startsWith("http")) addLink(url, linkColor) { append(alt) } else append(alt)
                    pop()
                    i = urlEnd + 1
                    continue
                }
            }
        }

        if (ch == '[') {
            // Keyboard key [[Ctrl]]
            if (i + 2 < n && text[i + 1] == '[') {
                val end = text.indexOf("]]", i + 2)
                if (end > i + 2) {
                    kbd(text.substring(i + 2, end), codeBg, ink)
                    i = end + 2
                    continue
                }
            }
            val close = text.indexOf(']', i + 1)
            if (close > i) {
                val label = text.substring(i + 1, close)
                // Footnote reference [^1]
                if (label.startsWith("^") && label.length > 1) {
                    pushStyle(SpanStyle(fontSize = 10.sp, baselineShift = BaselineShift.Superscript, color = linkColor, fontWeight = FontWeight.SemiBold))
                    append(label.removePrefix("^"))
                    pop()
                    i = close + 1
                    continue
                }
                // Link [label](url) / [label](url "title")
                if (close + 1 < n && text[close + 1] == '(') {
                    val urlEnd = text.indexOf(')', close + 2)
                    if (urlEnd > close) {
                        val raw = text.substring(close + 2, urlEnd).trim()
                        var url = if (raw.startsWith("<")) raw.substringAfter('<').substringBefore('>') else raw.substringBefore(' ').trim('"')
                        if (url.isNotBlank() && label.isNotBlank()) {
                            if (url.startsWith("www.")) url = "https://" + url
                            if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:") || url.startsWith("#")) {
                                if (url.startsWith("#")) {
                                    pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                                    mi(label, codeBg, ink, linkColor, refs)
                                    pop()
                                } else {
                                    addLink(url, linkColor) { mi(label, codeBg, ink, linkColor, refs) }
                                }
                            } else {
                                pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                                mi(label, codeBg, ink, linkColor, refs)
                                pop()
                            }
                            i = urlEnd + 1
                            continue
                        }
                    }
                }
                // Reference link [label][id] / [label][]
                if (close + 1 < n && text[close + 1] == '[') {
                    val end2 = text.indexOf(']', close + 2)
                    if (end2 > close) {
                        val id = text.substring(close + 2, end2).ifBlank { label }.lowercase()
                        val url = refs[id] ?: refs[label.lowercase()]
                        if (url != null) {
                            addLink(url, linkColor) { mi(label, codeBg, ink, linkColor, refs) }
                            i = end2 + 1
                            continue
                        }
                    }
                }
            }
        }

        if (ch == '<') {
            // Autolink <https://...> / <mailto:...>
            if (text.startsWith("<http://", i, true) || text.startsWith("<https://", i, true) || text.startsWith("<mailto:", i, true)) {
                val end = text.indexOf('>', i + 1)
                if (end > i + 1) {
                    val url = text.substring(i + 1, end)
                    addLink(url, linkColor) { append(url.removePrefix("mailto:")) }
                    i = end + 1
                    continue
                }
            }
            // Keyboard key <kbd>Ctrl</kbd>
            if (text.startsWith("<kbd>", i, true)) {
                val end = text.indexOf("</kbd>", i, true)
                if (end > i) {
                    kbd(text.substring(i + 5, end), codeBg, ink)
                    i = end + 6
                    continue
                }
            }
            // Line break <br>
            if (text.startsWith("<br", i, true)) {
                val end = text.indexOf('>', i + 1)
                if (end in (i + 3)..(i + 6)) {
                    append('\n')
                    i = end + 1
                    continue
                }
            }
            // HTML comment
            if (text.startsWith("<!--", i)) {
                val end = text.indexOf("-->", i + 4)
                if (end > i) {
                    i = end + 3
                    continue
                }
            }
            // Tag HTML sederhana berpasangan
            val gt = text.indexOf('>', i + 1)
            if (gt > i) {
                val tag = text.substring(i + 1, gt).trim().lowercase().substringBefore(' ')
                val st = htmlStyle(tag)
                if (st != null) {
                    val closeTag = text.indexOf("</" + tag + ">", gt + 1, ignoreCase = true)
                    if (closeTag > gt) {
                        pushStyle(st)
                        mi(text.substring(gt + 1, closeTag), codeBg, ink, linkColor, refs)
                        pop()
                        i = closeTag + tag.length + 3
                        continue
                    }
                }
            }
        }

        // Bold italic ***x***
        if (ch == '*' && i + 2 < n && text.startsWith("***", i)) {
            val end = text.indexOf("***", i + 3)
            if (end > i + 3) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                mi(text.substring(i + 3, end), codeBg, ink, linkColor, refs)
                pop()
                i = end + 3
                continue
            }
        }

        // Bold **x**
        if (ch == '*' && i + 1 < n && text[i + 1] == '*') {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                mi(text.substring(i + 2, end), codeBg, ink, linkColor, refs)
                pop()
                i = end + 2
                continue
            }
        }

        // Bold __x__
        if (ch == '_' && i + 1 < n && text[i + 1] == '_' && (i == 0 || !text[i - 1].isLetterOrDigit())) {
            val end = text.indexOf("__", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                mi(text.substring(i + 2, end), codeBg, ink, linkColor, refs)
                pop()
                i = end + 2
                continue
            }
        }

        // Italic *x* / _x_
        if ((ch == '*' || ch == '_') && i + 1 < n && text[i + 1] != ch && !text[i + 1].isWhitespace() && (ch != '_' || i == 0 || !text[i - 1].isLetterOrDigit())) {
            val end = text.indexOf(ch, i + 1)
            if (end > i + 1 && !text[end - 1].isWhitespace() && (end + 1 >= n || !text[end + 1].isLetterOrDigit())) {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                mi(text.substring(i + 1, end), codeBg, ink, linkColor, refs)
                pop()
                i = end + 1
                continue
            }
        }

        // Strikethrough ~~x~~
        if (ch == '~' && i + 1 < n && text[i + 1] == '~' && !(i + 2 < n && text[i + 2] == '~')) {
            val end = text.indexOf("~~", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                mi(text.substring(i + 2, end), codeBg, ink, linkColor, refs)
                pop()
                i = end + 2
                continue
            }
        }

        // Subscript ~x~
        if (ch == '~' && i + 1 < n && text[i + 1] != '~' && !text[i + 1].isWhitespace()) {
            val end = text.indexOf('~', i + 1)
            if (end > i + 1 && end - i <= 40) {
                pushStyle(SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 11.sp))
                append(text.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }

        // Superscript ^x^
        if (ch == '^' && i + 1 < n && !text[i + 1].isWhitespace()) {
            val end = text.indexOf('^', i + 1)
            if (end > i + 1 && end - i <= 40) {
                pushStyle(SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 11.sp))
                append(text.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }

        // Highlight ==x==
        if (ch == '=' && i + 1 < n && text[i + 1] == '=' && i + 2 < n && !text[i + 2].isWhitespace()) {
            val end = text.indexOf("==", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(background = Color(0x33FFC400), color = ink))
                mi(text.substring(i + 2, end), codeBg, ink, linkColor, refs)
                pop()
                i = end + 2
                continue
            }
        }

        // Spoiler ||x||
        if (ch == '|' && i + 1 < n && text[i + 1] == '|') {
            val end = text.indexOf("||", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(background = ink.copy(alpha = 0.14f), color = ink.copy(alpha = 0.85f)))
                mi(text.substring(i + 2, end), codeBg, ink, linkColor, refs)
                pop()
                i = end + 2
                continue
            }
        }

        // Spoiler >!x!<
        if (ch == '>' && i + 1 < n && text[i + 1] == '!') {
            val end = text.indexOf("!<", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(background = ink.copy(alpha = 0.14f), color = ink.copy(alpha = 0.85f)))
                mi(text.substring(i + 2, end), codeBg, ink, linkColor, refs)
                pop()
                i = end + 2
                continue
            }
        }

        // Inline math $x$
        if (ch == '$' && i + 1 < n && !text[i + 1].isWhitespace()) {
            val end = text.indexOf('$', i + 1)
            if (end > i + 1 && end - i <= 120) {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontStyle = FontStyle.Italic, background = codeBg, color = ink, fontSize = 13.5.sp))
                append(text.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }

        // Emoji shortcode :nama:
        if (ch == ':' && i + 2 < n) {
            val end = text.indexOf(':', i + 1)
            if (end > i + 1 && end - i <= 32) {
                val key = text.substring(i + 1, end)
                if (key.all { it.isLetterOrDigit() || it == '_' || it == '+' || it == '-' }) {
                    val em = emojiShortcodes[key.lowercase()]
                    if (em != null) {
                        append(em)
                        i = end + 1
                        continue
                    }
                }
            }
        }

        // Entitas HTML dasar
        if (ch == '&') {
            val semi = text.indexOf(';', i + 1)
            if (semi in (i + 2)..(i + 7)) {
                val ent = text.substring(i + 1, semi)
                val rep = when (ent) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos", "#39" -> "'"
                    "nbsp" -> " "
                    else -> null
                }
                if (rep != null) {
                    append(rep)
                    i = semi + 1
                    continue
                }
            }
        }

        append(ch)
        i++
    }
}