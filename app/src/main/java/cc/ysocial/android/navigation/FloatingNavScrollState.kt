package cc.ysocial.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import cc.ysocial.android.post.delta

/**
 * Tracks scrolling in the content below it, like the web's useScrolledDown: the bar goes compact
 * after scrolling down past 64dp and grows back as soon as the user scrolls up 10dp.
 */
class FloatingNavScrollState(private val compactAfterPx: Float, private val directionStepPx: Float) {
    var compact by mutableStateOf(false)
        private set
    private var scrolled by mutableFloatStateOf(0f)
    private var travel = 0f

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val delta = -consumed.y // positive when content moves up (scrolling down)
            if (delta == 0f) return Offset.Zero
            scrolled = (scrolled + delta).coerceAtLeast(0f)
            if (scrolled < compactAfterPx) {
                travel = 0f
                compact = false
                return Offset.Zero
            }
            travel = if (travel != 0f && (delta > 0) == (travel > 0)) travel + delta else delta
            if (travel > directionStepPx) compact = true
            else if (travel < -directionStepPx) compact = false
            return Offset.Zero
        }
    }

    /** Called when switching screens: each screen starts with the full-size bar. */
    fun reset() {
        scrolled = 0f
        travel = 0f
        compact = false
    }
}

@Composable
fun rememberFloatingNavScrollState(): FloatingNavScrollState {
    val density = LocalDensity.current
    return remember(density) {
        with(density) { FloatingNavScrollState(64.dp.toPx(), 10.dp.toPx()) }
    }
}
