package cc.ysocial.android.post

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cc.ysocial.android.R
import kotlinx.coroutines.delay

internal const val MINUTE = 60_000L
internal const val HOUR = 60 * MINUTE
internal const val DAY = 24 * HOUR

/** The current time, kept fresh while the screen is visible and caught up when it comes back. */
@Composable
private fun rememberNow(): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(MINUTE / 2)
            }
        }
    }
    return now
}

/** Same buckets as the web's timeAgo: "now", "5 minutes ago", "an hour ago", "3 days ago". */
@Composable
fun timeAgo(time: Long, now: Long = rememberNow()): String {
    val elapsed = (now - time).coerceAtLeast(0)
    return when {
        elapsed >= DAY -> (elapsed / DAY).toInt().let { pluralStringResource(R.plurals.days_ago, it, it) }
        elapsed >= HOUR -> (elapsed / HOUR).toInt().let { pluralStringResource(R.plurals.hours_ago, it, it) }
        elapsed >= MINUTE -> (elapsed / MINUTE).toInt().let { pluralStringResource(R.plurals.minutes_ago, it, it) }
        else -> stringResource(R.string.just_now)
    }
}
