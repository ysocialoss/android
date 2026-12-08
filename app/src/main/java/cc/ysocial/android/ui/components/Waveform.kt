package cc.ysocial.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** A duration as `m:ss`. */
fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

/**
 * Bars for an audio recording, from levels between 0 and 1. Bars before [progress] (0 to 1) are
 * drawn as played. Without levels it draws an even placeholder wave.
 */
@Composable
fun Waveform(wave: List<Double>?, progress: Float, color: Color, modifier: Modifier = Modifier) {
    val bars = wave?.takeIf { it.isNotEmpty() } ?: List(36) { 0.35 + 0.3 * kotlin.math.abs(kotlin.math.sin(it * 1.7)) }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        bars.forEachIndexed { index, level ->
            val played = index.toFloat() / bars.size < progress
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(level.toFloat().coerceIn(0.12f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (played) color else color.copy(alpha = 0.45f)),
            )
        }
    }
}
