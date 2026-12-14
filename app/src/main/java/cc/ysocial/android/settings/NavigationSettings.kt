package cc.ysocial.android.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import cc.ysocial.android.navigation.BottomNavTab
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import kotlin.math.roundToInt

private val RowHeight = 60.dp

/** Which shortcuts the navigation has and in what order. [onChange] gets null for the usual ones. */
@Composable
fun NavigationSettingsOverlay(
    visible: Boolean,
    tabs: List<BottomNavTab>,
    custom: Boolean,
    appearance: AppearanceSettings,
    onChange: (List<BottomNavTab>?) -> Unit,
    onClose: () -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
        BackHandler(onBack = onClose)
        SettingsPage(title = stringResource(R.string.navigation_customize), onBack = onClose) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                SettingsNote(stringResource(R.string.navigation_customize_hint))
                SettingsSwitch(
                    title = stringResource(R.string.navigation_show_hidden),
                    description = stringResource(R.string.navigation_show_hidden_body),
                    checked = appearance.showHiddenTabs,
                    onChange = appearance::updateShowHiddenTabs,
                )
                SettingsGroupTitle(stringResource(R.string.navigation_visible))
                if (tabs.isEmpty()) SettingsNote(stringResource(R.string.navigation_none)) else VisibleTabs(tabs, onChange)
                val hidden = BottomNavTab.entries - tabs.toSet()
                if (hidden.isNotEmpty()) {
                    SettingsGroupTitle(stringResource(R.string.nav_hidden))
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        hidden.forEach { tab ->
                            TabRow(tab, muted = true) {
                                IconButton(onClick = { onChange(tabs + tab) }) {
                                    Icon(
                                        painterResource(LucideR.drawable.lucide_ic_eye),
                                        stringResource(R.string.navigation_show, stringResource(tab.label)),
                                        Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { onChange(null) },
                    enabled = custom,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                ) { Text(stringResource(R.string.navigation_reset)) }
            }
        }
    }
}

/** The shortcuts in the bar, dragged by their handles to another place. */
@Composable
private fun VisibleTabs(tabs: List<BottomNavTab>, onChange: (List<BottomNavTab>?) -> Unit) {
    val current by rememberUpdatedState(tabs)
    val change by rememberUpdatedState(onChange)
    val haptics = LocalHapticFeedback.current
    val step = with(LocalDensity.current) { (RowHeight + 6.dp).toPx() }
    var dragged by remember { mutableStateOf<BottomNavTab?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }

    fun move(from: Int, to: Int) {
        if (from !in current.indices || to !in current.indices || from == to) return
        change(current.toMutableList().apply { add(to, removeAt(from)) })
    }

    val from = dragged?.let(tabs::indexOf) ?: -1
    val to = if (from < 0) -1 else (from + (offset / step).roundToInt()).coerceIn(tabs.indices)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tabs.forEachIndexed { index, tab ->
            key(tab) {
                val lifted = tab == dragged
                // The others make room while one is dragged past them.
                val shift = when {
                    from < 0 || lifted -> 0f
                    index in (from + 1)..to -> -step
                    index in to..<from -> step
                    else -> 0f
                }
                val elevation by animateDpAsState(if (lifted) 6.dp else 0.dp, label = "lift")
                val up = stringResource(R.string.navigation_up)
                val down = stringResource(R.string.navigation_down)
                TabRow(
                    tab,
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) offset else shift }
                        .shadow(elevation, RoundedCornerShape(14.dp))
                        .semantics {
                            customActions = listOfNotNull(
                                CustomAccessibilityAction(up) { move(index, index - 1); true }.takeIf { index > 0 },
                                CustomAccessibilityAction(down) { move(index, index + 1); true }.takeIf { index < tabs.lastIndex },
                            )
                        },
                    handle = Modifier.pointerInput(tab, step) {
                        detectDragGestures(
                            onDragStart = {
                                dragged = tab
                                offset = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { event, amount ->
                                event.consume()
                                offset += amount.y
                            },
                            onDragEnd = {
                                val start = current.indexOf(tab)
                                val end = (start + (offset / step).roundToInt()).coerceIn(current.indices)
                                dragged = null
                                offset = 0f
                                move(start, end)
                            },
                            onDragCancel = {
                                dragged = null
                                offset = 0f
                            },
                        )
                    },
                ) {
                    IconButton(onClick = { onChange(tabs - tab) }) {
                        Icon(
                            painterResource(LucideR.drawable.lucide_ic_eye_off),
                            stringResource(R.string.navigation_hide, stringResource(tab.label)),
                            Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabRow(tab: BottomNavTab, modifier: Modifier = Modifier, muted: Boolean = false, handle: Modifier? = null, action: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(RowHeight)
            .background(colors.surfaceContainerHighest, RoundedCornerShape(14.dp))
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (handle != null) {
            Box(handle.size(48.dp, RowHeight), Alignment.Center) {
                Icon(painterResource(LucideR.drawable.lucide_ic_grip_vertical), null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            }
        }
        Icon(
            painterResource(tab.icon),
            null,
            Modifier.padding(start = if (handle == null) 16.dp else 4.dp, end = 14.dp).size(20.dp),
            tint = if (muted) colors.onSurfaceVariant else colors.onSurface,
        )
        Text(
            stringResource(tab.label),
            style = MaterialTheme.typography.bodyLarge,
            color = if (muted) colors.onSurfaceVariant else colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        action()
    }
}
