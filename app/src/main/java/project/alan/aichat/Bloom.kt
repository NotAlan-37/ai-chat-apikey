package project.alan.aichat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Bloom 6 kelopak dengan fisika dari guide:
 * diam 42°/s, berpikir 109.2°/s, dan melambat 500 ms ke sudut 70° saat selesai.
 * Animasi kontinu memakai rememberInfiniteTransition supaya tetap ramah test Compose;
 * perlambatan memakai Animatable finite sehingga tidak menahan idle.
 */
@Composable
fun BloomBlob(
    modifier: Modifier = Modifier,
    thinking: Boolean = false,
    color: Color = ai().brand,
    glowColor: Color = ai().accent,
    animate: Boolean = true
) {
    val infinite = rememberInfiniteTransition(label = "bloom")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            // 360 / 42 = 8.571 s; 360 / 109.2 = 3.297 s.
            animation = tween(if (thinking) 3297 else 8571, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bloomPhase"
    )
    val rawAngle = 70f + phase * 360f

    val settle = remember { Animatable(1f) }
    var settleFrom by remember { mutableFloatStateOf(70f) }
    var settleArc by remember { mutableFloatStateOf(0f) }
    var wasThinking by remember { mutableStateOf(thinking) }

    LaunchedEffect(thinking) {
        if (wasThinking && !thinking) {
            // Arc terpendek ke 70°; kalau terlalu dekat, ambil satu putaran penuh
            // supaya ikon tetap punya momentum sebelum berhenti.
            val current = rawAngle
            val delta = ((70f - current % 360f) % 360f + 360f) % 360f
            settleFrom = current
            settleArc = delta + if (delta < 60f) 360f else 0f
            settle.snapTo(0f)
            settle.animateTo(1f, tween(500, easing = EaseOutCubic))
        } else if (thinking) {
            settle.snapTo(1f)
        }
        wasThinking = thinking
    }

    val settleT = settle.value
    val angle = when {
        thinking -> rawAngle
        settleT < 1f -> settleFrom + settleArc * EaseOutCubic.transform(settleT)
        animate -> rawAngle
        else -> 70f
    }
    val glowStrength by animateFloatAsState(
        if (thinking && animate) 1f else 0f,
        tween(400, easing = EaseOutCubic), label = "bloomGlow"
    )
    val glowAlpha = glowStrength * (0.20f + 0.10f * sin(phase * 4f * PI.toFloat()))

    Box(modifier, contentAlignment = Alignment.Center) {
        if (glowStrength > 0f) {
            Box(
                Modifier.matchParentSize().clip(CircleShape).background(
                    Brush.radialGradient(
                        listOf(glowColor.copy(alpha = glowAlpha.coerceIn(0f, 1f)), Color.Transparent)
                    )
                )
            )
        }
        Canvas(Modifier.matchParentSize()) {
            drawPath(buildBloomPath(angle, if (animate) phase else 0f), color)
        }
    }
}

private val EaseOutCubic = Easing { t -> 1f - (1f - t).pow(3) }

private fun DrawScope.buildBloomPath(angleDeg: Float, phase: Float): Path {
    val side = min(size.width, size.height)
    val cx = size.width / 2f
    val cy = size.height / 2f
    // Bentuk 6 kelopak; sudut 70° adalah orientasi istirahat kanonik.
    val radius = side * 0.392f
    val maxAmp = side * 0.044f
    val breath = sin(phase * 4f * PI.toFloat()) * 0.06f
    val amp = maxAmp * max(0.18f, 0.50f + breath)
    val phaseRad = (angleDeg - 90f) * PI.toFloat() / 180f
    val n = 72
    val pts = ArrayList<Offset>(n)
    for (i in 0 until n) {
        val theta = i.toFloat() / n * 2f * PI.toFloat()
        val r = radius + amp * cos(6f * (theta - phaseRad))
        pts.add(Offset(cx + r * cos(theta), cy + r * sin(theta)))
    }
    val path = Path()
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 0 until n) {
        val p0 = pts[(i - 1 + n) % n]
        val p1 = pts[i]
        val p2 = pts[(i + 1) % n]
        val p3 = pts[(i + 2) % n]
        val c1 = Offset(p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f)
        val c2 = Offset(p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f)
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
    }
    path.close()
    return path
}

@Composable
fun BloomAvatar(size: Dp = 26.dp, thinking: Boolean = false, animate: Boolean = true) {
    BloomBlob(modifier = Modifier.size(size), thinking = thinking, animate = animate)
}
