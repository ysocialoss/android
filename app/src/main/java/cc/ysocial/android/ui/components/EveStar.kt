package cc.ysocial.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import cc.ysocial.android.R
import cc.ysocial.shared.contract.EveStar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Doors before Christmas Eve's: opening all of them earns the best star. */
const val EVE_DOORS = 23

/** Stars are shown from this year on; nobody's while it isn't known. */
val LocalEveStarSince = staticCompositionLocalOf { Int.MAX_VALUE }

/** What the number of opened Advent doors earned. */
enum class EveTier(val label: Int, val min: Int, internal val colors: StarColors, val accent: Color) {
    Paper(R.string.eve_star_paper, 0, StarColors(0xFFFFFAF0, 0xFFF1DFBD, 0xFFEBD3A8, 0xFFCFA96E, 0xFF93703A), Color(0xFFB07F3C)),
    Tin(R.string.eve_star_tin, 8, StarColors(0xFFFAFCFD, 0xFFD2DAE3, 0xFFB9C3CE, 0xFF76828F, 0xFF56616E), Color(0xFF6F7D8C)),
    Gold(R.string.eve_star_gold, 15, StarColors(0xFFFFF3C4, 0xFFFFD257, 0xFFEEB041, 0xFFB47410, 0xFF865705), Color(0xFFC08A14)),
    Crystal(R.string.eve_star_crystal, 20, StarColors(0xFFFFFFFF, 0xFFD8F0FF, 0xFFB2DDF7, 0xFF64ABDD, 0xFF3678AB), Color(0xFF3F8FC6)),
    Guiding(R.string.eve_star_guiding, EVE_DOORS, StarColors(0xFFFFFEF6, 0xFFFBE6A0, 0xFFF5D06A, 0xFFD39A23, 0xFF946509), Color(0xFF2FA58A)),
    ;

    /** How many doors it takes, e.g. "8-14"; null for all of them. */
    val range: String?
        get() {
            val next = entries.getOrNull(ordinal + 1) ?: return null
            return if (min == next.min - 1) "$min" else "$min-${next.min - 1}"
        }

    companion object {
        fun of(doors: Int): EveTier = entries.last { doors >= it.min }
    }
}

internal class StarColors(lit: Long, litEnd: Long, shade: Long, shadeEnd: Long, edge: Long) {
    val lit = listOf(Color(lit), Color(litEnd))
    val shade = listOf(Color(shade), Color(shadeEnd))
    val edge = Color(edge)
}

/** A folded star: every tip has a lit and a shaded half. Points are in a 24 by 24 box. */
private class FoldedStar(val center: Offset, radii: List<Float>, inner: Float) {
    private val step = 2 * PI / radii.size
    private fun at(radius: Float, angle: Double) =
        center + Offset((radius * cos(angle - PI / 2)).toFloat(), (radius * sin(angle - PI / 2)).toFloat())

    val tips = radii.mapIndexed { index, radius -> at(radius, index * step) }
    val valleys = radii.indices.map { at(inner, it * step + step / 2) }
    private fun valley(index: Int) = valleys[(index + valleys.size) % valleys.size]

    val litFacets = tips.mapIndexed { index, tip -> polygon(listOf(center, valley(index - 1), tip)) }
    val shadeFacets = tips.mapIndexed { index, tip -> polygon(listOf(center, tip, valley(index))) }
    val lit = merged(litFacets)
    val shade = merged(shadeFacets)
    val outline = polygon(tips.flatMapIndexed { index, tip -> listOf(tip, valley(index)) })
}

private fun polygon(points: List<Offset>) = Path().apply {
    points.forEachIndexed { index, point -> if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) }
    close()
}

private fun merged(paths: List<Path>) = Path().apply { paths.forEach { addPath(it) } }

private val FivePoint = FoldedStar(Offset(12f, 12.9f), List(5) { 11f }, 4.7f)
private val FiveInset = FoldedStar(Offset(12f, 12.9f), List(5) { 6.2f }, 2.65f)
private val GuidingStar = FoldedStar(Offset(12f, 11f), listOf(10.5f, 5f, 9f, 5f, 12.5f, 5f, 9f, 5f), 2.4f)

/** The star next to a name, as tall as the text. */
@Composable
fun EveStarBadge(star: EveStar, textSize: TextUnit, modifier: Modifier = Modifier) {
    val tier = EveTier.of(star.doors)
    val label = stringResource(R.string.eve_star_label, stringResource(tier.label), star.doors, EVE_DOORS, star.year)
    val size = with(LocalDensity.current) { (textSize * 1.1f).toDp() }
    EveStarArt(tier, modifier.size(size).semantics { contentDescription = label })
}

@Composable
fun EveStarArt(tier: EveTier, modifier: Modifier = Modifier) {
    Canvas(modifier) { scale(size.minDimension / 24f, pivot = Offset.Zero) { drawStar(tier) } }
}

private fun DrawScope.drawStar(tier: EveTier) {
    val colors = tier.colors
    val star = if (tier == EveTier.Guiding) GuidingStar else FivePoint
    val from = Offset(4f, 2f)
    val to = Offset(20f, 22f)
    fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun rays(ends: List<Offset>, color: Color, width: Float) =
        ends.forEach { drawLine(color, star.center, it, width, StrokeCap.Round) }

    if (tier == EveTier.Guiding) {
        drawCircle(Color(0xBFEFCF73), 7.2f, star.center, style = line(0.3f))
        listOf(45, 135, 225, 315).forEach { degrees ->
            val angle = degrees * PI / 180
            val end = Offset((sin(angle) * 8.5).toFloat(), (-cos(angle) * 8.5).toFloat())
            drawLine(Color(0xFFE9BF4F), star.center + end * 0.3f, star.center + end, 0.45f, StrokeCap.Round)
        }
    }
    drawPath(star.lit, Brush.linearGradient(colors.lit, from, to))
    drawPath(star.shade, Brush.linearGradient(colors.shade, from, to))
    when (tier) {
        EveTier.Paper -> {
            rays(star.valleys, colors.edge.copy(alpha = 0.35f), 0.3f)
            rays(star.tips, Color.White.copy(alpha = 0.8f), 0.3f)
        }
        EveTier.Tin -> {
            rays(star.tips, Color.White.copy(alpha = 0.55f), 0.3f)
            star.tips.forEach { tip ->
                listOf(0.45f to 0.46f, 0.7f to 0.36f).forEach { (along, radius) ->
                    val at = star.center + (tip - star.center) * along
                    drawCircle(Color(0xFF4B5560), radius, at)
                    drawCircle(Color.White.copy(alpha = 0.7f), radius, at, style = line(0.15f))
                }
            }
            drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF8F9AA6)), star.center - Offset(0.4f, 0.5f), 2f), 1.3f, star.center)
            drawCircle(colors.edge, 1.3f, star.center, style = line(0.3f))
        }
        EveTier.Gold -> {
            drawPath(FiveInset.outline, Color(0xE6FFF5CC), style = line(0.4f))
            rays(star.tips, Color(0x408A5A06), 0.25f)
            val gem = listOf(Color(0xFFFF8A8A), Color(0xFFD8222F), Color(0xFF7D0B14))
            drawCircle(Brush.radialGradient(gem, star.center - Offset(0.5f, 0.6f), 2.5f), 1.55f, star.center)
            drawCircle(Color(0xFF7A4B04), 1.55f, star.center, style = line(0.35f))
            drawCircle(Color.White.copy(alpha = 0.85f), 0.42f, Offset(11.5f, 12.35f))
        }
        EveTier.Crystal -> {
            drawPath(star.litFacets[1], Color(0x73FFC9E6))
            drawPath(star.shadeFacets[3], Color(0x80B6FFF0))
            drawPath(star.litFacets[4], Color(0x73FFF0B3))
            drawPath(FiveInset.outline, Color.White.copy(alpha = 0.3f))
            drawPath(FiveInset.outline, Color.White.copy(alpha = 0.9f), style = line(0.35f))
            rays(star.tips + star.valleys, Color.White.copy(alpha = 0.85f), 0.35f)
        }
        EveTier.Guiding -> Unit
    }
    drawPath(star.outline, colors.edge, style = line(0.75f))
    if (tier == EveTier.Guiding) {
        rays(star.tips, Color.White.copy(alpha = 0.8f), 0.3f)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xE6FFF8D8), Color(0x00FFF2B0)), star.center, 2.6f), 2.6f, star.center)
        drawCircle(Color.White, 0.85f, star.center)
    }
}
