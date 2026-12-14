package cc.ysocial.android.settings

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.ColumnScope

/**
 * Settings and its section pages, layered over the app. Each page slides in from the right and
 * supports predictive back: while the back gesture is held the top page shrinks, rounds its
 * corners and shifts with the swipe, showing what's behind it.
 */
@Composable
fun SettingsOverlay(
    visible: Boolean,
    onClose: () -> Unit,
    appearance: AppearanceSettings,
    onSignOut: (() -> Unit)? = null,
    sectionContent: @Composable ColumnScope.(SettingsSection) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    // Kept after closing so the section page still has content while it slides out.
    var lastSection by remember { mutableStateOf(SettingsSection.Account) }

    // One progress per layer: the gesture only ever transforms the page on top, and that page
    // keeps its shape while it slides out. Each resets when it's shown again.
    val settingsBack = remember { Animatable(0f) }
    val sectionBack = remember { Animatable(0f) }
    var backFromLeft by remember { mutableStateOf(true) }
    LaunchedEffect(visible) {
        if (visible) settingsBack.snapTo(0f) else section = null
    }
    PredictiveBackHandler(enabled = visible) { events ->
        val closingSection = section != null
        val progress = if (closingSection) sectionBack else settingsBack
        try {
            events.collect { event ->
                backFromLeft = event.swipeEdge == BackEventCompat.EDGE_LEFT
                progress.snapTo(event.progress)
            }
            if (closingSection) section = null else onClose()
        } catch (cancelled: CancellationException) {
            scope.launch { progress.animateTo(0f) }
            throw cancelled
        }
    }
    fun Modifier.predictiveBack(progress: Animatable<Float, *>) = graphicsLayer {
        // Only read while drawing, so the gesture doesn't recompose anything.
        val p = progress.value
        val scale = 1f - 0.1f * p
        scaleX = scale
        scaleY = scale
        translationX = (if (backFromLeft) 1f else -1f) * p * size.width * 0.05f
        shape = RoundedCornerShape(32.dp * p)
        clip = p > 0f
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally { it },
        exit = slideOutHorizontally { it },
    ) {
        SettingsScreen(
            onClose = onClose,
            onSignOut = onSignOut,
            onSectionClick = {
                scope.launch { sectionBack.snapTo(0f) }
                lastSection = it
                section = it
            },
            modifier = Modifier.predictiveBack(settingsBack),
        )
    }
    AnimatedVisibility(
        visible = visible && section != null,
        enter = slideInHorizontally { it },
        exit = slideOutHorizontally { it },
    ) {
        SettingsSectionScreen(
            section = section ?: lastSection,
            appearance = appearance,
            onBack = { section = null },
            modifier = Modifier.predictiveBack(sectionBack),
            content = sectionContent,
        )
    }
}
