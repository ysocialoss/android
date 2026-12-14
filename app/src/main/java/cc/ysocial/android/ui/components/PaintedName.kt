package cc.ysocial.android.ui.components

import android.graphics.Matrix
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import cc.ysocial.shared.contract.PaintDefinition
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/** Whether the viewer turned name paints off; names are plain then. */
val LocalNamePaintsDisabled = staticCompositionLocalOf { false }

/** A display name, filled with its name paint if it has one. */
@Composable
fun PaintedName(
    name: String,
    paint: PaintDefinition?,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val foreground = LocalContentColor.current
    val brush = remember(paint, foreground) { paint?.brush(foreground) }.takeIf { !LocalNamePaintsDisabled.current }
    Text(
        text = name,
        style = if (brush == null) style else style.copy(brush = brush),
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * The paint as the web's CSS gradients draw it. A stepped one has hard edges, with each colour
 * mixed 40% towards the [foreground] so it stays readable.
 */
internal fun PaintDefinition.brush(foreground: Color): Brush {
    val stepped = this is PaintDefinition.Linear && interpolation == PaintDefinition.Interpolation.STEP
    val colors = mutableListOf<Color>()
    val positions = mutableListOf<Float>()
    stops.forEachIndexed { index, stop ->
        val color = Color(stop.color.drop(1).toLong(16) or 0xFF000000)
        val at = stop.at.toFloat().coerceAtLeast(positions.lastOrNull() ?: 0f)
        colors += if (stepped) lerp(color, foreground, 0.4f) else color
        positions += at
        if (stepped) {
            colors += colors.last()
            positions += (stops.getOrNull(index + 1)?.at?.toFloat() ?: 1f).coerceAtLeast(at)
        }
    }
    return when (this) {
        is PaintDefinition.Linear -> object : ShaderBrush() {
            override fun createShader(size: Size): Shader {
                val (from, to) = gradientLine(angle, size)
                return LinearGradientShader(from, to, colors, positions)
            }
        }
        is PaintDefinition.Radial -> object : ShaderBrush() {
            override fun createShader(size: Size): Shader {
                // CSS's "farthest-corner": the edge of the gradient goes through the corners.
                val circle = shape == PaintDefinition.Shape.CIRCLE
                val radius = if (circle) hypot(size.width / 2, size.height / 2) else size.width / 2 * sqrt(2f)
                val shader = RadialGradientShader(size.center, radius.coerceAtLeast(0.01f), colors, positions)
                if (!circle && size.width > 0) {
                    shader.setLocalMatrix(Matrix().apply { setScale(1f, size.height / size.width, size.center.x, size.center.y) })
                }
                return shader
            }
        }
    }
}

/** Where a CSS gradient at [angle] degrees (0 is up, 90 to the right) starts and ends in a box of [size]. */
internal fun gradientLine(angle: Double, size: Size): Pair<Offset, Offset> {
    val turn = angle * PI / 180
    val x = sin(turn).toFloat()
    val y = -cos(turn).toFloat()
    val half = (abs(size.width * x) + abs(size.height * y)) / 2
    val reach = Offset(x * half, y * half)
    return size.center - reach to size.center + reach
}
