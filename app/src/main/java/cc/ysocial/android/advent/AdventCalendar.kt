package cc.ysocial.android.advent

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import cc.ysocial.android.R
import cc.ysocial.android.celebrations.Snow
import cc.ysocial.android.celebrations.animationsOff
import cc.ysocial.android.post.interactionErrorMessage
import cc.ysocial.android.settings.SettingsError
import cc.ysocial.android.settings.SettingsPage
import cc.ysocial.android.ui.components.EveTier
import cc.ysocial.shared.contract.AdventDay
import cc.ysocial.shared.contract.SessionUser
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where a door is: the column and row it starts in, and how many it takes. */
private class Place(val column: Int, val row: Int, val columns: Int = 1, val rows: Int = 1)

// Four columns; the countdown takes the first row.
private val Places = mapOf(
    1 to Place(0, 1, 2, 2), 2 to Place(2, 1), 3 to Place(3, 1), 4 to Place(2, 2), 5 to Place(3, 2),
    6 to Place(0, 3), 7 to Place(1, 3, 2, 2), 8 to Place(3, 3), 9 to Place(0, 4), 10 to Place(3, 4),
    11 to Place(0, 5), 12 to Place(1, 5), 13 to Place(2, 5, 2), 14 to Place(0, 6, 2, 2), 15 to Place(2, 6),
    16 to Place(3, 6), 17 to Place(2, 7), 18 to Place(3, 7), 19 to Place(0, 8), 20 to Place(1, 8),
    21 to Place(2, 8, 2), 22 to Place(0, 9, 2), 23 to Place(2, 9, 2), 24 to Place(0, 10, 4, 2),
)
private const val ROWS = 12
private val RowHeight = 76.dp
private val Gap = 8.dp

private const val STAGE_GROW = 0.7f
private const val STREAK_LINGER_MS = 12_000L
private val GrowEasing = CubicBezierEasing(0.34f, 1.25f, 0.64f, 1f)

/** The Advent calendar over the whole app. */
@Composable
fun AdventCalendarOverlay(advent: AdventController, viewer: SessionUser?, onStarEarned: () -> Unit) {
    val visible = advent.calendarOpen && advent.available && viewer != null
    AnimatedVisibility(visible = visible, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
        BackHandler(onBack = advent::closeCalendar)
        if (viewer != null) AdventCalendar(advent, viewer, onStarEarned)
    }
}

/** A big door shown large: which, and where its place in the calendar is. */
private class Stage(val day: Int, val from: Rect)

@Composable
private fun AdventCalendar(advent: AdventController, viewer: SessionUser, onStarEarned: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val still = animationsOff()
    val confetti = remember { Confetti() }
    var now by remember { mutableLongStateOf(advent.nowMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = advent.nowMillis()
            delay(1000 - now % 1000)
        }
    }
    val today = remember(now / 1000) { advent.today() }
    val opened = advent.opened
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val doors = remember { HashMap<Int, LayoutCoordinates>() }
    // The door that's opening, and the one that's shown large.
    var opening by remember { mutableStateOf<Int?>(null) }
    var stage by remember { mutableStateOf<Stage?>(null) }
    var poked by remember { mutableStateOf(0 to 0) }
    // The progress shown at the top, until a while after a door was opened.
    var streak by remember { mutableStateOf(false) }
    var streakEnds by remember { mutableIntStateOf(0) }
    LaunchedEffect(streakEnds) {
        if (streakEnds == 0) return@LaunchedEffect
        delay(STREAK_LINGER_MS)
        streak = false
    }
    val stuck = stringResource(R.string.advent_stuck)
    var failed by remember { mutableStateOf<ApiError?>(null) }
    failed?.let {
        val why = if (it.code == "advent_door_closed") "" else interactionErrorMessage(it)
        LaunchedEffect(it) {
            Toast.makeText(context, if (why.isEmpty()) "$stuck." else "$stuck. $why", Toast.LENGTH_LONG).show()
            failed = null
        }
    }
    fun poke(day: Int) {
        poked = day to poked.second + 1
    }
    fun landed() {
        opening = null
        stage = null
        streakEnds++
    }
    fun press(day: Int, state: DoorState) {
        if (opening != null) return
        if (state != DoorState.Today) return poke(day)
        streak = true
        opening = day
        scope.launch {
            try {
                advent.open(today.year, day)
                if (day == AdventDay.EVE) onStarEarned()
            } catch (e: ApiError) {
                landed()
                poke(day)
                failed = e
            }
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val from = root?.let { root -> doors[day]?.takeIf { it.isAttached }?.let { root.localBoundingBoxOf(it, clipBounds = false) } }
        if (from != null && day in BigDoors) {
            stage = Stage(day, from)
        } else if (from != null && !still) {
            scope.launch {
                delay(((SWING + 0.05f) * 1000).toLong())
                if (opening == day) confetti.throwFrom(from.center)
            }
        }
    }
    val counted = opened.orEmpty() - setOfNotNull(opening)
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it }) {
        SettingsPage(title = stringResource(R.string.advent_calendar), onBack = advent::closeCalendar) {
            val error = advent.loadError
            if (opened == null && error != null) {
                SettingsError(interactionErrorMessage(error), onRetry = advent::load)
            } else {
                BoxWithConstraints(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 24.dp).navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val width = maxWidth.coerceAtMost(520.dp)
                    val column = (width - Gap * 3) / 4
                    Box(Modifier.size(width, RowHeight * ROWS + Gap * (ROWS - 1))) {
                        Countdown(advent, today, now, Modifier.fillMaxWidth().height(RowHeight))
                        val star = advent.rewards?.firstOrNull { it.year == today.year && it.day == AdventDay.EVE }?.doorsOpened?.let(EveTier::of)
                        val weekdays = remember(today.year) { weekdays(advent, today.year) }
                        Places.forEach { (day, place) ->
                            // Locked until it's known which are open.
                            val state = if (opened == null) DoorState.Locked else doorState(day, today, opened)
                            Door(
                                day = day,
                                weekday = weekdays[day - 1],
                                state = state,
                                label = doorLabel(day, state, today),
                                opening = opening == day && stage == null,
                                lifted = stage?.day == day,
                                poke = if (poked.first == day) poked.second else 0,
                                star = star,
                                onClick = { if (opened != null) press(day, state) },
                                onOpened = ::landed,
                                modifier = Modifier
                                    .zIndex(if (opening == day) 1f else 0f)
                                    .offset((column + Gap) * place.column, (RowHeight + Gap) * place.row)
                                    .size(column * place.columns + Gap * (place.columns - 1), RowHeight * place.rows + Gap * (place.rows - 1))
                                    .onGloballyPositioned { doors[day] = it },
                            )
                        }
                    }
                }
            }
        }
        Snow(Modifier.matchParentSize())
        stage?.let { shown ->
            BigStage(
                stage = shown,
                year = today.year,
                advent = advent,
                viewer = viewer,
                confetti = confetti,
                onDone = {
                    landed()
                    poke(shown.day)
                },
            )
        }
        confetti.ConfettiLayer()
        AnimatedVisibility(
            // Not over what was behind a big door.
            streak && stage == null,
            enter = slideInVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) { -it * 2 } + fadeIn(),
            exit = slideOutVertically { -it * 2 } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp),
        ) { Streak(today, counted) }
    }
}

private fun weekdays(advent: AdventController, year: Int): List<String> {
    val format = SimpleDateFormat("EEE", Locale.getDefault()).apply { timeZone = Berlin }
    return (1..ADVENT_DOORS).map { format.format(Date(advent.startOf(year, it) + 12 * 3_600_000L)) }
}

@Composable
private fun doorLabel(day: Int, state: DoorState, today: AdventDate): String = when (state) {
    DoorState.Today -> stringResource(R.string.advent_open_door, day)
    DoorState.Opened -> stringResource(R.string.advent_door_opened, day)
    DoorState.Missed -> stringResource(R.string.advent_door_missed, day)
    DoorState.Locked -> {
        val wait = day - today.day
        if (wait == 1) stringResource(R.string.advent_door_tomorrow, day) else stringResource(R.string.advent_door_in, day, wait)
    }
}

@Composable
private fun Countdown(advent: AdventController, today: AdventDate, now: Long, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val before = today.month != 12
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant.copy(alpha = 0.65f)).padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!before && today.day >= ADVENT_DOORS) {
            Text(
                stringResource(if (today.day == ADVENT_DOORS) R.string.advent_is_eve else R.string.advent_merry),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
        } else {
            val left = ((advent.startOf(today.year, if (before) 1 else today.day + 1) - now) / 1000).coerceAtLeast(0)
            val days = left / 86_400
            val parts = listOf(days to "d", left / 3600 % 24 to "h", left / 60 % 60 to "m", left % 60 to "s").drop(if (days > 0) 0 else 1)
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (before) R.string.advent_first_in else R.string.advent_next_in), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    parts.forEach { (value, unit) ->
                        Text(
                            if (unit == "d") "$value" else value.toString().padStart(2, '0'),
                            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.alignByBaseline(),
                        )
                        Text(unit, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.alignByBaseline().offset(x = (-6).dp))
                    }
                }
            }
        }
        GiftArt(Modifier.size(64.dp).graphicsLayer { rotationZ = -3f })
    }
}

/** How far it is to the next big door. */
@Composable
private fun Streak(today: AdventDate, opened: Set<Int>) {
    val day = if (today.month == 12) today.day else 0
    val next = BigDoors.firstOrNull { it > day || it == day && it !in opened }
    val previous = if (next == null) 0 else (listOf(0) + BigDoors).last { it < next }
    val todayLeft = if (next != null && day in (previous + 1)..next && day !in opened) 1 else 0
    val left = if (next == null) 0 else (next - day).coerceAtLeast(0) + todayLeft
    val ready = next != null && next == day && left == 1
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp,
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (next != null && !ready) Text("$left", fontSize = 24.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline())
                Text(
                    when {
                        next == null -> stringResource(R.string.advent_all_open)
                        ready -> stringResource(R.string.advent_big_ready)
                        else -> pluralStringResource(R.plurals.advent_until_big, left, next)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            if (next != null) {
                Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (door in previous + 1 until next) {
                        val color = when (doorState(door, today, opened)) {
                            DoorState.Opened -> DoorGreen
                            DoorState.Missed -> DoorRose.copy(alpha = 0.4f)
                            DoorState.Today -> DoorRed
                            DoorState.Locked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                        }
                        Box(Modifier.size(8.dp).background(color, CircleShape))
                    }
                    Icon(painterResource(LucideR.drawable.lucide_ic_star), null, Modifier.size(14.dp), tint = DoorGold)
                }
            }
        }
    }
}

/** A big door, grown to fill the screen, with what's behind it. */
@Composable
private fun BigStage(stage: Stage, year: Int, advent: AdventController, viewer: SessionUser, confetti: Confetti, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val still = animationsOff()
    val eve = stage.day == AdventDay.EVE
    val grown = remember { Animatable(0f) }
    val time = remember { Animatable(0f) }
    val content = remember { Animatable(0f) }
    var root by remember { mutableStateOf(Offset.Zero) }
    var closing by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                content.animateTo(0f, tween(150))
                grown.animateTo(0f, tween(550, easing = CubicBezierEasing(0.6f, 0f, 0.3f, 1f)))
                onDone()
            }
        }
    }
    BackHandler(onBack = close)
    LaunchedEffect(Unit) {
        grown.animateTo(1f, tween((STAGE_GROW * 1000).toInt(), easing = GrowEasing))
        launch { time.animateTo(DOOR_OPEN + 1, tween(((DOOR_OPEN + 1) * 1000).toInt(), easing = LinearEasing)) }
        if (!still) delay((SWING * 1000).toLong())
        if (!still && !eve) confetti.throwFrom(root, big = true)
        if (!still) delay(400)
        content.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
    }
    val applyFailed = stringResource(R.string.advent_apply_failed)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = grown.value.coerceIn(0f, 1f) }
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f))
            // Nothing behind it can be tapped.
            .clickable(interactionSource = null, indication = null) {},
    )
    Box(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(10.dp)
            .onGloballyPositioned { root = it.parentLayoutCoordinates?.let { parent -> parent.localPositionOf(it, Offset(it.size.width / 2f, it.size.height / 2f)) } ?: Offset.Zero },
    ) {
        Box(
            Modifier
                .layout { measurable, constraints ->
                    // From the door's place to the whole screen, past it a little on the way.
                    val inset = 10.dp.toPx()
                    val top = root.y - constraints.maxHeight / 2f
                    val full = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                    val at = lerp(stage.from.translate(-inset, -top), full, grown.value)
                    val placeable = measurable.measure(Constraints.fixed(at.width.roundToInt().coerceAtLeast(0), at.height.roundToInt().coerceAtLeast(0)))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(at.left.roundToInt(), at.top.roundToInt()) }
                }
                .clip(RoundedCornerShape(12.dp + 16.dp * grown.value.coerceIn(0f, 1f)))
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), RoundedCornerShape(12.dp + 16.dp * grown.value.coerceIn(0f, 1f))),
        ) {
            BoxWithConstraints(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = content.value.coerceIn(0f, 1f)
                    val scale = 0.92f + 0.08f * content.value
                    scaleX = scale
                    scaleY = scale
                },
                contentAlignment = Alignment.Center,
            ) {
                // Not while the door is small: it would be squeezed.
                if (grown.value > 0.95f || content.value > 0f) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(Modifier.widthIn(max = 440.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (eve) {
                                EveReveal(advent.opened.orEmpty(), started = content.value > 0.5f, viewer, confetti, center = { root })
                            } else {
                                RewardPreview(stage.day, viewer)
                                Text(
                                    when (stage.day) {
                                        AdventDay.SNOW -> stringResource(R.string.advent_reward_snow)
                                        AdventDay.BADGE -> stringResource(R.string.advent_reward_badge, year)
                                        else -> stringResource(R.string.advent_reward_frame)
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 20.dp),
                                )
                                Text(
                                    stringResource(
                                        when (stage.day) {
                                            AdventDay.SNOW -> R.string.advent_reward_snow_body
                                            AdventDay.BADGE -> R.string.advent_reward_badge_body
                                            else -> R.string.advent_reward_frame_body
                                        },
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                            Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (eve) {
                                    Button(onClick = close, enabled = !closing, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.advent_wonderful)) }
                                } else {
                                    OutlinedButton(onClick = close, enabled = !closing && !applying, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.advent_keep)) }
                                    Button(
                                        onClick = {
                                            applying = true
                                            scope.launch {
                                                val reward = advent.rewards?.firstOrNull { it.year == year && it.day == stage.day }
                                                val shown = reward != null && advent.show(reward, true)
                                                applying = false
                                                if (shown) close() else Toast.makeText(context, applyFailed, Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        enabled = !closing && !applying,
                                        modifier = Modifier.weight(1f),
                                    ) { Text(stringResource(R.string.advent_apply)) }
                                }
                            }
                        }
                    }
                }
            }
            if (!closing && time.value < DOOR_OPEN + 1) {
                RevealLight({ time.value })
                GiftDoors(stage.day, StageDoor, { time.value }, 20.dp, Modifier.clearAndSetSemantics {})
            }
        }
    }
}
