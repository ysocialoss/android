package cc.ysocial.android.advent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val Colors = listOf(Color(0xFF2FCC6B), Color(0xFFC62F3B), Color(0xFFE6B65A), Color.White, Color(0xFF1F9A4F), Color(0xFFF3D58C))

/** Width, height and corner radius in dp. */
private val Shapes = listOf(Triple(8f, 8f, 4f), Triple(6f, 12f, 1f), Triple(10f, 10f, 2f), Triple(12f, 6f, 3f))

private class Bit(index: Int, power: Float) {
    private val angle = (-90 + (Random.nextFloat() - 0.5f) * if (power > 1) 220 else 150) * PI.toFloat() / 180
    private val speed = (90 + Random.nextFloat() * 170) * power
    val dx = cos(angle) * speed
    val dy = sin(angle) * speed
    val sway = (Random.nextFloat() - 0.5f) * 160
    val spin = (Random.nextFloat() - 0.5f) * 1440
    val duration = 2.8f + Random.nextFloat() * 1.8f
    val delay = Random.nextFloat() * 0.15f
    val color = Colors[index % Colors.size]
    val shape = Shapes[index % Shapes.size]
}

private class Burst(val at: Offset, big: Boolean) {
    val bits = List(if (big) 160 else 70) { Bit(it, if (big) 1.9f else 1f) }
    var began = 0L
}

/** Confetti that can be thrown from anywhere in the box [ConfettiLayer] fills. */
class Confetti {
    private val bursts = mutableStateListOf<Burst>()

    fun throwFrom(at: Offset, big: Boolean = false) {
        bursts += Burst(at, big)
    }

    @Composable
    fun ConfettiLayer(modifier: Modifier = Modifier) {
        if (bursts.isEmpty()) return
        var frame by remember { mutableLongStateOf(0L) }
        LaunchedEffect(Unit) {
            while (bursts.isNotEmpty()) {
                withFrameNanos { now ->
                    bursts.forEach { if (it.began == 0L) it.began = now }
                    bursts.removeAll { now - it.began > 5_000_000_000L }
                    frame = now
                }
            }
        }
        Canvas(modifier.fillMaxSize()) {
            for (burst in bursts) {
                if (burst.began == 0L) continue
                val seconds = (frame - burst.began) / 1e9f
                for (bit in burst.bits) {
                    val part = ((seconds - bit.delay) / bit.duration)
                    if (part < 0 || part >= 1) continue
                    // Up and out first, then down to the end of the screen.
                    val rise = (part / 0.22f).coerceAtMost(1f).let { 1 - (1 - it) * (1 - it) }
                    val fall = ((part - 0.22f) / 0.78f).coerceAtLeast(0f).let { it * it * (1.6f - 0.6f * it) }
                    val top = burst.at.y + bit.dy.dp.toPx() * rise
                    val x = burst.at.x + (bit.dx.dp.toPx() * rise) + bit.sway.dp.toPx() * fall
                    val y = top + (size.height + 40.dp.toPx() - top) * fall
                    val (width, height, corner) = bit.shape
                    // Turning over while it falls.
                    val flip = abs(cos(part * 4 * PI.toFloat())).coerceAtLeast(0.15f)
                    withTransform({
                        translate(x, y)
                        rotate(bit.spin * part, Offset.Zero)
                        scale(1f, flip, Offset.Zero)
                    }) {
                        drawRoundRect(
                            bit.color,
                            topLeft = Offset(-width.dp.toPx() / 2, -height.dp.toPx() / 2),
                            size = Size(width.dp.toPx(), height.dp.toPx()),
                            cornerRadius = CornerRadius(corner.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}
