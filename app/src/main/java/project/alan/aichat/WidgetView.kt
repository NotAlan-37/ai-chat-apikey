package project.alan.aichat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val EX = '\u0001'

class DilCtx(
    val p: AiPalette,
    val vars: SnapshotStateMap<String, DilVal>,
    val ink: Color = p.ink,
    val muted: Color = p.muted,
    val hair: Color = p.hair,
    val track: Color = p.fill2,
    val bg: Color = p.surface,
    val codeBg: Color = p.fill
) {
    /** Konteks anak: teks otomatis terang di atas latar gelap. */
    fun on(next: Color?): DilCtx {
        if (next == null || next == Color.Transparent) return this
        return DilCtx(if (next.luminance() < 0.18f) AiDark else AiLight, vars, bg = next)
    }
}

private fun isExpr(raw: String?): Boolean = raw != null && raw.isNotEmpty() && raw[0] == EX

private fun strAttr(el: DilNode.El, name: String, ctx: DilCtx): String? {
    val raw = el.attrs[name] ?: return null
    if (!isExpr(raw)) return raw
    val v = runCatching { ExprEval(raw.substring(1), ctx.vars).eval() }.getOrNull()
    return v?.text()
}

private fun numAttr(el: DilNode.El, name: String, def: Float, ctx: DilCtx): Float {
    val raw = el.attrs[name] ?: return def
    if (!isExpr(raw)) return raw.removeSuffix("px").toFloatOrNull() ?: def
    val v = runCatching { ExprEval(raw.substring(1), ctx.vars).eval() }.getOrNull() ?: return def
    return v.num().toFloat()
}

private fun flagAttr(el: DilNode.El, name: String, ctx: DilCtx): Boolean {
    val raw = el.attrs[name] ?: return false
    if (!isExpr(raw)) return raw == "1" || raw == "true"
    val v = runCatching { ExprEval(raw.substring(1), ctx.vars).eval() }.getOrNull() ?: return false
    return v.flag()
}

private fun dilText(kids: List<DilNode>, ctx: DilCtx): String {
    val sb = StringBuilder()
    for (k in kids) {
        when (k) {
            is DilNode.Txt -> sb.append(k.text)
            is DilNode.Expr -> sb.append(
                runCatching { ExprEval(k.expr, ctx.vars).eval().text() }.getOrDefault("")
            )
            is DilNode.El -> sb.append(dilText(k.kids, ctx))
        }
    }
    return sb.toString().trim()
}

private fun dilColor(name: String?, p: AiPalette, bg: Boolean): Color? {
    val n = name?.lowercase() ?: return null
    return when (n) {
        "success", "green", "ok" -> if (bg) p.okBg else p.ok
        "danger", "error", "red" -> if (bg) p.errBg else p.err
        "warning", "amber", "yellow" -> if (bg) Color(0x22D69A30) else Color(0xFFD69A30)
        "info", "accent", "primary", "blue" -> if (bg) p.accentSoft else p.accent
        "secondary" -> if (bg) p.fill else p.ink2
        "muted", "gray", "grey" -> if (bg) p.fill2 else p.muted
        "surface", "surface-primary", "paper" -> p.surface
        "surface-secondary" -> p.fill
        "surface-tertiary" -> p.fill2
        "background" -> p.bg
        "dark" -> Color(0xFF0F1115)
        "light" -> Color.White
        "card", "panel" -> p.surface
        "soft", "subtle" -> p.fill
        "inverse" -> p.ink
        "white" -> Color.White
        "black" -> Color.Black
        "transparent", "none" -> Color.Transparent
        else -> if (n.startsWith("#")) {
            runCatching { Color(android.graphics.Color.parseColor(n)) }.getOrNull()
        } else null
    }
}

private fun radiusDp(v: String?): Dp = when (v?.lowercase()) {
    null, "" -> 0.dp
    "full", "pill" -> 100.dp
    "2xl" -> 24.dp
    "xl" -> 20.dp
    "lg" -> 16.dp
    "md" -> 12.dp
    "sm" -> 8.dp
    "xs" -> 6.dp
    else -> (v?.toFloatOrNull() ?: 0f).dp
}

private fun sizeModifier(el: DilNode.El, ctx: DilCtx): Modifier {
    var m: Modifier = Modifier
    val w = strAttr(el, "width", ctx)
    val h = strAttr(el, "height", ctx)
    if (w != null && w.endsWith("%")) {
        val frac = (w.dropLast(1).toFloatOrNull() ?: 100f) / 100f
        m = m.fillMaxWidth(frac.coerceIn(0.01f, 1f))
    } else if (w != null) {
        val px = w.removeSuffix("px").toFloatOrNull()
        if (px != null && px > 0f) m = m.width(px.dp) else m = m.fillMaxWidth()
    } else {
        m = m.fillMaxWidth()
    }
    if (h != null) {
        val px = h.removeSuffix("px").toFloatOrNull()
        if (px != null && px > 0f) m = m.height(px.dp)
    }
    return m
}

private fun runHandler(el: DilNode.El, name: String, ctx: DilCtx, arg: DilVal?) {
    val raw = el.handlers[name] ?: return
    runDilHandler(raw, ctx.vars, arg) { k, v -> ctx.vars[k] = v }
}

@Composable
fun DilWidget(doc: DilDoc, vars: SnapshotStateMap<String, DilVal>, modifier: Modifier = Modifier) {
    val p = ai()
    val ctx = DilCtx(p, vars)
    Column(modifier.fillMaxWidth()) {
        for (node in doc.roots) DilNodeView(node, ctx)
    }
}

@Composable
private fun DilNodeView(node: DilNode, ctx: DilCtx, modifier: Modifier = Modifier) {
    when (node) {
        is DilNode.Txt -> Text(
            inlineAnnotated(node.text, ctx.codeBg, ctx.ink),
            fontSize = 14.5.sp, lineHeight = 21.sp, color = ctx.ink
        )
        is DilNode.Expr -> Text(
            runCatching { ExprEval(node.expr, ctx.vars).eval().text() }.getOrDefault(""),
            fontSize = 14.5.sp, color = ctx.ink
        )
        is DilNode.El -> DilElement(node, ctx, modifier)
    }
}

/** Anak-anak node: gabungkan Txt/Expr berurutan jadi satu Text inline. */
@Composable
private fun DilKids(kids: List<DilNode>, ctx: DilCtx) {
    val runs = mutableListOf<List<DilNode>>()
    val els = mutableListOf<DilNode?>()
    var buf = mutableListOf<DilNode>()
    for (k in kids) {
        if (k is DilNode.El) {
            if (buf.isNotEmpty()) { runs.add(buf.toList()); els.add(null); buf = mutableListOf() }
            els.add(k)
        } else buf.add(k)
    }
    if (buf.isNotEmpty()) { runs.add(buf.toList()); els.add(null) }
    var r = 0
    for (e in els) {
        if (e == null) {
            val parts = runs[r]; r++
            Text(
                buildAnnotatedString {
                    for (n in parts) {
                        when (n) {
                            is DilNode.Txt -> append(inlineAnnotated(n.text, ctx.codeBg, ctx.ink))
                            is DilNode.Expr -> append(ExprEval(n.expr, ctx.vars).eval().text())
                            is DilNode.El -> {}
                        }
                    }
                },
                fontSize = 14.5.sp, lineHeight = 21.sp, color = ctx.ink
            )
        } else DilNodeView(e, ctx)
    }
}

@Composable
private fun DilElement(el: DilNode.El, ctx: DilCtx, modifier: Modifier = Modifier) {
    val p = ctx.p
    val gap = (numAttr(el, "gap", 0f, ctx) * 4f).dp
    val pad = (numAttr(el, "padding", 0f, ctx) * 4f).dp

    when (el.tag) {
        "box", "card", "panel" -> {
            val bg = dilColor(strAttr(el, "background", ctx), p, true)
            val r = radiusDp(strAttr(el, "radius", ctx))
            val shape = RoundedCornerShape(r)
            var m = modifier.then(sizeModifier(el, ctx)).clip(shape)
            if (bg != null) m = m.background(bg)
            val c2 = ctx.on(bg)
            if (el.attrs.containsKey("border")) m = m.border(1.dp, c2.hair, shape)
            m = m.padding(pad)
            Column(
                m,
                verticalArrangement = if (gap > 0.dp) Arrangement.spacedBy(gap) else Arrangement.Top
            ) {
                DilKids(el.kids, c2)
            }
        }

        "row" -> {
            val justify = strAttr(el, "justify", ctx)
            val arr = when (justify) {
                "between", "space-between" -> Arrangement.SpaceBetween
                "center" -> Arrangement.Center
                "end", "right" -> Arrangement.End
                "around" -> Arrangement.SpaceAround
                else -> if (gap > 0.dp) Arrangement.spacedBy(gap) else Arrangement.Start
            }
            val vAlign = when (strAttr(el, "align", ctx)) {
                "center" -> Alignment.CenterVertically
                "top", "start" -> Alignment.Top
                "bottom", "end" -> Alignment.Bottom
                else -> Alignment.CenterVertically
            }
            Row(
                modifier.fillMaxWidth().then(sizeModifier(el, ctx)).padding(pad),
                horizontalArrangement = arr,
                verticalAlignment = vAlign
            ) {
                DilKids(el.kids, ctx)
            }
        }

        "col", "column" -> Column(
            modifier.then(sizeModifier(el, ctx)).padding(pad),
            verticalArrangement = if (gap > 0.dp) Arrangement.spacedBy(gap) else Arrangement.Top
        ) {
            DilKids(el.kids, ctx)
        }

        "grid" -> {
            val cols = numAttr(el, "columns", 2f, ctx).toInt().coerceIn(1, 4)
            val space = if (gap > 0.dp) gap else (numAttr(el, "gap", 2f, ctx) * 4f).dp
            val items = el.kids.filterIsInstance<DilNode.El>()
                .filter { it.tag == "grid-item" || it.tag == "griditem" }
                .ifEmpty { el.kids.filterIsInstance<DilNode.El>() }
            Column(
                modifier.then(sizeModifier(el, ctx)).padding(pad),
                verticalArrangement = Arrangement.spacedBy(space)
            ) {
                for (chunk in items.chunked(cols)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(space)) {
                        for (item in chunk) {
                            Column(Modifier.weight(1f)) {
                                DilKids(item.kids, ctx)
                            }
                        }
                        for (unused in 0 until (cols - chunk.size)) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        "grid-item", "griditem" -> Column(modifier.fillMaxWidth().padding(pad)) {
            DilKids(el.kids, ctx)
        }

        "title", "heading" -> {
            val size = when (strAttr(el, "size", ctx)) {
                "xs" -> 15.sp
                "sm" -> 17.sp
                "lg" -> 22.sp
                "xl" -> 26.sp
                "2xl" -> 32.sp
                else -> 19.sp
            }
            Text(
                inlineAnnotated(dilText(el.kids, ctx), ctx.codeBg, ctx.ink),
                fontSize = size,
                lineHeight = size * 1.25f,
                fontWeight = FontWeight.Bold,
                color = dilColor(strAttr(el, "color", ctx), p, false) ?: ctx.ink
            )
        }

        "text", "paragraph", "label", "caption" -> {
            val size = when (strAttr(el, "size", ctx)) {
                "xs" -> 11.5.sp
                "sm" -> 13.sp
                "lg" -> 16.5.sp
                "xl" -> 18.sp
                else -> 14.5.sp
            }
            val weight = when (strAttr(el, "weight", ctx)) {
                "bold" -> FontWeight.Bold
                "semibold", "600" -> FontWeight.SemiBold
                "medium", "500" -> FontWeight.Medium
                else -> FontWeight.Normal
            }
            Text(
                inlineAnnotated(dilText(el.kids, ctx), ctx.codeBg, ctx.ink),
                fontSize = size,
                lineHeight = size * 1.45f,
                fontWeight = weight,
                color = dilColor(strAttr(el, "color", ctx), p, false) ?: ctx.ink
            )
        }

        "badge", "pill", "chip" -> {
            val cName = strAttr(el, "color", ctx)
            val bg = dilColor(cName, p, true) ?: ctx.codeBg
            val fg = dilColor(cName, p, false) ?: p.ink2
            Box(
                Modifier.clip(RoundedCornerShape(100.dp)).background(bg)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    dilText(el.kids, ctx), fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1
                )
            }
        }

        "button" -> {
            val variant = strAttr(el, "variant", ctx)
            val primary = variant == null || variant == "primary" || variant == "filled"
            val label = dilText(el.kids, ctx).ifBlank { "Kirim" }
            Button(
                onClick = { runHandler(el, "onClick", ctx, null) },
                shape = RoundedCornerShape(100.dp),
                colors = if (primary) {
                    ButtonDefaults.buttonColors(containerColor = ctx.ink, contentColor = ctx.bg)
                } else {
                    ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = ctx.ink)
                },
                border = if (primary) null else BorderStroke(1.dp, ctx.hair),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        "checkbox", "toggle", "switch" -> {
            val checked = flagAttr(el, "checked", ctx)
            Row(
                Modifier.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    inlineAnnotated(dilText(el.kids, ctx), ctx.codeBg, ctx.ink),
                    fontSize = 14.5.sp,
                    color = ctx.ink,
                    textDecoration = if (flagAttr(el, "lineThrough", ctx)) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Checkbox(
                    checked = checked,
                    onCheckedChange = { runHandler(el, "onChange", ctx, DilVal.Bool(it)) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = ctx.ink,
                        checkmarkColor = ctx.bg,
                        uncheckedColor = ctx.muted
                    )
                )
            }
        }

        "slider" -> {
            if (el.handlers["onChange"].isNullOrBlank()) {
                DilElement(el.copy(tag = "progress"), ctx, modifier)
                return
            }
            val min = numAttr(el, "min", 0f, ctx)
            val max = numAttr(el, "max", 100f, ctx).takeIf { it > min } ?: (min + 1f)
            val step = numAttr(el, "step", 0f, ctx)
            val attr = el.attrs["value"]
            val bound = isExpr(attr) && attr!!.substring(1).trim().toDoubleOrNull() == null
            val local = remember(el) { mutableStateOf(numAttr(el, "value", min, ctx)) }
            val rawValue = if (bound) numAttr(el, "value", min, ctx) else local.value
            val value = rawValue.coerceIn(min, max)
            val label = strAttr(el, "label", ctx)
            val unit = strAttr(el, "unit", ctx) ?: "%"
            Column(Modifier.fillMaxWidth()) {
                if (!label.isNullOrBlank() || unit.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label ?: "", fontSize = 13.sp, color = ctx.muted, maxLines = 1)
                        Text(
                            fmtNum(value.toDouble()) + unit,
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ctx.ink
                        )
                    }
                }
                Slider(
                    value = value,
                    onValueChange = { raw ->
                        val next = if (step > 0f) {
                            (min + kotlin.math.round((raw - min) / step) * step).coerceIn(min, max)
                        } else raw
                        if (!bound) local.value = next
                        runHandler(el, "onChange", ctx, DilVal.Num(next.toDouble()))
                    },
                    valueRange = min..max,
                    colors = SliderDefaults.colors(
                        thumbColor = ctx.ink,
                        activeTrackColor = ctx.ink,
                        inactiveTrackColor = ctx.track
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        "progress", "bar" -> {
            val pmin = numAttr(el, "min", 0f, ctx)
            val pmax = numAttr(el, "max", 100f, ctx).coerceAtLeast(pmin)
            val pval = numAttr(el, "value", 0f, ctx).coerceIn(pmin, pmax)
            val pct = if (pmax > pmin) ((pval - pmin) / (pmax - pmin)).coerceIn(0f, 1f) else 0f
            val label = strAttr(el, "label", ctx)
            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                if (!label.isNullOrBlank()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, fontSize = 13.sp, color = ctx.muted)
                        Text(
                            fmtNum((pct * 100f).toDouble()) + "%",
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ctx.ink
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                }
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(ctx.track)
                ) {
                    Box(
                        Modifier.fillMaxWidth(pct).height(8.dp).clip(RoundedCornerShape(50)).background(ctx.ink)
                    )
                }
            }
        }

        "divider", "hr" -> HorizontalDivider(color = ctx.hair, modifier = Modifier.padding(vertical = 2.dp))

        "spacer" -> Spacer(Modifier.height(if (gap > 0.dp) gap else (numAttr(el, "height", 2f, ctx) * 4f).dp))

        else -> Column(modifier.fillMaxWidth()) {
            DilKids(el.kids, ctx)
        }
    }
}
