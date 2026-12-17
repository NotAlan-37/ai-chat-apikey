package project.alan.aichat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed class Blk {
    data class Heading(val level: Int, val text: String) : Blk()
    data class Paragraph(val text: String) : Blk()
    data class Bullet(val depth: Int, val checked: Boolean?, val text: String) : Blk()
    data class Numbered(val depth: Int, val marker: String, val text: String) : Blk()
    data class Quote(val depth: Int, val text: String) : Blk()
    data class Table(val header: List<String>, val aligns: List<Int>, val rows: List<List<String>>) : Blk()
    data class Details(val summary: String, val body: String) : Blk()
    data class MathBlock(val text: String) : Blk()
    data class Code(val text: String, val lang: String) : Blk()
    data class FootnoteDef(val id: String, val text: String) : Blk()
    object Rule : Blk()
    object Gap : Blk()
}

private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val hrRe = Regex("^([-*_])\\1{2,}$")
private val bulletRe = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val numRe = Regex("^(\\s*)(\\d{1,3})[.)]\\s+(.*)$")
private val taskRe = Regex("^\\[([ xX])\\]\\s+(.*)$")
private val refDefRe = Regex("^\\[([^\\]^][^\\]]*)\\]:\\s*(\\S+)(?:\\s+\"([^\"]*)\")?\\s*$")
private val footDefRe = Regex("^\\[\\^([^\\]]+)\\]:\\s*(.*)$")
private val tableSepRe = Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?$")
private val summaryRe = Regex("<summary>(.*?)</summary>", RegexOption.IGNORE_CASE)

private fun splitRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|")) s = s.dropLast(1)
    val cells = mutableListOf<String>()
    val sb = StringBuilder()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\\' && i + 1 < s.length && s[i + 1] == '|') {
            sb.append('|')
            i += 2
            continue
        }
        if (c == '|') {
            cells.add(sb.toString().trim())
            sb.clear()
            i++
            continue
        }
        sb.append(c)
        i++
    }
    cells.add(sb.toString().trim())
    return cells
}

private fun isBlockStart(line: String): Boolean {
    val t = line.trim()
    if (t.isEmpty()) return true
    if (headingRe.matches(t)) return true
    if (hrRe.matches(t)) return true
    if (t.startsWith(">")) return true
    if (t.startsWith("<details", ignoreCase = true)) return true
    if (t.startsWith("```")) return true
    if (t.startsWith("$$")) return true
    if (t.startsWith("<!--")) return true
    if (footDefRe.matches(t)) return true
    if (bulletRe.matches(line.trimEnd())) return true
    if (numRe.matches(line.trimEnd())) return true
    if (t.startsWith("|")) return true
    return false
}

private val frontMatterLineRe = Regex("^[A-Za-z0-9_-]+\\s*:.*$")

fun parseMd(segment: String, refs: MutableMap<String, String>): List<Blk> {
    val raw = segment.replace("\r\n", "\n").replace('\r', '\n')
    val src = raw.split("\n").toMutableList()

    // Frontmatter hanya kalau isinya benar-benar baris metadata "kunci: nilai".
    var start = 0
    while (start < src.size && src[start].isBlank()) start++
    if (start < src.size && src[start].trim() == "---") {
        var end = -1
        for (k in start + 1 until src.size) {
            val t = src[k].trim()
            if (t == "---" || t == "...") { end = k; break }
        }
        if (end > start) {
            val meta = (start + 1 until end).map { src[it] }.filter { it.isNotBlank() }
            val isFrontMatter = meta.isNotEmpty() && meta.all { frontMatterLineRe.matches(it.trim()) }
            if (isFrontMatter) {
                for (k in start..end) src[k] = ""
            }
        }
    }

    // Reference definitions [id]: url "title"
    val lines = mutableListOf<String>()
    for (l in src) {
        val m = refDefRe.matchEntire(l.trim())
        if (m != null) {
            refs[m.groupValues[1].lowercase()] = m.groupValues[2]
        } else {
            lines.add(l)
        }
    }

    val out = mutableListOf<Blk>()
    var i = 0
    while (i < lines.size) {
        val rawLine = lines[i]
        val t = rawLine.trim()

        if (t.isEmpty()) {
            if (out.isNotEmpty() && out.last() != Blk.Gap) out.add(Blk.Gap)
            i++
            continue
        }

        // Komentar HTML
        if (t.startsWith("<!--")) {
            var j = i
            while (j < lines.size && !lines[j].contains("-->")) j++
            i = minOf(j + 1, lines.size)
            continue
        }

        val hm = headingRe.matchEntire(t)
        if (hm != null) {
            out.add(Blk.Heading(hm.groupValues[1].length, hm.groupValues[2].trim()))
            i++
            continue
        }

        if (hrRe.matches(t)) {
            out.add(Blk.Rule)
            i++
            continue
        }

        // Tabel
        if (i + 1 < lines.size && t.contains("|") && tableSepRe.matches(lines[i + 1].trim())) {
            val header = splitRow(t)
            val aligns = splitRow(lines[i + 1].trim()).map { c ->
                val l = c.startsWith(":")
                val r = c.endsWith(":") && c.length > 1
                if (l && r) 1 else if (r) 2 else 0
            }
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rl = lines[i].trim()
                if (rl.isEmpty() || !rl.contains("|")) break
                rows.add(splitRow(rl))
                i++
            }
            out.add(Blk.Table(header, aligns, rows))
            continue
        }

        // Fenced code block
        if (t.startsWith("```")) {
            val lang = t.removePrefix("```").trim().split(" ").firstOrNull() ?: ""
            val body = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                body.append(lines[i]).append('\n')
                i++
            }
            if (i < lines.size) i++
            out.add(Blk.Code(body.toString().trimEnd('\n'), lang))
            continue
        }

        // Collapsible details
        if (t.startsWith("<details", ignoreCase = true)) {
            val body = StringBuilder()
            var summary = "Detail"
            var j = i
            while (j < lines.size) {
                val l = lines[j]
                if (l.trim().startsWith("</details", ignoreCase = true)) break
                val sm = summaryRe.find(l)
                if (sm != null) summary = sm.groupValues[1].trim() else body.append(l).append('\n')
                j++
            }
            out.add(Blk.Details(summary, body.toString().trim()))
            i = minOf(j + 1, lines.size)
            continue
        }

        // Block math $$...$$
        if (t.startsWith("$$")) {
            val first = t.removePrefix("$$")
            if (first.endsWith("$$") && first.length >= 2) {
                out.add(Blk.MathBlock(first.dropLast(2).trim()))
                i++
                continue
            }
            val body = StringBuilder().append(first).append('\n')
            i++
            while (i < lines.size) {
                val l = lines[i]
                val idx = l.indexOf("$$")
                if (idx >= 0) {
                    body.append(l.substring(0, idx))
                    i++
                    break
                }
                body.append(l).append('\n')
                i++
            }
            out.add(Blk.MathBlock(body.toString().trim()))
            continue
        }

        // Definisi footnote [^id]: text
        val fm = footDefRe.matchEntire(t)
        if (fm != null) {
            out.add(Blk.FootnoteDef(fm.groupValues[1], fm.groupValues[2].trim()))
            i++
            continue
        }

        // Blockquote (termasuk nested > > dan multi-baris)
        if (t.startsWith(">")) {
            var j = i
            while (j < lines.size && lines[j].trim().startsWith(">")) {
                var l = lines[j].trim()
                var depth = 0
                while (l.startsWith(">")) {
                    depth++
                    l = l.removePrefix(">").trimStart()
                }
                if (l.isNotEmpty()) out.add(Blk.Quote(depth.coerceIn(1, 4), l))
                j++
            }
            i = j
            continue
        }

        // Daftar berbutir / bernomor / task
        val lineForList = rawLine.trimEnd()
        val bm = bulletRe.matchEntire(lineForList)
        val nm = if (bm == null) numRe.matchEntire(lineForList) else null
        if (bm != null || nm != null) {
            val g = (bm ?: nm)!!
            val indent = g.groupValues[1].length
            val depth = (indent / 2).coerceIn(0, 5)
            var body = if (bm != null) bm.groupValues[2] else nm!!.groupValues[3]
            var checked: Boolean? = null
            taskRe.matchEntire(body)?.let { tm ->
                checked = tm.groupValues[1] != " "
                body = tm.groupValues[2]
            }
            if (bm != null) {
                out.add(Blk.Bullet(depth, checked, body))
            } else {
                out.add(Blk.Numbered(depth, nm!!.groupValues[2], body))
            }
            i++
            continue
        }

        // Paragraf (baris digabung; hard break via dua spasi / backslash / <br>)
        var para = t
        i++
        while (i < lines.size) {
            val nt = lines[i].trim()
            if (nt.isEmpty() || isBlockStart(lines[i])) break
            val prevRaw = lines[i - 1]
            val prevTrim = prevRaw.trimEnd()
            val hard = prevRaw.endsWith("  ") || prevTrim.endsWith("\\") || prevTrim.endsWith("<br>") || prevTrim.endsWith("<br/>")
            if (prevTrim.endsWith("\\")) para = para.dropLast(1)
            para = if (hard) para + "\n" + nt else para + " " + nt
            i++
        }
        out.add(Blk.Paragraph(para))
    }

    while (out.isNotEmpty() && out.last() == Blk.Gap) out.removeAt(out.size - 1)
    return out
}

private fun alignOf(a: Int): TextAlign = when (a) {
    1 -> TextAlign.Center
    2 -> TextAlign.End
    else -> TextAlign.Start
}

@Composable
fun MdView(segment: String, fade: StreamFade? = null) {
    val p = ai()
    val refs = remember(segment) { mutableMapOf<String, String>() }
    val blocks = remember(segment) { parseMd(segment, refs) }
    val fadeOn = fade != null && fade.batches.isNotEmpty()
    val lastFadeIdx = if (fadeOn) blocks.indexOfLast {
        it is Blk.Paragraph || it is Blk.Heading || it is Blk.Bullet ||
            it is Blk.Numbered || it is Blk.Quote || it is Blk.FootnoteDef
    } else -1
    Column {
        for ((bi, b) in blocks.withIndex()) {
            val fl = if (bi == lastFadeIdx) fade else null
            val now = if (fl != null) fl.tick else 0L
            when (b) {
                is Blk.Gap -> Spacer(Modifier.height(7.dp))
                is Blk.Heading -> {
                    val size = when (b.level) {
                        1 -> 21.sp
                        2 -> 19.sp
                        3 -> 17.sp
                        4 -> 16.sp
                        5 -> 15.sp
                        else -> 14.5.sp
                    }
                    val lh = when (b.level) {
                        1 -> 28.sp
                        2 -> 25.sp
                        3 -> 23.sp
                        4 -> 22.sp
                        5 -> 21.sp
                        else -> 20.sp
                    }
                    Text(
                        fadedInline(mdInline(b.text, p.fill, p.ink, p.accent, refs), fl, now, if (b.level >= 5) p.ink2 else p.ink),
                        fontSize = size,
                        lineHeight = lh,
                        fontWeight = FontWeight.Bold,
                        fontFamily = AiFonts.display,
                        color = if (b.level >= 5) p.ink2 else p.ink,
                        modifier = Modifier.padding(top = if (b.level <= 2) 5.dp else 3.dp, bottom = 2.dp)
                    )
                }
                is Blk.Paragraph -> Box {
                    Text(
                        fadedInline(mdInline(b.text, p.fill, p.ink, p.accent, refs), fl, now, p.ink),
                        fontSize = 15.sp,
                        lineHeight = 24.3.sp,
                        color = p.ink,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
                is Blk.Bullet -> Row(
                    Modifier.fillMaxWidth().padding(start = (2 + b.depth * 16).dp, top = 1.dp, bottom = 1.dp)
                ) {
                    if (b.checked == null) {
                        Text("•", fontSize = 15.sp, lineHeight = 24.3.sp, color = p.muted)
                    } else {
                        Text(
                            if (b.checked == true) "☑" else "☐",
                            fontSize = 14.sp, lineHeight = 24.sp,
                            color = if (b.checked == true) p.accent else p.muted
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                    Box(Modifier.weight(1f)) {
                        Text(
                            fadedInline(mdInline(b.text, p.fill, p.ink, p.accent, refs), fl, now, p.ink),
                            fontSize = 15.sp, lineHeight = 24.3.sp, color = p.ink
                        )
                    }
                }
                is Blk.Numbered -> Row(
                    Modifier.fillMaxWidth().padding(start = (2 + b.depth * 16).dp, top = 1.dp, bottom = 1.dp)
                ) {
                    Text(
                        b.marker + ".", fontSize = 15.sp, lineHeight = 24.3.sp, color = p.muted,
                        modifier = Modifier.width((if (b.marker.length > 1) 26 else 22).dp)
                    )
                    Box(Modifier.weight(1f)) {
                        Text(
                            fadedInline(mdInline(b.text, p.fill, p.ink, p.accent, refs), fl, now, p.ink),
                            fontSize = 15.sp, lineHeight = 24.3.sp, color = p.ink
                        )
                    }
                }
                is Blk.Quote -> Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                        .padding(start = ((b.depth - 1) * 14).dp, top = 2.dp, bottom = 2.dp)
                ) {
                    Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(p.accent.copy(alpha = 0.45f)))
                    Spacer(Modifier.width(11.dp))
                    Box(Modifier.weight(1f)) {
                        Text(
                            fadedInline(mdInline(b.text, p.fill, p.ink2, p.accent, refs), fl, now, p.ink2),
                            fontSize = 15.sp, lineHeight = 24.3.sp, color = p.ink2
                        )
                    }
                }
                is Blk.Rule -> HorizontalDivider(
                    modifier = Modifier.padding(vertical = 7.dp),
                    color = p.hair
                )
                is Blk.Code -> CodeBlock(b.text, b.lang)
                is Blk.MathBlock -> Box(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        b.text,
                        fontFamily = AiFonts.mono, fontSize = 14.sp, lineHeight = 21.sp, color = p.ink,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.codeBg)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                is Blk.FootnoteDef -> Row(Modifier.fillMaxWidth().padding(top = 1.dp, bottom = 1.dp)) {
                    Text(
                        "[" + b.id + "]", fontSize = 11.sp, lineHeight = 18.sp, color = p.accent,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.width(26.dp)
                    )
                    Text(
                        fadedInline(mdInline(b.text, p.fill, p.ink2, p.accent, refs), fl, now, p.muted),
                        fontSize = 12.5.sp, lineHeight = 18.sp, color = p.muted, modifier = Modifier.weight(1f)
                    )
                }
                is Blk.Table -> MdTable(b, refs)
                is Blk.Details -> DetailsBlock(b)
            }
        }
    }
}

@Composable
private fun MdTable(b: Blk.Table, refs: Map<String, String>) {
    val p = ai()
    val cols = maxOf(b.header.size, b.rows.maxOfOrNull { it.size } ?: 0, 1)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.bg2)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            for (c in 0 until cols) {
                Text(
                    mdInline(b.header.getOrElse(c) { "" }, p.fill, p.ink, p.accent, refs),
                    fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = p.ink,
                    textAlign = alignOf(b.aligns.getOrElse(c) { 0 }),
                    modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                )
            }
        }
        HorizontalDivider(color = p.hair)
        for (ri in b.rows.indices) {
            val r = b.rows[ri]
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                for (c in 0 until cols) {
                    Text(
                        mdInline(r.getOrElse(c) { "" }, p.fill, p.ink, p.accent, refs),
                        fontSize = 13.sp, lineHeight = 19.sp, color = p.ink,
                        textAlign = alignOf(b.aligns.getOrElse(c) { 0 }),
                        modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                    )
                }
            }
            if (ri != b.rows.size - 1) HorizontalDivider(color = p.hair.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun DetailsBlock(b: Blk.Details) {
    val p = ai()
    var open by remember(b) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.bg2)) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (open) "▾" else "▸", fontSize = 13.sp, color = p.muted)
            Spacer(Modifier.width(7.dp))
            Text(
                b.summary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink2,
                modifier = Modifier.weight(1f)
            )
            Text("DETAIL", fontSize = 9.sp, letterSpacing = 0.8.sp, color = p.muted)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                MdView(b.body)
            }
        }
    }
}