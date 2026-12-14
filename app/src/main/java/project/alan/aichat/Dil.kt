package project.alan.aichat

/** Nilai di dalam interpreter DIL. */
sealed class DilVal {
    data class Num(val v: Double) : DilVal()
    data class Str(val s: String) : DilVal()
    data class Bool(val b: Boolean) : DilVal()
    object Nul : DilVal()
}

fun DilVal.text(): String = when (this) {
    is DilVal.Num -> fmtNum(v)
    is DilVal.Str -> s
    is DilVal.Bool -> if (b) "true" else "false"
    DilVal.Nul -> ""
}

fun fmtNum(v: Double): String {
    if (v.isNaN()) return "0"
    if (v.isInfinite()) return if (v > 0) "∞" else "-∞"
    val r = Math.round(v)
    return if (Math.abs(v - r) < 0.0000001) r.toString() else {
        val s = String.format(java.util.Locale.US, "%.1f", v)
        s.trimEnd('0').trimEnd('.')
    }
}

fun DilVal.num(): Double = when (this) {
    is DilVal.Num -> v
    is DilVal.Str -> s.toDoubleOrNull() ?: 0.0
    is DilVal.Bool -> if (b) 1.0 else 0.0
    DilVal.Nul -> 0.0
}

fun DilVal.flag(): Boolean = when (this) {
    is DilVal.Bool -> b
    is DilVal.Num -> v != 0.0
    is DilVal.Str -> s.isNotEmpty() && s != "false" && s != "0"
    DilVal.Nul -> false
}

sealed class DilNode {
    data class El(
        val tag: String,
        val attrs: Map<String, String>,
        val handlers: Map<String, String>,
        val kids: List<DilNode>
    ) : DilNode()

    data class Txt(val text: String) : DilNode()
    data class Expr(val expr: String) : DilNode()
}

class DilDoc(val decls: List<String>, val roots: List<DilNode>) {
    val interactive: Boolean = hasActions(roots)

    private fun hasActions(nodes: List<DilNode>): Boolean = nodes.any { node ->
        node is DilNode.El && (node.handlers.values.any { it.isNotBlank() } || hasActions(node.kids))
    }
}

object DilParser {

    fun parse(src: String): DilDoc {
        val decls = mutableListOf<String>()
        val markup = StringBuilder()
        var i = 0
        while (i < src.length) {
            val start = src.indexOf("{@body", i)
            if (start < 0) {
                markup.append(src, i, src.length)
                break
            }
            markup.append(src, i, start)
            var j = start + 6
            var depth = 1
            var quote: Char? = null
            while (j < src.length) {
                val c = src[j]
                if (quote != null) {
                    if (c == quote && src.getOrNull(j - 1) != '\\') quote = null
                } else when (c) {
                    '"', '\'' -> quote = c
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) break
                    }
                }
                j++
            }
            val body = src.substring(start + 6, if (j < src.length) j else src.length)
            decls.addAll(splitDecls(body))
            markup.append('\n')
            i = if (j < src.length) j + 1 else src.length
        }
        val p = MarkupParser(markup.toString())
        return DilDoc(decls, p.parseNodes())
    }

    /** Pisahkan badan {@body} jadi pernyataan per baris / titik koma. */
    private fun splitDecls(body: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var depth = 0
        var quote: Char? = null
        var k = 0
        while (k < body.length) {
            val c = body[k]
            if (quote != null) {
                sb.append(c)
                if (c == quote && body.getOrNull(k - 1) != '\\') quote = null
            } else when (c) {
                '"', '\'' -> {
                    quote = c
                    sb.append(c)
                }
                '(', '[', '{' -> {
                    depth++
                    sb.append(c)
                }
                ')', ']', '}' -> {
                    depth--
                    sb.append(c)
                }
                ';', '\n' -> {
                    if (depth == 0) {
                        out.add(sb.toString())
                        sb.clear()
                    } else sb.append(' ')
                }
                else -> sb.append(c)
            }
            k++
        }
        if (sb.isNotBlank()) out.add(sb.toString())
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Nilai awal semua state dari baris deklarasi. */
    fun initVars(doc: DilDoc): MutableMap<String, DilVal> {
        val vars = mutableMapOf<String, DilVal>()
        val useRe = Regex("^(?:const|let|var)\\s+\\[\\s*([A-Za-z0-9_]+)\\s*,\\s*([A-Za-z0-9_]+)\\s*\\]\\s*=\\s*DIL\\.useState\\((.*)\\)\\s*$")
        val plainRe = Regex("^(?:const|let|var)\\s+([A-Za-z0-9_]+)\\s*=\\s*(.*)$")
        for (d in doc.decls) {
            val u = useRe.find(d)
            if (u != null) {
                val init = runCatching { ExprEval(u.groupValues[3], vars).eval() }.getOrDefault(DilVal.Num(0.0))
                vars[u.groupValues[1]] = init
                continue
            }
            val p = plainRe.find(d)
            if (p != null) {
                val v = runCatching { ExprEval(p.groupValues[2], vars).eval() }.getOrDefault(DilVal.Nul)
                vars[p.groupValues[1]] = v
            }
        }
        return vars
    }
}

private class MarkupParser(val s: String) {
    var i = 0

    fun parseNodes(): List<DilNode> {
        val out = mutableListOf<DilNode>()
        val text = StringBuilder()

        fun flush() {
            if (text.isNotEmpty()) {
                val raw = text.toString()
                if (raw.isNotBlank()) out.add(DilNode.Txt(raw.replace(Regex("\\s+"), " ").trim()))
                text.setLength(0)
            }
        }

        while (i < s.length) {
            val c = s[i]
            if (c == '<') {
                if (s.startsWith("</", i)) {
                    flush()
                    val end = s.indexOf('>', i)
                    i = if (end < 0) s.length else end + 1
                    return out
                }
                flush()
                out.add(parseElement())
                continue
            }
            if (c == '{') {
                flush()
                out.add(DilNode.Expr(readBalanced('{', '}').trim()))
                continue
            }
            text.append(c)
            i++
        }
        flush()
        return out
    }

    private fun parseElement(): DilNode.El {
        i++
        val nameSb = StringBuilder()
        while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '-' || s[i] == '_')) {
            nameSb.append(s[i])
            i++
        }
        val tag = nameSb.toString().lowercase()
        val attrs = linkedMapOf<String, String>()
        val handlers = linkedMapOf<String, String>()
        var selfClose = false
        while (i < s.length) {
            while (i < s.length && s[i].isWhitespace()) i++
            if (i >= s.length) break
            if (s[i] == '>') { i++; break }
            if (s.startsWith("/>", i)) { i += 2; selfClose = true; break }
            val an = StringBuilder()
            while (i < s.length && !s[i].isWhitespace() && s[i] != '=' && s[i] != '>' && s[i] != '/') {
                an.append(s[i])
                i++
            }
            val attr = an.toString()
            while (i < s.length && s[i].isWhitespace()) i++
            if (i < s.length && s[i] == '=') {
                i++
                while (i < s.length && s[i].isWhitespace()) i++
                val value: String = when {
                    i < s.length && (s[i] == '"' || s[i] == '\'') -> {
                        val q = s[i]
                        i++
                        val vb = StringBuilder()
                        while (i < s.length && s[i] != q) { vb.append(s[i]); i++ }
                        if (i < s.length) i++
                        vb.toString()
                    }
                    i < s.length && s[i] == '{' -> "\u0001" + readBalanced('{', '}')
                    else -> {
                        val vb = StringBuilder()
                        while (i < s.length && !s[i].isWhitespace() && s[i] != '>' && s[i] != '/') {
                            vb.append(s[i])
                            i++
                        }
                        vb.toString()
                    }
                }
                if (attr.length > 2 && attr.startsWith("on")) handlers[attr] = value.trimStart('\u0001')
                else attrs[attr] = value
            } else if (attr.isNotEmpty()) {
                attrs[attr] = "1"
            }
        }
        val kids = if (selfClose) emptyList() else parseNodes()
        return DilNode.El(tag, attrs, handlers, kids)
    }

    private fun readBalanced(open: Char, close: Char): String {
        val start = i
        var depth = 0
        var quote = 0.toChar()
        while (i < s.length) {
            val c = s[i]
            if (quote != 0.toChar()) {
                if (c == quote) quote = 0.toChar()
                i++
                continue
            }
            if (c == '"' || c == '\'') { quote = c; i++; continue }
            if (c == open) depth++
            else if (c == close) {
                depth--
                if (depth == 0) {
                    i++
                    return s.substring(start + 1, i - 1)
                }
            }
            i++
        }
        return s.substring(start + 1)
    }
}

/** Evaluator ekspresi kecil: aritmetika, perbandingan, ternary, beberapa fungsi. */
class ExprEval(private val src: String, private val vars: Map<String, DilVal>) {
    private var i = 0

    fun eval(): DilVal {
        val v = ternary()
        skipWs()
        return v
    }

    private fun peek(): Char = if (i < src.length) src[i] else 0.toChar()

    private fun skipWs() {
        while (i < src.length && src[i].isWhitespace()) i++
    }

    private fun ternary(): DilVal {
        val cond = or()
        skipWs()
        if (peek() == '?') {
            i++
            val a = ternary()
            skipWs()
            if (peek() == ':') i++
            val b = ternary()
            return if (cond.flag()) a else b
        }
        return cond
    }

    private fun or(): DilVal {
        var v = and()
        while (true) {
            skipWs()
            if (src.startsWith("||", i)) {
                i += 2
                val r = and()
                v = DilVal.Bool(v.flag() || r.flag())
            } else return v
        }
    }

    private fun and(): DilVal {
        var v = equality()
        while (true) {
            skipWs()
            if (src.startsWith("&&", i)) {
                i += 2
                val r = equality()
                v = DilVal.Bool(v.flag() && r.flag())
            } else return v
        }
    }

    private fun equality(): DilVal {
        var v = relational()
        while (true) {
            skipWs()
            when {
                src.startsWith("===", i) || src.startsWith("!==", i) -> {
                    val neg = src[i] == '!'
                    i += 3
                    val r = relational()
                    val eq = v.text() == r.text()
                    v = DilVal.Bool(if (neg) !eq else eq)
                }
                src.startsWith("==", i) || src.startsWith("!=", i) -> {
                    val neg = src[i] == '!'
                    i += 2
                    val r = relational()
                    val eq = v.text() == r.text()
                    v = DilVal.Bool(if (neg) !eq else eq)
                }
                else -> return v
            }
        }
    }

    private fun relational(): DilVal {
        var v = additive()
        while (true) {
            skipWs()
            when {
                src.startsWith(">=", i) -> { i += 2; v = DilVal.Bool(v.num() >= additive().num()) }
                src.startsWith("<=", i) -> { i += 2; v = DilVal.Bool(v.num() <= additive().num()) }
                peek() == '>' -> { i++; v = DilVal.Bool(v.num() > additive().num()) }
                peek() == '<' -> { i++; v = DilVal.Bool(v.num() < additive().num()) }
                else -> return v
            }
        }
    }

    private fun additive(): DilVal {
        var v = multiplicative()
        while (true) {
            skipWs()
            val c = peek()
            if (c == '+') {
                i++
                val r = multiplicative()
                v = if (v is DilVal.Str || r is DilVal.Str) DilVal.Str(v.text() + r.text())
                else DilVal.Num(v.num() + r.num())
            } else if (c == '-') {
                i++
                v = DilVal.Num(v.num() - multiplicative().num())
            } else return v
        }
    }

    private fun multiplicative(): DilVal {
        var v = unary()
        while (true) {
            skipWs()
            val c = peek()
            if (c == '*') {
                i++
                v = DilVal.Num(v.num() * unary().num())
            } else if (c == '/') {
                i++
                val d = unary().num()
                v = DilVal.Num(if (d == 0.0) 0.0 else v.num() / d)
            } else if (c == '%') {
                i++
                val d = unary().num()
                v = DilVal.Num(if (d == 0.0) 0.0 else v.num() % d)
            } else return v
        }
    }

    private fun unary(): DilVal {
        skipWs()
        if (peek() == '!') { i++; return DilVal.Bool(!unary().flag()) }
        if (peek() == '-') { i++; return DilVal.Num(-unary().num()) }
        return postfix()
    }

    private fun postfix(): DilVal {
        var v = primary()
        while (true) {
            skipWs()
            if (peek() == '.' && i + 1 < src.length && src[i + 1].isLetter()) {
                i++
                val name = readIdent()
                if (name == "toFixed") {
                    skipWs()
                    if (peek() == '(') {
                        i++
                        val n = ternary().num().toInt()
                        skipWs()
                        if (peek() == ')') i++
                        v = DilVal.Str(String.format(java.util.Locale.US, "%." + n + "f", v.num()))
                    }
                } else if (name == "toUpperCase") {
                    v = DilVal.Str(v.text().uppercase())
                } else if (name == "toLowerCase") {
                    v = DilVal.Str(v.text().lowercase())
                } else if (name == "length") {
                    v = DilVal.Num(v.text().length.toDouble())
                }
            } else return v
        }
    }

    private fun readIdent(): String {
        val sb = StringBuilder()
        while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '_')) {
            sb.append(src[i])
            i++
        }
        return sb.toString()
    }

    private fun primary(): DilVal {
        skipWs()
        val c = peek()
        if (c == '(') {
            i++
            val v = ternary()
            skipWs()
            if (peek() == ')') i++
            return v
        }
        if (c == '"' || c == '\'') {
            i++
            val sb = StringBuilder()
            while (i < src.length && src[i] != c) {
                if (src[i] == '\\' && i + 1 < src.length) i++
                sb.append(src[i])
                i++
            }
            if (i < src.length) i++
            return DilVal.Str(sb.toString())
        }
        if (c.isDigit() || (c == '.' && i + 1 < src.length && src[i + 1].isDigit())) {
            val sb = StringBuilder()
            while (i < src.length && (src[i].isDigit() || src[i] == '.')) {
                sb.append(src[i])
                i++
            }
            return DilVal.Num(sb.toString().toDoubleOrNull() ?: 0.0)
        }
        if (c.isLetter() || c == '_' || c == '$') {
            val name = readIdent()
            skipWs()
            if (peek() == '(') {
                i++
                val args = mutableListOf<DilVal>()
                skipWs()
                if (peek() != ')') {
                    while (true) {
                        args.add(ternary())
                        skipWs()
                        if (peek() == ',') { i++; continue }
                        break
                    }
                }
                skipWs()
                if (peek() == ')') i++
                return callFn(name, args)
            }
            when (name) {
                "true" -> return DilVal.Bool(true)
                "false" -> return DilVal.Bool(false)
                "null", "undefined" -> return DilVal.Nul
            }
            return vars[name] ?: DilVal.Nul
        }
        if (i < src.length) i++
        return DilVal.Nul
    }

    private fun callFn(name: String, a: List<DilVal>): DilVal = when (name) {
        "round" -> DilVal.Num(Math.round(a.getOrElse(0) { DilVal.Num(0.0) }.num()).toDouble())
        "floor" -> DilVal.Num(Math.floor(a.getOrElse(0) { DilVal.Num(0.0) }.num()))
        "ceil" -> DilVal.Num(Math.ceil(a.getOrElse(0) { DilVal.Num(0.0) }.num()))
        "abs" -> DilVal.Num(Math.abs(a.getOrElse(0) { DilVal.Num(0.0) }.num()))
        "min" -> DilVal.Num(Math.min(a.getOrElse(0) { DilVal.Num(0.0) }.num(), a.getOrElse(1) { DilVal.Num(0.0) }.num()))
        "max" -> DilVal.Num(Math.max(a.getOrElse(0) { DilVal.Num(0.0) }.num(), a.getOrElse(1) { DilVal.Num(0.0) }.num()))
        "String", "str" -> DilVal.Str(a.getOrElse(0) { DilVal.Nul }.text())
        "Number", "num" -> DilVal.Num(a.getOrElse(0) { DilVal.Nul }.num())
        else -> DilVal.Nul
    }
}

fun dilSetterName(setter: String): String {
    val raw = if (setter.startsWith("set") && setter.length > 3) setter.substring(3) else setter
    return if (raw.isEmpty()) raw else raw[0].lowercaseChar() + raw.substring(1)
}

/** Jalankan isi handler onClick/onChange terhadap state widget. */
fun runDilHandler(raw: String, vars: Map<String, DilVal>, arg: DilVal?, apply: (String, DilVal) -> Unit) {
    var body = raw.trim()
    if (body.startsWith("{")) body = body.removePrefix("{").removeSuffix("}").trim()
    val arrow = body.indexOf("=>")
    if (arrow >= 0) body = body.substring(arrow + 2).trim()
    if (body.startsWith("{")) body = body.removePrefix("{").removeSuffix("}").trim()
    if (body.isEmpty()) return
    val local = HashMap<String, DilVal>(vars)
    local["value"] = arg ?: DilVal.Nul
    local["v"] = arg ?: DilVal.Nul
    local["e"] = arg ?: DilVal.Nul
    local["it"] = arg ?: DilVal.Nul
    val callRe = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s*\\((.*)\\)$", RegexOption.DOT_MATCHES_ALL)
    for (stmtRaw in splitStatements(body)) {
        val stmt = stmtRaw.trim()
        if (stmt.isEmpty()) continue
        val m = callRe.find(stmt)
        if (m != null) {
            val fn = m.groupValues[1]
            val argExpr = m.groupValues[2].trim()
            if (fn.length > 3 && fn.startsWith("set")) {
                val v = if (argExpr.isEmpty()) (arg ?: DilVal.Nul)
                else runCatching { ExprEval(argExpr, local).eval() }.getOrDefault(arg ?: DilVal.Nul)
                apply(dilSetterName(fn), v)
            } else {
                runCatching { ExprEval(stmt, local).eval() }
            }
            continue
        }
        if (stmt.length > 3 && stmt.startsWith("set") && stmt.all { it.isLetterOrDigit() || it == '_' }) {
            apply(dilSetterName(stmt), arg ?: DilVal.Nul)
            continue
        }
        runCatching { ExprEval(stmt, local).eval() }
    }
}

private fun splitStatements(body: String): List<String> {
    val out = mutableListOf<String>()
    val sb = StringBuilder()
    var depth = 0
    var quote = 0.toChar()
    for (c in body) {
        if (quote != 0.toChar()) {
            sb.append(c)
            if (c == quote) quote = 0.toChar()
            continue
        }
        when (c) {
            '"', '\'' -> { quote = c; sb.append(c) }
            '(', '[', '{' -> { depth++; sb.append(c) }
            ')', ']', '}' -> { depth--; sb.append(c) }
            ';' -> if (depth <= 0) { out.add(sb.toString()); sb.setLength(0) } else sb.append(c)
            else -> sb.append(c)
        }
    }
    if (sb.toString().isNotBlank()) out.add(sb.toString())
    return out
}
