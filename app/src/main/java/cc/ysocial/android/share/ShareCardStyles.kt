package cc.ysocial.android.share

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import cc.ysocial.android.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The looks of "Share as image", the same as on the web (share-card.css and share-card-styles.ts):
 * eight styles, each with its own colours, in three formats.
 */

enum class ShareFormat(@StringRes val label: Int, val width: Int, val height: Int) {
    Story(R.string.share_format_story, 1080, 1920),
    Portrait(R.string.share_format_portrait, 1080, 1350),
    Square(R.string.share_format_square, 1080, 1080),
}

enum class ShareStyle(val id: String, @StringRes val label: Int, val palettes: List<SharePalette>) {
    Clean("clean", R.string.share_style_clean, cleanPalettes),
    Card("card", R.string.share_style_card, cardPalettes),
    Poster("poster", R.string.share_style_poster, posterPalettes),
    Quote("quote", R.string.share_style_quote, quotePalettes),
    Aurora("aurora", R.string.share_style_aurora, auroraPalettes),
    Sticker("sticker", R.string.share_style_sticker, stickerPalettes),
    Bubble("bubble", R.string.share_style_bubble, bubblePalettes),
    Echo("echo", R.string.share_style_echo, echoPalettes),
}

/** One colour scheme of a style. [card] is what the post sits on; transparent when it's right on the background. */
class SharePalette(
    val name: String,
    val swatch: Color,
    val bg: Color,
    val fg: Color,
    /** The wordmark and hat. */
    val mark: Color = fg,
    val muted: Color = lerp(bg, fg, 0.58f),
    val accent: Color = Brand,
    val onAccent: Color = Forest,
    val card: Color = Color.Transparent,
    val cardFg: Color = fg,
    val cardMuted: Color = muted,
    val surface: Color = cardFg.copy(alpha = 0.07f),
    val link: Color = accent,
    /** Hats (Sticker) or the outlined name (Echo) on the background. */
    val pattern: Color = Color.Transparent,
    val patternFill: Color = Color.Transparent,
    val shadow: Color = Color.Transparent,
    /** A thin line along the card's edge. */
    val edge: Color = Color.Transparent,
    /** Drawn over [bg]. */
    val backdrop: DrawScope.() -> Unit = {},
)

private val Brand = Color(0xFF16DB65)
private val Forest = Color(0xFF0D2818)
private val LinkGreen = Color(0xFF0F9D4A)
private val Ink = Color(0xFF121212)
private val Bright = Color(0xFFF4F4F2)
private val Grey = Color(0xFF6B6F6B)

private fun white(alpha: Float) = Color.White.copy(alpha = alpha)
private fun forest(alpha: Float) = Forest.copy(alpha = alpha)

private val cleanPalettes = listOf(
    SharePalette("Paper", Color(0xFFFAFAF7), bg = Color(0xFFFAFAF7), fg = Ink, link = LinkGreen),
    SharePalette("Ink", Ink, bg = Color(0xFF0E0E0E), fg = Bright, mark = Brand),
    SharePalette("Mint", Color(0xFFD9F7E4), bg = Color(0xFFE7F8EE), fg = Forest, link = LinkGreen),
)

private val cardShadow = Color.Black.copy(alpha = 0.28f)

private val cardPalettes = listOf(
    SharePalette(
        "Forest", Forest, bg = Color(0xFF0F3D24), fg = Color.White, mark = Brand, muted = white(0.72f),
        card = Color(0xFF161816), cardFg = Bright, cardMuted = Color(0xFF9A9E9A), surface = white(0.07f), shadow = cardShadow,
    ) {
        linear(160f, 0f to Color(0xFF0F3D24), 1f to Color(0xFF06160D))
        glow(1.2f, 0.8f, 0.2f, 0f, Color(0xFF1D6B3E), end = 0.6f)
    },
    SharePalette(
        "Daylight", Color.White, bg = Color(0xFFF6F5EF), fg = Forest, muted = Color(0xFF45604F),
        card = Color.White, cardFg = Ink, cardMuted = Grey, link = LinkGreen, shadow = forest(0.14f),
    ) { linear(170f, 0f to Color(0xFFD9F6E5), 0.7f to Color(0xFFF6F5EF)) },
    SharePalette(
        "Sunset", Color(0xFFFF9F6E), bg = Color(0xFFFF6B8B), fg = Color.White, muted = white(0.85f),
        accent = Color(0xFFFF5C7C), onAccent = Color.White, card = Color.White, cardFg = Ink, cardMuted = Grey, shadow = cardShadow,
    ) { linear(150f, 0f to Color(0xFFFFB46B), 0.55f to Color(0xFFFF6B8B), 1f to Color(0xFF8F5BFF)) },
    SharePalette(
        "Ocean", Color(0xFF2F7FD0), bg = Color(0xFF3A4BFF), fg = Color.White, muted = white(0.8f),
        accent = Color(0xFF5FD0FF), onAccent = Color(0xFF04121C),
        card = Color(0xFF0F1117), cardFg = Bright, cardMuted = Color(0xFF949AA8), surface = white(0.08f), shadow = cardShadow,
    ) { linear(160f, 0f to Color(0xFF5FD0FF), 0.7f to Color(0xFF3A4BFF)) },
)

private val posterPalettes = listOf(
    SharePalette("Green", Brand, bg = Brand, fg = Forest, accent = Forest, onAccent = Brand, link = Color.White, surface = forest(0.1f)),
    SharePalette("Forest", Forest, bg = Forest, fg = Brand, link = Color.White, surface = Brand.copy(alpha = 0.12f)),
    SharePalette("Bone", Color(0xFFECE7DC), bg = Color(0xFFEFEDE6), fg = Color(0xFF111111), link = LinkGreen),
)

private val quotePalettes = listOf(
    SharePalette("Cream", Color(0xFFF2EDE2), bg = Color(0xFFF3EEE4), fg = Color(0xFF241D16), accent = Color(0xFF13B85A), onAccent = Color.White),
    SharePalette("Night", Color(0xFF14181A), bg = Color(0xFF111111), fg = Color(0xFFEFEAE0), mark = Brand),
    SharePalette(
        "Sage", Color(0xFFB8CDB4), bg = Color(0xFFDCE7DA), fg = Color(0xFF16261B), accent = Forest, onAccent = Color(0xFFDCE7DA),
        link = Color(0xFF0F8A42),
    ),
)

private fun lightAurora(name: String, swatch: Color, base: Color, backdrop: DrawScope.() -> Unit) = SharePalette(
    name, swatch, bg = base, fg = Forest, muted = forest(0.75f),
    card = white(0.62f), cardFg = Forest, cardMuted = forest(0.65f), surface = forest(0.07f), link = Color(0xFF0F8A42),
    shadow = forest(0.12f), edge = white(0.7f), backdrop = backdrop,
)

/** The web's mesh reaches 15% past the card on every side. */
private fun DrawScope.mesh(rx: Float, ry: Float, x: Float, y: Float, color: Color) =
    glow(rx * 1.3f, ry * 1.3f, x * 1.3f - 0.15f, y * 1.3f - 0.15f, color)

private val auroraPalettes = listOf(
    lightAurora("Citrus", Color(0xFFD8FF5B), Color(0xFFF5FBE9)) {
        glow(0.8f, 0.45f, 0.4f, 1f, Color(0xFFFFD84D), end = 0.7f)
        glow(0.6f, 0.4f, 0.95f, 0.35f, Brand, end = 0.7f)
        glow(0.7f, 0.45f, 0.1f, 0.12f, Color(0xFFD8FF5B), end = 0.7f)
    },
    SharePalette(
        "Grove", Color(0xFF0F7A47), bg = Color(0xFF0A2214), fg = Color.White, muted = white(0.75f),
        accent = Color(0xFFB6EF4F), onAccent = Color(0xFF0A2214), card = Color(0x6B081E12), cardMuted = white(0.72f),
        surface = white(0.1f), link = Color(0xFFC9FF7A), shadow = Color.Black.copy(alpha = 0.3f), edge = white(0.14f),
    ) {
        mesh(0.34f, 0.22f, 0.12f, 0.96f, Color(0x99E9F76A))
        mesh(0.40f, 0.26f, 0.82f, 0.78f, Brand.copy(alpha = 0.8f))
        mesh(0.46f, 0.30f, 0.30f, 0.62f, Color(0xFF0F7A47))
        mesh(0.38f, 0.26f, 0.88f, 0.30f, Color(0xFFB6EF4F))
        mesh(0.42f, 0.30f, 0.18f, 0.14f, Brand)
    },
    lightAurora("Sunrise", Color(0xFFFFC29A), Color(0xFFFFF6EA)) {
        mesh(0.48f, 0.26f, 0.60f, 1.04f, Color(0xFFFFE27A))
        mesh(0.44f, 0.28f, 0.14f, 0.72f, Color(0xFF9FF0C4))
        mesh(0.40f, 0.26f, 0.86f, 0.60f, Color(0xFFFFC29A))
        mesh(0.42f, 0.28f, 0.92f, 0.18f, Color(0xFFFFE27A))
        mesh(0.44f, 0.28f, 0.12f, 0.10f, Brand)
    },
)

private fun sticker(name: String, swatch: Color, bg: Color, pattern: Color, mark: Color) = SharePalette(
    name, swatch, bg = bg, fg = Ink, mark = mark, card = Color.White, cardFg = Ink, cardMuted = Grey,
    surface = Color.Black.copy(alpha = 0.05f), link = LinkGreen, pattern = pattern, shadow = Color.Black.copy(alpha = 0.22f),
)

private val stickerPalettes = listOf(
    sticker("Lime", Brand, Brand, forest(0.12f), Forest),
    sticker("Bubblegum", Color(0xFFFF8CC6), Color(0xFFFF8CC6), white(0.3f), Brand),
    sticker("Sky", Color(0xFF7CC0FF), Color(0xFF73C4FF), white(0.3f), Brand),
)

private val bubblePalettes = listOf(
    SharePalette(
        "Night", Color(0xFF14181A), bg = Color(0xFF0B0B0B), fg = Bright, mark = Brand, muted = Color(0xFF9A9A9A),
        card = Color(0xFF222222), surface = white(0.07f),
    ),
    SharePalette(
        "Day", Color.White, bg = Color(0xFFECEEF1), fg = Ink, mark = Forest, muted = Grey, card = Color.White, link = LinkGreen,
    ),
    SharePalette(
        "Green", Brand, bg = Forest, fg = Color(0xFFE7F8EE), mark = Brand, muted = Color(0xB3E7F8EE), accent = Forest, onAccent = Brand,
        card = Brand, cardFg = Forest, cardMuted = forest(0.7f), surface = forest(0.1f), link = Color.White,
    ),
)

private val echoShadow = Color.Black.copy(alpha = 0.3f)

private val echoPalettes = listOf(
    SharePalette(
        "Forest", Forest, bg = Forest, fg = Color(0xFFE7F8EE), mark = Brand, muted = Color(0xB3E7F8EE), accent = Forest, onAccent = Brand,
        card = Brand, cardFg = Forest, cardMuted = forest(0.7f), surface = forest(0.1f), link = Color.White,
        pattern = Brand.copy(alpha = 0.45f), shadow = echoShadow,
    ),
    SharePalette(
        "Paper", Color(0xFFFAFAF7), bg = Color(0xFFF3F2EC), fg = Color(0xFF111111), card = Color(0xFF111111), cardFg = Bright,
        cardMuted = Color(0xFFA0A0A0), surface = white(0.08f), pattern = Color.Black.copy(alpha = 0.16f), shadow = echoShadow,
    ),
    SharePalette(
        "Violet", Color(0xFF8B5CF6), bg = Color(0xFF2B1460), fg = Color.White, accent = Color(0xFF7C4DFF), onAccent = Color.White,
        card = Color.White, cardFg = Color(0xFF1A0D3A), cardMuted = Color(0xFF6D6680), surface = Color(0x0F1A0D3A),
        pattern = white(0.18f), patternFill = white(0.05f), shadow = echoShadow,
    ),
)

/** CSS `linear-gradient([degrees], …)`. */
private fun DrawScope.linear(degrees: Float, vararg stops: Pair<Float, Color>) {
    val angle = Math.toRadians(degrees.toDouble())
    val x = sin(angle).toFloat()
    val y = -cos(angle).toFloat()
    val half = (abs(size.width * x) + abs(size.height * y)) / 2
    drawRect(Brush.linearGradient(*stops, start = center - Offset(x, y) * half, end = center + Offset(x, y) * half))
}

/**
 * CSS `radial-gradient([rx] [ry] at [x] [y], [color], transparent [end])`, all as parts of the
 * card: an ellipse of light that fades out.
 */
private fun DrawScope.glow(rx: Float, ry: Float, x: Float, y: Float, color: Color, end: Float = 1f) {
    val at = Offset(size.width * x, size.height * y)
    val wide = size.width * rx * end
    val high = size.height * ry * end
    withTransform({
        translate(at.x, at.y)
        scale(wide / UNIT, high / UNIT, Offset.Zero)
    }) {
        drawCircle(
            Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center = Offset.Zero, radius = UNIT),
            radius = UNIT,
            center = Offset.Zero,
        )
    }
}

private const val UNIT = 100f

/** How big the text is: the shorter the post, the bigger. */
internal enum class ShareTextSize(val size: Float, val squareSize: Float) { XL(8.6f, 7.4f), L(6.6f, 5.8f), M(5.5f, 4.8f), S(4.7f, 4.2f) }

internal fun shareTextSize(length: Int, hasAttachment: Boolean): ShareTextSize {
    val level = when {
        length <= 70 -> 0
        length <= 140 -> 1
        length <= 240 -> 2
        else -> 3
    }
    return ShareTextSize.entries[if (hasAttachment) max(level, if (length <= 70) 1 else 2) else level]
}

/** 950, 1.2k, 12k. */
internal fun shareCount(value: Int): String = when {
    value < 1000 -> value.toString()
    value < 10_000 -> ((value / 100.0).roundToInt() / 10.0).let { if (it % 1.0 == 0.0) "${it.toInt()}k" else "${it}k" }
    else -> "${(value / 1000.0).roundToInt()}k"
}

/** [seconds] as 3:05. */
internal fun shareDuration(seconds: Double): String {
    val total = max(0, seconds.roundToInt())
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

/** A recording's levels as [bars] heights from 12 to 100, the loudest at 100. */
internal fun shareWave(levels: List<Int>, bars: Int = 36): List<Int> {
    if (levels.isEmpty()) return List(bars) { 30 }
    val peak = max(levels.max(), 1)
    return List(bars) { index ->
        val level = levels[min(levels.size - 1, floor(index.toDouble() / bars * levels.size).toInt())]
        max(12, (level * 100.0 / peak).roundToInt())
    }
}

/** [name] repeated until the line is long enough to cross the card. */
internal fun echoLine(name: String, minLength: Int = 40): String {
    val word = name.trim().ifEmpty { "ysocial" }
    return List(max(2, ceil((minLength + 1.0) / (word.length + 1)).toInt())) { word }.joinToString(" ")
}
