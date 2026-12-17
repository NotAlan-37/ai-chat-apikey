package project.alan.aichat

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

/** State animasi gulir ke bawah (dibaca layer blur tanpa recomposition). */
@Stable
class ScrollAnimState {
    var running by mutableStateOf(false)
        private set
    var instant by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var blurDp by mutableFloatStateOf(0f)
        private set

    fun begin(instantMode: Boolean) {
        running = true
        instant = instantMode
        progress = 0f
        blurDp = 0f
    }

    fun update(p: Float, blur: Float) {
        progress = p.coerceIn(0f, 1f)
        blurDp = blur.coerceAtLeast(0f)
    }

    fun stop() {
        running = false
        progress = 0f
        blurDp = 0f
    }
}

class ScrollPlan internal constructor(
    val distancePx: Float,
    val durationMs: Float,
    val instant: Boolean,
    val speedPxMs: Float,
    val normalPx: Float,
    val jumpPx: Float,
    val jumpAtMs: Float,
    private val cum: FloatArray
) {
    /** Fraksi jarak normal yang sudah ditempuh pada waktu [tMs]. */
    fun normalFractionAt(tMs: Float): Float {
        if (durationMs <= 0f) return 1f
        val u = (tMs / durationMs).coerceIn(0f, 1f)
        val x = u * (cum.size - 1)
        val i = x.toInt().coerceIn(0, cum.size - 2)
        val f = x - i
        return cum[i] + (cum[i + 1] - cum[i]) * f
    }

    fun jumpDoneAt(tMs: Float): Boolean = jumpPx > 0f && tMs >= jumpAtMs

    fun travelAt(tMs: Float): Float =
        normalFractionAt(tMs) * normalPx + if (jumpDoneAt(tMs)) jumpPx else 0f
}

/**
 * Kurva & motion blur gulir ke bawah (spesifikasi v2).
 * Semua nilai px di sini sebenarnya dp (dikalikan density saat dipakai).
 */
object ScrollV2 {
    const val showThresholdPx = 280f
    const val fadeMs = 220
    const val sizePx = 44f
    const val opacity = 1f
    const val constantSpeedPxMs = 3f
    const val minDurationMs = 400f
    const val instantMaxMs = 3000f
    const val jumpPointRatio = 0.5f
    const val instantJumpEnabled = true

    const val rampMs = 500f
    val rampIn = CubicBezierEasing(0.42f, 0f, 1.00f, 1.00f)
    val rampOut = CubicBezierEasing(0.00f, 0f, 0.58f, 1.00f)

    const val xRatio = 0f
    const val offEnabled = true
    const val offMaxPx = 3f
    const val onEnabled = true
    const val onCruisePx = 8f
    const val onPeakPx = 30f
    const val onPeakSpread = 2f

    const val allowCancelOff = true
    const val allowCancelOn = false

    private const val STEPS = 160

    /** Faktor kecepatan 0..1 pada waktu [tMs] untuk durasi total [durationMs]. */
    fun speedFactor(tMs: Float, durationMs: Float): Float {
        if (durationMs <= 0f) return 1f
        val half = minOf(rampMs, durationMs / 2f)
        if (half <= 0f) return 1f
        return when {
            tMs < half -> rampIn.transform((tMs / half).coerceIn(0f, 1f))
            tMs > durationMs - half -> {
                val p = ((tMs - (durationMs - half)) / half).coerceIn(0f, 1f)
                1f - rampOut.transform(p)
            }
            else -> 1f
        }
    }

    /** Waktu efektif pada kecepatan penuh (ms) setelah memperhitungkan ramp. */
    private fun effectiveMs(durationMs: Float): Float {
        if (durationMs <= 0f) return 0f
        val n = 48
        val dt = durationMs / n
        var acc = 0f
        for (i in 0 until n) acc += speedFactor((i + 0.5f) * dt, durationMs) * dt
        return acc
    }

    private fun travelFor(durationMs: Float, speedPxMs: Float): Float =
        speedPxMs * effectiveMs(durationMs)

    internal fun plan(distancePx: Float, instant: Boolean, density: Float): ScrollPlan {
        val speed = constantSpeedPxMs * density
        val d = distancePx.coerceAtLeast(0f)
        val duration: Float
        val normal: Float
        val jump: Float
        if (d <= 0.5f) {
            duration = minDurationMs
            normal = d
            jump = 0f
        } else {
            val cap = if (instant) travelFor(instantMaxMs, speed) else Float.MAX_VALUE
            if (instant && instantJumpEnabled && d > cap + 0.5f) {
                duration = instantMaxMs
                normal = cap
                jump = d - cap
            } else {
                val maxMs = if (instant) instantMaxMs else Float.MAX_VALUE
                val minTravel = travelFor(minDurationMs, speed)
                var hi: Float
                if (d <= minTravel) {
                    hi = minDurationMs
                } else {
                    var lo = minDurationMs
                    hi = if (instant) instantMaxMs else maxOf(minDurationMs * 2f, d / speed + rampMs * 2f + 200f)
                    if (!instant) {
                        var guard = 0
                        while (travelFor(hi, speed) < d && guard < 40) {
                            hi *= 1.5f
                            guard++
                        }
                    }
                    hi = hi.coerceAtMost(maxMs)
                    if (hi < lo) hi = lo
                    repeat(26) {
                        val mid = (lo + hi) / 2f
                        if (travelFor(mid, speed) < d) lo = mid else hi = mid
                    }
                }
                duration = hi.coerceIn(minDurationMs, maxMs)
                normal = d
                jump = 0f
            }
        }
        val cum = FloatArray(STEPS + 1)
        val dt = duration / STEPS
        var acc = 0f
        cum[0] = 0f
        for (i in 1..STEPS) {
            acc += speedFactor((i - 0.5f) * dt, duration) * dt
            cum[i] = acc
        }
        if (acc > 0f) {
            for (i in 0..STEPS) cum[i] = cum[i] / acc
        } else {
            for (i in 0..STEPS) cum[i] = i.toFloat() / STEPS
        }
        cum[0] = 0f
        cum[STEPS] = 1f
        return ScrollPlan(
            distancePx = d,
            durationMs = duration,
            instant = instant,
            speedPxMs = speed,
            normalPx = normal,
            jumpPx = jump,
            jumpAtMs = duration * jumpPointRatio,
            cum = cum
        )
    }

    /** Radius blur vertikal (dp) pada waktu [tMs]. */
    fun blurRadiusDp(
        plan: ScrollPlan,
        tMs: Float,
        blurOffOn: Boolean,
        blurOnOn: Boolean
    ): Float {
        val t = tMs.coerceIn(0f, plan.durationMs)
        val speedRatio = speedFactor(t, plan.durationMs)
        if (!plan.instant) {
            if (!blurOffOn) return 0f
            return offMaxPx * speedRatio
        }
        if (!blurOnOn) return 0f
        val cruise = onCruisePx * speedRatio
        if (plan.jumpPx <= 0f) return cruise
        val u = if (plan.durationMs > 0f) t / plan.durationMs else 1f
        val dist = abs(u - jumpPointRatio)
        val halfSpan = 0.5f / onPeakSpread
        val raw = (1f - dist / halfSpan).coerceIn(0f, 1f)
        val shape = raw * raw
        return cruise + (onPeakPx - onCruisePx) * shape
    }

    /** Blur 1D vertikal saja (X = 0, Y streak, Clamp). API < 31 = null (tanpa crash). */
    @Suppress("NewApi")
    fun verticalBlur(radiusYPx: Float): RenderEffect? {
        if (Build.VERSION.SDK_INT < 31 || radiusYPx <= 0.02f) return null
        return BlurEffect(null, 0f, radiusYPx, TileMode.Clamp)
    }
}
