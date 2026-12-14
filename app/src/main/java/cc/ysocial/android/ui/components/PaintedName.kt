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
import cc.ysocial.shared.contract.EveStar
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified

/** Whether the viewer turned name paints off; names are plain then. */
val LocalNamePaintsDisabled = staticCompositionLocalOf { false }

/** Whether paints stay still for the viewer. */
val LocalNamePaintsStill = staticCompositionLocalOf { false }

/** A display name, filled with its name paint if it has one, with the [star] earned in an Advent calendar. */
@Composable
fun PaintedName(
    name: String,
    paint: PaintDefinition?,
    modifier: Modifier = Modifier,
    star: EveStar? = null,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val shown = paint?.takeIf { !LocalNamePaintsDisabled.current }
    val brush = remember(shown, color) { shown?.brush(color) }
    val shine = if (shown == null || LocalNamePaintsStill.current) Modifier else Modifier.shine(shown, color)
    val text = @Composable { textModifier: Modifier ->
        Text(
            text = name,
            style = if (brush == null) style else style.copy(brush = brush),
            color = if (brush == null) color else Color.Unspecified,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = textModifier.then(shine),
        )
    }
    if (star == null || star.year < LocalEveStarSince.current) {
        text(modifier)
        return
    }
    val size = if (style.fontSize.isSpecified) style.fontSize else LocalTextStyle.current.fontSize
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        text(Modifier.weight(1f, fill = false))
        EveStarBadge(star, size, Modifier.padding(start = 4.dp))
    }
}

/**
 * The paint's slow movement: a highlight that sweeps over the name, or the stripes of a stepped
 * paint moving along. Only the drawing changes per frame.
 */
@Composable
private fun Modifier.shine(paint: PaintDefinition, foreground: Color): Modifier {
    val stepped = paint.isStepped
    val progress = rememberInfiniteTransition(label = "name paint").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4_000, easing = if (stepped) LinearEasing else FastOutSlowInEasing)),
        label = "name paint",
    )
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        if (stepped) {
            val tile = 48.dp.toPx()
            val (colors, positions) = paint.colorStops(foreground)
            onDrawWithContent {
                drawContent()
                val at = progress.value * tile
                val stripes = LinearGradientShader(Offset(at, 0f), Offset(at + tile, 0f), colors, positions, TileMode.Repeated)
                drawRect(ShaderBrush(stripes), blendMode = BlendMode.SrcIn)
            }
        } else {
            val light = Color.White.copy(alpha = 0.22f)
            val clear = Color.White.copy(alpha = 0f)
            onDrawWithContent {
                drawContent()
                // Starts and ends outside the text, so the loop's jump isn't seen.
                val width = size.width * 0.4f
                val start = -width + progress.value * (size.width + width)
                drawRect(
                    Brush.horizontalGradient(listOf(clear, light, clear), startX = start, endX = start + width),
                    blendMode = BlendMode.SrcAtop,
                )
            }
        }
    }
}

/** A name's paint inside other text. */
@Composable
fun paintedSpan(paint: PaintDefinition?, name: String, style: TextStyle, fontWeight: FontWeight): SpanStyle =
    rememberNameSpans(style, fontWeight)(paint, name)

/** [paintedSpan] for names only known later. */
@Composable
fun rememberNameSpans(style: TextStyle, fontWeight: FontWeight): (PaintDefinition?, String) -> SpanStyle {
    val disabled = LocalNamePaintsDisabled.current
    val color = LocalContentColor.current
    val measurer = rememberTextMeasurer()
    return remember(disabled, style, fontWeight, color, measurer) {
        { paint, name ->
            if (disabled || paint == null) {
                SpanStyle(fontWeight = fontWeight)
            } else {
                // A span's gradient covers the whole paragraph, so it's made as wide as the name.
                val box = measurer.measure(name, style.copy(fontWeight = fontWeight)).size
                val (colors, positions) = paint.colorStops(color)
                val angle = (paint as? PaintDefinition.Linear)?.angle ?: 90.0
                val (from, to) = gradientLine(angle, Size(box.width.toFloat(), box.height.toFloat()))
                val stops = positions.zip(colors).toTypedArray()
                SpanStyle(brush = Brush.linearGradient(*stops, start = from, end = to, tileMode = TileMode.Mirror), fontWeight = fontWeight)
            }
        }
    }
}

private val PaintDefinition.isStepped: Boolean
    get() = this is PaintDefinition.Linear && interpolation == PaintDefinition.Interpolation.STEP

/** The gradient's colours and where they are. A stepped paint has every edge twice. */
private fun PaintDefinition.colorStops(foreground: Color): Pair<List<Color>, List<Float>> {
    val stepped = isStepped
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
    return colors to positions
}

/**
 * The paint as a CSS gradient. A stepped one has hard edges, with each colour
 * mixed 40% towards the [foreground] so it stays readable.
 */
internal fun PaintDefinition.brush(foreground: Color): Brush {
    val (colors, positions) = colorStops(foreground)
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
