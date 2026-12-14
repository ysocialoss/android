package cc.ysocial.android.celebrations

import android.graphics.BlurMaskFilter
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint as NativePaint
import android.graphics.Path as NativePath
import android.graphics.RadialGradient
import android.graphics.Shader
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

/** What's behind the snow: flakes get a blue outline where white ones wouldn't be seen. */
enum class SnowTone { Light, Dark, Any }

private enum class FlakeKind { Dot, Bokeh, Star, Plate, Fern }

/** Whether the phone's animations are switched off. */
@Composable
fun animationsOff(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** Falling snow. It stands still when the phone's animations are switched off. */
@Composable
fun Snow(modifier: Modifier = Modifier, tone: SnowTone? = null, density: Float = 1f, detail: Float = 1f) {
    val onDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val resolved = tone ?: if (onDark) SnowTone.Dark else SnowTone.Light
    val pixels = LocalDensity.current.density
    val sprites = remember(resolved, pixels) {
        val scale = pixels.coerceAtMost(2.5f)
        FlakeKind.entries.associateWith { sprite(it, resolved, scale).asImageBitmap() }
    }
    val field = remember(sprites, density, detail) { SnowField(sprites, density, detail) }
    val still = animationsOff()
    var frame by remember { mutableLongStateOf(0L) }
    if (!still) {
        // Stops by itself while the app isn't visible.
        LaunchedEffect(field) {
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    if (last != 0L) field.step(((now - last) / 1e9f).coerceAtMost(0.05f))
                    last = now
                    frame = now
                }
            }
        }
    }
    Canvas(modifier.clipToBounds()) {
        // Read so it's drawn again with every frame.
        frame
        field.resize(size.width / pixels, size.height / pixels)
        with(field) { draw(pixels) }
    }
}

private class Flake(
    var x: Float,
    var y: Float,
    val size: Float,
    val depth: Float,
    val fall: Float,
    val sway: Float,
    val swayRate: Float,
    val phase: Float,
    val spin: Float,
    var angle: Float,
    val alpha: Float,
    val twinkle: Float,
    val glint: Boolean,
    val sprite: ImageBitmap,
)

/** The flakes and how they fall. Lengths are in dp. */
private class SnowField(private val sprites: Map<FlakeKind, ImageBitmap>, private val density: Float, private val detail: Float) {
    private val random = Random(7)
    private val flakes = ArrayList<Flake>()
    private var width = 0f
    private var height = 0f
    private var clock = 0f

    private fun next() = random.nextFloat()

    fun resize(toWidth: Float, toHeight: Float) {
        if (toWidth == width && toHeight == height) return
        width = toWidth
        height = toHeight
        val target = (width * height / 17_000 * density).coerceIn(24f, 240f).roundToInt()
        while (flakes.size < target) flakes += spawn(next().pow(1.7f), anywhere = true)
        while (flakes.size > target) flakes.removeAt(flakes.lastIndex)
        flakes.sortBy { it.depth }
    }

    private fun spawn(depth: Float, anywhere: Boolean): Flake {
        val near = depth > 0.78f
        val far = depth < 0.34f
        val roll = next()
        val kind = when {
            far -> FlakeKind.Dot
            near -> if (roll < 0.18f) FlakeKind.Bokeh else if (roll < 0.42f) FlakeKind.Fern else if (roll < 0.76f) FlakeKind.Star else FlakeKind.Plate
            else -> if (roll < 0.28f) FlakeKind.Dot else if (roll < 0.52f) FlakeKind.Plate else if (roll < 0.8f) FlakeKind.Star else FlakeKind.Fern
        }
        val size = detail * when {
            kind == FlakeKind.Bokeh -> 40 + next() * 48
            far -> 2 + next() * 2.8f
            near -> 19 + next() * 17
            else -> 8 + next() * 9
        }
        val soft = kind == FlakeKind.Dot || kind == FlakeKind.Bokeh
        return Flake(
            x = next() * (width + 80) - 40,
            y = if (anywhere) next() * (height + 60) - 30 else -size - next() * height * 0.25f,
            size = size,
            depth = depth,
            fall = (if (far) 16 + next() * 18 else if (near) 62 + next() * 52 else 30 + next() * 28) * if (kind == FlakeKind.Bokeh) 1.35f else 1f,
            sway = 8 + next() * 26 * (0.4f + depth),
            swayRate = 0.35f + next() * 0.9f,
            phase = next() * TAU,
            spin = if (soft) 0f else (next() - 0.5f) * if (near) 1.1f else 1.8f,
            angle = next() * TAU,
            alpha = if (kind == FlakeKind.Bokeh || far) 0.4f + next() * 0.3f else 0.62f + next() * 0.3f,
            twinkle = 1.2f + next() * 2.6f,
            glint = !soft && depth > 0.4f && next() < 0.07f,
            sprite = sprites.getValue(kind),
        )
    }

    fun step(seconds: Float) {
        clock += seconds
        val gust = sin(clock * 0.21f) * 16 + sin(clock * 0.067f + 1.3f) * 11 + max(0f, sin(clock * 0.11f + 4)).pow(4) * 30
        for (index in flakes.indices) {
            val flake = flakes[index]
            flake.y += flake.fall * seconds
            flake.x += (gust * (0.25f + flake.depth) + cos(flake.phase + clock * flake.swayRate) * flake.sway) * seconds
            flake.angle += flake.spin * seconds
            when {
                flake.y - flake.size > height -> flakes[index] = spawn(flake.depth, anywhere = false)
                flake.x < -flake.size - 40 -> flake.x = width + flake.size + 20
                flake.x > width + flake.size + 40 -> flake.x = -flake.size - 20
            }
        }
    }

    fun DrawScope.draw(pixels: Float) {
        for (flake in flakes) {
            val twinkle = if (flake.size > 6) 0.84f + 0.16f * sin(clock * flake.twinkle + flake.phase) else 1f
            val side = (flake.size * pixels).roundToInt().coerceAtLeast(1)
            withTransform({
                translate(flake.x * pixels, flake.y * pixels)
                rotate(flake.angle * 360 / TAU, Offset.Zero)
            }) {
                drawImage(
                    flake.sprite,
                    dstOffset = IntOffset(-side / 2, -side / 2),
                    dstSize = IntSize(side, side),
                    alpha = (flake.alpha * twinkle).coerceIn(0f, 1f),
                )
            }
            if (flake.glint) {
                val strength = (sin(clock * flake.twinkle * 0.9f + flake.phase) - 0.82f) / 0.18f
                if (strength > 0) glint(Offset(flake.x, flake.y) * pixels, flake.size * 0.8f * (strength + 0.4f) * pixels, strength.coerceAtMost(1f))
            }
        }
    }

    private fun DrawScope.glint(at: Offset, size: Float, strength: Float) {
        val reach = size * 0.95f
        val waist = size * 0.07f
        val path = Path().apply {
            moveTo(at.x, at.y - reach)
            quadraticTo(at.x + waist, at.y - waist, at.x + reach, at.y)
            quadraticTo(at.x + waist, at.y + waist, at.x, at.y + reach)
            quadraticTo(at.x - waist, at.y + waist, at.x - reach, at.y)
            quadraticTo(at.x - waist, at.y - waist, at.x, at.y - reach)
        }
        drawPath(path, Color.White, alpha = strength * 0.95f, blendMode = BlendMode.Plus)
    }
}

private const val SPRITE = 96f

/** The six arms of a snowflake with its branches, around the origin. */
private fun crystal(kind: FlakeKind, radius: Float) = NativePath().apply {
    val branches = when (kind) {
        FlakeKind.Fern -> listOf(0.32f to 0.3f, 0.5f to 0.27f, 0.67f to 0.22f, 0.83f to 0.14f)
        FlakeKind.Star -> listOf(0.48f to 0.3f, 0.72f to 0.2f)
        else -> listOf(0.62f to 0.22f)
    }
    val plate = kind == FlakeKind.Plate
    repeat(6) { arm ->
        val cos = cos(arm * TAU / 6)
        val sin = sin(arm * TAU / 6)
        fun line(fromX: Float, fromY: Float, toX: Float, toY: Float) {
            moveTo(fromX * cos - fromY * sin, fromX * sin + fromY * cos)
            lineTo(toX * cos - toY * sin, toX * sin + toY * cos)
        }
        line(radius * 0.1f, 0f, radius * if (plate) 0.88f else 1f, 0f)
        branches.forEach { (position, length) ->
            for (side in listOf(-1f, 1f)) {
                line(radius * position, 0f, radius * (position + length * 0.5f), side * radius * length * 0.866f)
            }
        }
    }
    if (plate) hexagon(this, radius * 0.5f)
}

private fun hexagon(path: NativePath, radius: Float) {
    repeat(6) { corner ->
        val x = cos(corner * TAU / 6) * radius
        val y = sin(corner * TAU / 6) * radius
        if (corner == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
}

/** A flake drawn once, then copied for every one that falls. */
private fun sprite(kind: FlakeKind, tone: SnowTone, scale: Float): android.graphics.Bitmap {
    val side = (SPRITE * scale).roundToInt()
    val bitmap = createBitmap(side, side)
    val canvas = NativeCanvas(bitmap)
    canvas.scale(scale, scale)
    canvas.translate(SPRITE / 2, SPRITE / 2)
    val half = SPRITE / 2
    val paint = NativePaint(NativePaint.ANTI_ALIAS_FLAG)
    fun argb(alpha: Float, red: Int, green: Int, blue: Int) = android.graphics.Color.argb((alpha * 255).roundToInt(), red, green, blue)
    val dark = tone == SnowTone.Dark
    if (kind == FlakeKind.Dot || kind == FlakeKind.Bokeh) {
        val (colors, stops) = if (kind == FlakeKind.Dot) {
            intArrayOf(
                argb(1f, 255, 255, 255), argb(0.92f, 255, 255, 255),
                if (dark) argb(0.3f, 230, 242, 255) else argb(0.45f, 180, 208, 238), argb(0f, 255, 255, 255),
            ) to floatArrayOf(0f, 0.35f, 0.7f, 1f)
        } else {
            val shade = { alpha: Float -> if (dark) argb(alpha, 255, 255, 255) else argb(alpha, 190, 216, 246) }
            intArrayOf(shade(0.34f), shade(0.26f), shade(0.1f), shade(0f)) to floatArrayOf(0f, 0.5f, 0.85f, 1f)
        }
        paint.shader = RadialGradient(0f, 0f, half - 1, colors, stops, Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, half - 1, paint)
        return bitmap
    }
    val radius = half - 12
    val stroke = SPRITE * if (kind == FlakeKind.Fern) 0.034f else 0.046f
    val arms = crystal(kind, radius)
    paint.style = NativePaint.Style.STROKE
    paint.strokeCap = NativePaint.Cap.ROUND
    paint.strokeJoin = NativePaint.Join.ROUND
    if (!dark) {
        paint.color = if (tone == SnowTone.Any) argb(0.5f, 74, 112, 160) else argb(0.62f, 104, 148, 198)
        paint.strokeWidth = stroke * 2.5f
        canvas.drawPath(arms, paint)
    }
    paint.strokeWidth = stroke
    paint.color = if (dark) argb(0.95f, 176, 212, 255) else argb(0.9f, 150, 190, 235)
    paint.maskFilter = BlurMaskFilter(SPRITE * 0.05f, BlurMaskFilter.Blur.NORMAL)
    canvas.drawPath(arms, paint)
    paint.maskFilter = null
    paint.color = android.graphics.Color.WHITE
    canvas.drawPath(arms, paint)
    paint.style = NativePaint.Style.FILL
    canvas.drawPath(NativePath().apply { hexagon(this, radius * 0.16f) }, paint)
    val tip = radius * if (kind == FlakeKind.Plate) 0.88f else 1f
    repeat(6) { arm -> canvas.drawCircle(cos(arm * TAU / 6) * tip, sin(arm * TAU / 6) * tip, stroke * 0.95f, paint) }
    return bitmap
}
