package cc.ysocial.android.advent

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.delay

/** The last door. */
const val ADVENT_DOORS = 24

private class Piece(path: String, val color: Color, val stroke: Float? = null) {
    val path: Path = PathParser().parsePathString(path).toPath()
}

// The box and its lid with the bow, in a 120 by 120 picture.
private val GiftPieces = listOf(
    Piece("M24 56 60 70v34L24 90Z", Color(0xFFECEBF1)),
    Piece("M60 70 96 56v34l-36 14Z", Color(0xFFD5D3DE)),
    Piece("M38.3 61.6 45.7 64.4v34l-7.4-2.9Z", Color(0xFF2FCC6B)),
    Piece("M74.3 64.4 81.7 61.6v34l-7.4 2.9Z", Color(0xFF1F9A4F)),
    Piece("M60 70v34", Color(0x80FFFFFF), 0.8f),
    Piece("M20 50 60 66v8L20 58Z", Color(0xFFF4F3F8)),
    Piece("M60 66 100 50v8L60 74Z", Color(0xFFDDDBE5)),
    Piece("M60 34 100 50 60 66 20 50Z", Color.White),
    Piece("M36.3 56.5 43.7 59.5v8l-7.4-3Z", Color(0xFF38D675)),
    Piece("M76.3 59.5 83.7 56.5v8l-7.4 3Z", Color(0xFF22A457)),
    Piece("M36.3 56.5 43.7 59.5 83.7 43.5 76.3 40.5Z", Color(0xFF4ADE80)),
    Piece("M76.3 59.5 83.7 56.5 43.7 40.5 36.3 43.5Z", Color(0xFF4ADE80)),
    Piece("M60 48C52 34 34 28 34 38c0 7 14 11 26 10Z", Color(0xFF38D675)),
    Piece("M60 48C68 34 86 28 86 38c0 7-14 11-26 10Z", Color(0xFF26B35C)),
    Piece("M58 46C51 37 40 33 39 38", Color(0x73157A3C), 1.4f),
    Piece("M62 46c7-9 18-13 19-8", Color(0x73157A3C), 1.4f),
    Piece("M40 36c2-3 7-2 10 0", Color(0x73FFFFFF), 1.6f),
)

private class Spark(val x: Float, val y: Float, val radius: Float, val delay: Float)

private val Sparks = listOf(
    Spark(14f, 30f, 3.2f, 0f), Spark(104f, 24f, 2.6f, 0.5f), Spark(110f, 78f, 2.2f, 1f),
    Spark(8f, 84f, 2.4f, 0.8f), Spark(92f, 104f, 1.8f, 0.3f), Spark(26f, 110f, 1.6f, 1.3f),
)
private val Dots = listOf(
    Spark(22f, 50f, 1.2f, 0.2f), Spark(100f, 44f, 1.2f, 0.9f), Spark(112f, 98f, 1.2f, 0.6f),
    Spark(6f, 64f, 1.2f, 1.4f), Spark(40f, 18f, 1.2f, 1.1f),
)

private fun sparkle(center: Offset, radius: Float) = Path().apply {
    val waist = radius * 0.18f
    moveTo(center.x, center.y - radius)
    quadraticTo(center.x + waist, center.y - waist, center.x + radius, center.y)
    quadraticTo(center.x + waist, center.y + waist, center.x, center.y + radius)
    quadraticTo(center.x - waist, center.y + waist, center.x - radius, center.y)
    quadraticTo(center.x - waist, center.y - waist, center.x, center.y - radius)
}

/** Goes from 0 to 1 every 1.2 seconds. */
@Composable
internal fun twinkleClock(): () -> Float {
    val transition = rememberInfiniteTransition(label = "twinkle")
    val time = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "twinkle")
    return { time.value }
}

/** Between 0 and 1, for something that starts twinkling [delay] seconds later than others. */
internal fun twinkle(time: Float, delay: Float): Float = 0.5f - 0.5f * cos((time - delay / 1.2f) * 2 * PI).toFloat()

/** A wrapped present with twinkling stars around it. */
@Composable
fun GiftArt(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val time = twinkleClock()
    Canvas(modifier) {
        scale(size.minDimension / 120f, pivot = Offset.Zero) {
            drawOval(Color.Black.copy(alpha = if (dark) 0.45f else 0.15f), Offset(26f, 101f), Size(68f, 14f))
            GiftPieces.forEach { piece ->
                if (piece.stroke == null) drawPath(piece.path, piece.color)
                else drawPath(piece.path, piece.color, style = Stroke(piece.stroke, cap = StrokeCap.Round))
            }
            drawOval(Color(0xFF2FCC6B), Offset(54f, 42.9f), Size(12f, 9.2f))
            drawOval(Color(0x80FFFFFF), Offset(56.4f, 45f), Size(4f, 2.4f))
            val now = time()
            Sparks.forEach {
                val strength = twinkle(now, it.delay)
                drawPath(sparkle(Offset(it.x, it.y), it.radius * (0.6f + 0.55f * strength)), Color(0xFFF5C451), alpha = 0.4f + 0.6f * strength)
            }
            Dots.forEach {
                val strength = twinkle(now, it.delay)
                drawCircle(if (dark) Color.White else Color(0xFFFDA4AF), it.radius * (0.6f + 0.55f * strength), Offset(it.x, it.y), alpha = 0.4f + 0.6f * strength)
            }
        }
    }
}

/** The calendar's gift, floating over the feed until Christmas is over or it's put away. */
@Composable
fun AdventGift(advent: AdventController, modifier: Modifier = Modifier) {
    // Looks at the date again now and then, for a new door at midnight.
    var today by remember { mutableStateOf(advent.today()) }
    LaunchedEffect(advent.giftShown) {
        while (advent.giftShown) {
            today = advent.today()
            delay(30_000)
        }
    }
    var justHidden by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.BottomEnd) {
        AnimatedVisibility(
            advent.giftShown,
            enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), initialScale = 0.5f),
            exit = fadeOut() + scaleOut(targetScale = 0.4f),
        ) {
            val waiting = today.month == 12 && today.day <= ADVENT_DOORS && advent.opened?.contains(today.day) == false
            FloatingGift(
                label = when {
                    waiting -> stringResource(R.string.advent_gift_waiting, today.day)
                    today.day >= ADVENT_DOORS -> stringResource(R.string.advent_gift_merry)
                    else -> stringResource(R.string.advent_gift_tomorrow)
                },
                count = if (waiting) today.day else null,
                onClick = advent::openCalendar,
                onHide = {
                    advent.hideGift(true)
                    justHidden = true
                },
            )
        }
        if (justHidden) {
            LaunchedEffect(Unit) {
                delay(6_000)
                justHidden = false
            }
            Snackbar(
                modifier = Modifier.padding(start = 12.dp),
                shape = MaterialTheme.shapes.medium,
                action = {
                    TextButton(onClick = {
                        advent.hideGift(false)
                        justHidden = false
                    }) { Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.inverseOnSurface, fontWeight = FontWeight.Bold) }
                },
            ) { Text(stringResource(R.string.advent_gift_hidden)) }
        }
    }
}

@Composable
private fun FloatingGift(label: String, count: Int?, onClick: () -> Unit, onHide: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val floating = rememberInfiniteTransition(label = "float")
    val phase by floating.animateFloat(0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "float")
    Box {
        Box(
            Modifier
                .size(84.dp)
                .graphicsLayer {
                    translationY = -4.dp.toPx() * phase
                    rotationZ = -1.5f * phase
                }
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = label },
        ) {
            GiftArt(Modifier.fillMaxSize())
            if (count != null) {
                Box(
                    Modifier
                        .offset(x = 2.dp, y = 6.dp)
                        .size(26.dp)
                        .background(colors.background, CircleShape)
                        .padding(2.dp)
                        .background(Color(0xFFD92D3A), CircleShape)
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) { Text("$count", color = Color.White, fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
        // The small button has room for a finger around it.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 10.dp, y = (-12).dp)
                .size(40.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onHide),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(22.dp).background(colors.background.copy(alpha = 0.85f), CircleShape).border(1.dp, colors.onSurface.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.advent_gift_hide), Modifier.size(13.dp), tint = colors.onSurfaceVariant) }
        }
    }
}
