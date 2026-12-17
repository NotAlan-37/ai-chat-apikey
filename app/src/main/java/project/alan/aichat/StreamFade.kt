package project.alan.aichat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/** Satu potongan teks baru yang sedang fade-in (koordinat karakter konten). */
data class FadeBatch(val start: Int, val end: Int, val atNanos: Long)

/**
 * Fade-in per kata/potongan saat streaming. Ringan: hanya menyimpan batch
 * karakter baru + satu ticker frame sampai batch tertua selesai (<= 260 ms).
 *
 * [batches] dan [active] sengaja bukan state snapshot: batch disinkronkan
 * langsung saat komposisi (supaya token baru belum pernah tergambar alpha 1),
 * sedangkan [tick] yang memicu recomposisi tiap frame selama animasi aktif.
 */
@Stable
class StreamFade {
    val batches: ArrayList<FadeBatch> = ArrayList()
    var tick by mutableLongStateOf(0L)
    var active: Boolean = false
        private set
    private var lastLen = -1

    fun reset() {
        batches.clear()
        active = false
        lastLen = -1
    }

    /** Dipanggil saat komposisi: catat potongan baru sejak komposisi sebelumnya. */
    fun sync(content: String, enabled: Boolean, now: Long) {
        if (!enabled) {
            if (lastLen >= 0 || batches.isNotEmpty()) reset()
            return
        }
        val n = content.length
        if (lastLen < 0) {
            lastLen = n
            return
        }
        if (n > lastLen) {
            batches.add(FadeBatch(lastLen, n, now))
            while (batches.size > 96) batches.removeAt(0)
            active = true
        } else if (n < lastLen) {
            batches.clear()
            active = false
        }
        lastLen = n
    }

    fun prune(now: Long) {
        val cutoff = now - FADE_NANOS
        while (batches.isNotEmpty() && batches[0].atNanos <= cutoff) {
            batches.removeAt(0)
        }
        if (batches.isEmpty()) active = false
    }

    companion object {
        const val FADE_MS = 260L
        const val FADE_NANOS = FADE_MS * 1_000_000L
    }
}

@Composable
fun rememberStreamFade(msgId: String, content: String, enabled: Boolean): StreamFade {
    val fade = remember(msgId) { StreamFade() }
    // Sinkron pada fase komposisi: batch baru langsung terbaca tanpa satu frame alpha penuh.
    fade.sync(content, enabled, System.nanoTime())
    LaunchedEffect(msgId, enabled, content) {
        if (!enabled) return@LaunchedEffect
        while (fade.active) {
            withFrameNanos { frame ->
                fade.tick = frame
                fade.prune(frame)
            }
        }
    }
    return fade
}

/**
 * Terapkan alpha fade pada ekor [base] (karakter terbaru). Batch terbaru
 * berada paling dekat ujung teks; alpha naik 0 -> 1 dengan ease-out kubik.
 */
fun fadedInline(
    base: AnnotatedString,
    fade: StreamFade?,
    nowNanos: Long,
    fadeColor: Color
): AnnotatedString {
    if (fade == null || fade.batches.isEmpty()) return base
    val len = base.text.length
    if (len <= 0) return base
    val spans = ArrayList<Triple<Int, Int, Float>>(4)
    var cum = 0
    for (i in fade.batches.indices.reversed()) {
        val b = fade.batches[i]
        val age = ((nowNanos - b.atNanos).toFloat() / StreamFade.FADE_NANOS).coerceIn(0f, 1f)
        if (age >= 1f) break
        val batchLen = (b.end - b.start).coerceAtLeast(0)
        if (batchLen == 0) continue
        val lo = minOf(cum, len)
        val hi = minOf(cum + batchLen, len)
        if (hi > lo) {
            val startIdx = len - hi
            val endIdx = len - lo
            val inv = 1f - age
            val eased = 1f - inv * inv * inv
            spans.add(Triple(startIdx, endIdx, eased))
        }
        cum += batchLen
        if (cum >= len) break
    }
    if (spans.isEmpty()) return base
    return buildAnnotatedString {
        append(base)
        for (s in spans) {
            if (s.first < s.second) {
                addStyle(SpanStyle(color = fadeColor.copy(alpha = fadeColor.alpha * s.third)), s.first, s.second)
            }
        }
    }
}
