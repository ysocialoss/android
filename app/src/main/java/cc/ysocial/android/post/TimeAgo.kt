package cc.ysocial.android.post

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R

internal const val MINUTE = 60_000L
internal const val HOUR = 60 * MINUTE
internal const val DAY = 24 * HOUR

/** Same buckets as the web's timeAgo: "now", "5 minutes ago", "an hour ago", "3 days ago". */
@Composable
fun timeAgo(time: Long, now: Long = System.currentTimeMillis()): String {
    val elapsed = (now - time).coerceAtLeast(0)
    return when {
        elapsed >= DAY -> (elapsed / DAY).toInt().let { pluralStringResource(R.plurals.days_ago, it, it) }
        elapsed >= HOUR -> (elapsed / HOUR).toInt().let { pluralStringResource(R.plurals.hours_ago, it, it) }
        elapsed >= MINUTE -> (elapsed / MINUTE).toInt().let { pluralStringResource(R.plurals.minutes_ago, it, it) }
        else -> stringResource(R.string.just_now)
    }
}
