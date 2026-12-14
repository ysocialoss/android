package cc.ysocial.android.advent

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.EveStarArt
import cc.ysocial.android.ui.components.EveTier
import cc.ysocial.shared.contract.AdventDay
import com.composables.icons.lucide.R as LucideR
import kotlin.math.abs

internal enum class DoorState { Locked, Today, Opened, Missed }

internal fun doorState(day: Int, today: AdventDate, opened: Set<Int>): DoorState = when {
    day in opened -> DoorState.Opened
    today.month != 12 || day > today.day -> DoorState.Locked
    day == today.day -> DoorState.Today
    else -> DoorState.Missed
}

/** The doors with something behind them that stays. */
internal val BigDoors = listOf(AdventDay.SNOW, AdventDay.BADGE, AdventDay.FRAME, AdventDay.EVE)

internal val DoorRed = Color(0xFFC62F3B)
internal val DoorGold = Color(0xFFE6B65A)
internal val DoorGreen = Color(0xFF10B981)
internal val DoorRose = Color(0xFFF43F5E)
private val DoorSeal = Color(0xFF9B1D2C)
private val DoorKnob = Color(0xFFF3D58C)

/** When a door does what, in seconds since it was tapped: it shakes, the ribbon comes off, it swings open. */
internal const val UNTIE = 0.55f
internal const val SWING = 1f
private const val SWING_FOR = 1.1f
internal const val DOOR_OPEN = SWING + SWING_FOR
private val SwingEasing = CubicBezierEasing(0.22f, 0.9f, 0.25f, 1f)
private val EaseIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** How far something that starts at [from] and takes [lasting] seconds is, from 0 to 1. */
private fun part(time: Float, from: Float, lasting: Float, easing: Easing = LinearEasing) =
    easing.transform(((time - from) / lasting).coerceIn(0f, 1f))

/** [at] from 0 to 1 along [values], spread evenly. */
private fun along(at: Float, vararg values: Float): Float {
    val place = at.coerceIn(0f, 1f) * (values.size - 1)
    val index = place.toInt().coerceAtMost(values.size - 2)
    return values[index] + (values[index + 1] - values[index]) * (place - index)
}

internal class DoorSize(val ribbon: Dp, val seal: Dp, val text: TextUnit, val knob: Dp)

internal val SmallDoor = DoorSize(12.dp, 40.dp, 18.sp, 6.dp)
internal val BigDoor = DoorSize(16.dp, 80.dp, 36.sp, 8.dp)
internal val StageDoor = DoorSize(32.dp, 144.dp, 60.sp, 12.dp)

/** One door of the calendar. [opening] plays it opening, then calls [onOpened]; [poke] changes when it was tapped for nothing. */
@Composable
internal fun Door(
    day: Int,
    weekday: String,
    state: DoorState,
    label: String,
    opening: Boolean,
    /** Its place is empty: it's being shown large. */
    lifted: Boolean,
    poke: Int,
    /** The star that was earned, behind the last door. */
    star: EveTier?,
    onClick: () -> Unit,
    onOpened: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(poke) {
        if (poke == 0) return@LaunchedEffect
        shake.snapTo(0f)
        shake.animateTo(1f, tween(400, easing = EaseInOut))
        shake.snapTo(0f)
    }
    // Today's door moves a little now and then, so it's found.
    val nudge = if (state == DoorState.Today && !opening && !lifted) {
        rememberInfiniteTransition(label = "nudge").animateFloat(
            0f, 0f,
            infiniteRepeatable(
                keyframes {
                    durationMillis = 4000
                    0f at 0
                    0f at 3280
                    -1f at 3440
                    1f at 3600
                    -0.5f at 3760
                    0f at 4000
                },
            ),
            label = "nudge",
        )
    } else {
        null
    }
    val time = remember(opening) { Animatable(0f) }
    LaunchedEffect(opening) {
        if (!opening) return@LaunchedEffect
        time.animateTo(DOOR_OPEN, tween((DOOR_OPEN * 1000).toInt(), easing = LinearEasing))
        onOpened()
    }
    val shape = RoundedCornerShape(12.dp)
    val outline = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    Box(
        modifier
            .graphicsLayer {
                val nudged = nudge?.value ?: 0f
                val shaken = shake.value
                rotationZ = nudged * 3 + along(shaken, 0f, -2f, 2f, -1f, 1f, 0f)
                translationX = along(shaken, 0f, -3f, 3f, -2f, 2f, 0f).dp.toPx()
                val scale = 1 + 0.03f * abs(nudged)
                scaleX = scale
                scaleY = scale
            }
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        if (lifted) {
            Canvas(Modifier.fillMaxSize()) {
                val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                drawRoundRect(outline, cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(2.dp.toPx(), pathEffect = dashes))
            }
            return@Box
        }
        DoorFace(day, weekday, if (opening) DoorState.Opened else state, star, Modifier.clip(shape).clearAndSetSemantics {})
        if (opening) RevealLight({ time.value }, Modifier.clip(shape))
        if (opening || state == DoorState.Today) {
            GiftDoors(day, if (day in BigDoors) BigDoor else SmallDoor, { time.value }, 12.dp, Modifier.clearAndSetSemantics {})
        }
    }
}

@Composable
private fun BoxScope.DoorFace(day: Int, weekday: String, state: DoorState, star: EveTier?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val big = day in BigDoors
    val eve = day == ADVENT_DOORS
    val background = when (state) {
        DoorState.Opened -> if (dark) colors.surfaceVariant else colors.background
        DoorState.Missed -> colors.surfaceVariant.copy(alpha = 0.35f)
        else -> colors.surfaceVariant.copy(alpha = 0.65f)
    }
    val content = when (state) {
        DoorState.Opened -> colors.onSurface
        DoorState.Missed -> colors.onSurfaceVariant.copy(alpha = 0.5f)
        else -> colors.onSurfaceVariant
    }
    val ring = when {
        big -> if (eve) DoorRed.copy(alpha = 0.25f) else DoorGold.copy(alpha = 0.45f)
        state == DoorState.Opened -> colors.onSurface.copy(alpha = 0.1f)
        else -> Color.Transparent
    }
    val struck = if (state == DoorState.Missed) TextDecoration.LineThrough else null
    Box(modifier.matchParentSize().background(background).border(1.dp, ring, RoundedCornerShape(12.dp))) {
        if (eve) EveSparkles(if (dark) Color(0xB3FDA4AF) else DoorRed.copy(alpha = 0.5f))
        if (eve && state == DoorState.Opened && star != null) EveStarArt(star, Modifier.align(Alignment.TopEnd).padding(10.dp).size(34.dp))
        if (big) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$day",
                    color = content,
                    fontSize = if (eve) 60.sp else 48.sp,
                    lineHeight = if (eve) 64.sp else 52.sp,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = struck,
                )
                if (eve) Text(stringResource(R.string.advent_eve), color = content, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            Text(
                "$day",
                color = content,
                fontSize = 20.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = struck,
                modifier = Modifier.padding(10.dp),
            )
            Text(weekday, color = content, fontSize = 11.sp, lineHeight = 13.sp, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(10.dp)) { StateMark(state, content) }
    }
}

@Composable
private fun StateMark(state: DoorState, content: Color) {
    when (state) {
        DoorState.Opened -> Box(Modifier.size(16.dp).background(DoorGreen, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(11.dp), tint = Color.White)
        }
        DoorState.Missed -> Box(Modifier.size(16.dp).background(DoorRose.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(LucideR.drawable.lucide_ic_x), null, Modifier.size(11.dp), tint = DoorRose)
        }
        else -> Icon(painterResource(LucideR.drawable.lucide_ic_lock), null, Modifier.size(14.dp), tint = content.copy(alpha = 0.6f))
    }
}

private val EveSparks = listOf(
    Triple(0.14f, 0.28f, 0f), Triple(0.82f, 0.22f, 0.6f), Triple(0.72f, 0.74f, 1.1f), Triple(0.24f, 0.7f, 0.3f),
    Triple(0.9f, 0.52f, 1.5f), Triple(0.08f, 0.5f, 0.9f), Triple(0.5f, 0.12f, 1.3f),
)

@Composable
private fun EveSparkles(color: Color) {
    val time = twinkleClock()
    Canvas(Modifier.fillMaxSize()) {
        val now = time()
        EveSparks.forEach { (x, y, delay) ->
            val strength = twinkle(now, delay)
            drawCircle(color, 2.dp.toPx() * (0.6f + 0.55f * strength), Offset(size.width * x, size.height * y), alpha = 0.4f + 0.6f * strength)
        }
    }
}

/** Two red doors tied up with a gold ribbon. [time] is how many seconds they've been opening. */
@Composable
internal fun BoxScope.GiftDoors(day: Int, size: DoorSize, time: () -> Float, corner: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.matchParentSize().graphicsLayer {
            val wound = part(time(), 0f, 0.8f)
            if (wound < 1) {
                val scale = along(wound, 1f, 1.08f, 0.95f, 1.06f, 0.98f, 1f)
                scaleX = scale
                scaleY = scale
                rotationZ = along(wound, 0f, -3f, 3f, -2f, 1.5f, 0f)
            }
        },
    ) {
        DoorLeaf(left = true, size, time, corner, Modifier.align(Alignment.CenterStart))
        DoorLeaf(left = false, size, time, corner, Modifier.align(Alignment.CenterEnd))
        val untied = { part(time(), UNTIE, 0.4f, EaseIn) }
        Box(Modifier.align(Alignment.Center).fillMaxHeight().width(size.ribbon).graphicsLayer { scaleY = 1 - untied() }.background(DoorGold))
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(size.ribbon).graphicsLayer { scaleX = 1 - untied() }.background(DoorGold))
        Box(
            Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val gone = part(time(), UNTIE - 0.05f, 0.6f)
                    val scale = if (gone < 0.45f) 1 + 0.35f * gone / 0.45f else 1.35f * (1 - EaseIn.transform((gone - 0.45f) / 0.55f))
                    scaleX = scale
                    scaleY = scale
                    rotationZ = if (gone < 0.45f) -12 * gone / 0.45f else -12 + 62 * (gone - 0.45f) / 0.55f
                    alpha = if (gone < 0.45f) 1f else 1 - (gone - 0.45f) / 0.55f
                }
                .size(size.seal)
                .background(DoorSeal, CircleShape)
                .border(2.dp, DoorGold, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("$day", color = Color.White, fontSize = size.text, lineHeight = size.text, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun DoorLeaf(left: Boolean, size: DoorSize, time: () -> Float, corner: Dp, modifier: Modifier) {
    val shape = if (left) RoundedCornerShape(topStart = corner, bottomStart = corner) else RoundedCornerShape(topEnd = corner, bottomEnd = corner)
    Box(
        modifier
            .fillMaxHeight()
            .fillMaxWidth(0.5f)
            .graphicsLayer {
                val swung = part(time(), SWING, SWING_FOR, SwingEasing)
                transformOrigin = TransformOrigin(if (left) 0f else 1f, 0.5f)
                cameraDistance = 12f
                rotationY = (if (left) -120 else 120) * swung
                // Seen from behind they'd be in the way.
                alpha = if (swung > 0.75f) 0f else 1 - swung / 0.75f * 0.25f
            }
            .clip(shape)
            .background(DoorRed),
    ) {
        Box(Modifier.align(if (left) Alignment.CenterEnd else Alignment.CenterStart).fillMaxHeight().width(1.dp).background(Color.Black.copy(alpha = 0.2f)))
        Box(
            Modifier
                .align(if (left) Alignment.CenterEnd else Alignment.CenterStart)
                .offset(x = if (left) -size.ribbon else size.ribbon)
                .size(size.knob)
                .background(DoorKnob, CircleShape),
        )
    }
}

/** Light that falls out of an opening door. */
@Composable
internal fun BoxScope.RevealLight(time: () -> Float, modifier: Modifier = Modifier) {
    Canvas(modifier.matchParentSize()) {
        val now = time()
        if (now < SWING) return@Canvas
        val rays = part(now, SWING, 2f)
        val strength = along(rays, 0f, 0.9f, 0.6f, 0f)
        if (strength > 0) {
            rotate(110 * rays) {
                val reach = size.maxDimension * 1.6f
                repeat(12) { ray ->
                    drawArc(Color(0xFFF6CD6E), ray * 30f, 7f, useCenter = true, topLeft = center - Offset(reach, reach), size = Size(reach * 2, reach * 2), alpha = 0.55f * strength)
                }
            }
        }
        val glow = part(now, SWING + 0.05f, 1.4f)
        val glowing = along(glow, 0f, 1f, 0f)
        if (glowing > 0) {
            val light = listOf(Color(0xF2FFF0BE), Color(0x8CF6C451), Color.Transparent)
            drawRect(Brush.radialGradient(light, center, size.maxDimension * (0.2f + 0.8f * glow)), alpha = glowing)
        }
        val sheen = part(now, SWING + 0.85f, 0.9f, EaseInOut)
        if (sheen > 0 && sheen < 1) {
            val width = size.width / 3
            val from = -1.5f * width + 5.7f * width * sheen
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.6f), Color.Transparent), from, from + width))
        }
    }
}
