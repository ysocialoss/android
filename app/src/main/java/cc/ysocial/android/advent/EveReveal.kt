package cc.ysocial.android.advent

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ysocial.android.R
import cc.ysocial.android.celebrations.animationsOff
import cc.ysocial.android.ui.components.EVE_DOORS
import cc.ysocial.android.ui.components.EveStarArt
import cc.ysocial.android.ui.components.EveTier
import cc.ysocial.shared.contract.SessionUser
import kotlin.math.roundToInt

/** Counts the doors that were opened, while the star gets better, then shows it next to the name. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.EveReveal(
    opened: Set<Int>,
    /** Counts once this is true. */
    started: Boolean,
    viewer: SessionUser,
    confetti: Confetti,
    center: () -> Offset,
) {
    val still = animationsOff()
    val doors = opened.count { it <= EVE_DOORS }
    var counted by remember { mutableIntStateOf(if (still) doors else 0) }
    var done by remember { mutableStateOf(still) }
    LaunchedEffect(started, doors) {
        if (still || !started || done) return@LaunchedEffect
        animate(0f, doors.toFloat(), animationSpec = tween(500 + doors * 75, easing = CubicBezierEasing(0.2f, 0.6f, 0.4f, 1f))) { value, _ -> counted = value.roundToInt() }
        done = true
        confetti.throwFrom(center(), big = EveTier.of(doors).min >= EveTier.Gold.min)
    }
    val shown = if (done) doors else counted
    val tier = EveTier.of(shown)
    val colors = MaterialTheme.colorScheme
    AnimatedContent(
        tier,
        transitionSpec = {
            (scaleIn(spring(0.5f, Spring.StiffnessMediumLow), initialScale = 0.4f) + fadeIn()) togetherWith (scaleOut(targetScale = 1.25f) + fadeOut())
        },
        label = "star",
        modifier = Modifier.padding(vertical = 12.dp),
    ) { EveStarArt(it, Modifier.size(112.dp)) }
    Text(stringResource(tier.label), style = MaterialTheme.typography.titleSmall, color = tier.accent, fontWeight = FontWeight.SemiBold)
    Text(
        stringResource(R.string.advent_eve_opened, shown, EVE_DOORS),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 6.dp),
    )
    val explained by animateFloatAsState(if (done) 1f else 0f, label = "explained")
    val missed = EVE_DOORS - doors
    Text(
        (if (missed == 0) stringResource(R.string.advent_eve_none_missed) else pluralStringResource(R.plurals.advent_eve_missed, missed, missed)) +
            " " + stringResource(R.string.advent_eve_earned, stringResource(EveTier.of(doors).label)),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp).alpha(explained),
    )
    // Every door as a dot, lit up as they're counted.
    val lit = opened.filter { it <= EVE_DOORS }.sorted().take(shown).toSet()
    FlowRow(Modifier.padding(top = 16.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (day in 1..EVE_DOORS) {
            val color by animateColorAsState(
                if (day in lit) DoorGreen else if (day in opened) colors.onSurface.copy(alpha = 0.15f) else DoorRose.copy(alpha = 0.35f),
                label = "door",
            )
            Box(Modifier.size(8.dp).background(color, CircleShape))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        EveTier.entries.forEach { step ->
            Column(
                Modifier
                    .weight(1f)
                    .alpha(if (shown >= step.min) 1f else 0.4f)
                    .background(if (step == tier) colors.surfaceVariant else colors.surfaceVariant.copy(alpha = 0f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 2.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EveStarArt(step, Modifier.size(24.dp))
                Text(stringResource(step.label), fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                Text(step.range ?: stringResource(R.string.advent_eve_all, EVE_DOORS), fontSize = 10.sp, lineHeight = 10.sp, color = colors.onSurfaceVariant)
            }
        }
    }
    StarPreview(viewer, EveTier.of(doors), Modifier.padding(top = 20.dp).alpha(explained))
}
