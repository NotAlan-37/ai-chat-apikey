package project.alan.aichat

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlin.math.sin

/**
 * Blob "bloom" tujuh kelopak. Bentuk dihitung dari rumus polar lalu dihaluskan
 * dengan spline Catmull-Rom. Saat AI berpikir, kelopak bergerak lebih cepat
 * dan lingkaran cahaya di belakangnya menyala.
 */
@Composable
fun BloomBlob(
    modifier: Modifier = Modifier,
    thinking: Boolean = false,
    color: Color = ai().brand,
    glowColor: Color = ai().accent,
    animate: Boolean = true
) {
    // Animasi fase memakai rememberInfiniteTransition agar mengikuti kebijakan
    // animasi (mis. berhenti di test) dan tidak membuat loop frame manual.
    val infinite = rememberInfiniteTransition(label = "bloom")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (thinking) 2400 else 6200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val progress = if (animate) phase else 0.18f
    val glowStrength by animateFloatAsState(
        if (thinking && animate) 1f else 0f,
        tween(500, easing = LinearEasing), label = "bloomGlow"
    )
    val glowAlpha = glowStrength * (0.20f + 0.10f * sin(progress * 4f * PI.toFloat()))

    Box(modifier, contentAlignment = Alignment.Center) {
        if (glowStrength > 0f) {
            Box(
                Modifier.matchParentSize().background(
                    Brush.radialGradient(
                        listOf(glowColor.copy(alpha = glowAlpha.coerceIn(0f, 1f)), Color.Transparent)
                    ),
                    CircleShape
                )
            )
        }
        Canvas(Modifier.matchParentSize()) {
            drawPath(buildBloomPath(progress), color)
        }
    }
}

private fun DrawScope.buildBloomPath(progress: Float): Path {
    val side = min(size.width, size.height)
    val cx = size.width / 2f
    val cy = size.height / 2f
    // Rumus prototipe: baseR 39.2, maxAmp 4.4, 7 kelopak, sudut awal 70°.
    val radius = side * 0.392f
    val maxAmp = side * 0.044f
    val breath = sin(progress * 4f * PI.toFloat()) * 0.08f
    val amp = maxAmp * max(0.18f, 0.50f + breath)
    val phaseRad = (70f + progress * 360f - 90f) * PI.toFloat() / 180f
    val n = 70
    val pts = ArrayList<Offset>(n)
    for (i in 0 until n) {
        val theta = i.toFloat() / n * 2f * PI.toFloat()
        val r = radius + amp * cos(7f * (theta - phaseRad))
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
