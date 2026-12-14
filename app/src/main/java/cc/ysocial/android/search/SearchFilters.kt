package cc.ysocial.android.search

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.Saver
import cc.ysocial.shared.api.PostSearchFilters
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.time.Instant

/**
 * What a post search is narrowed to. Days are midnight UTC in milliseconds, as the date picker
 * gives them, and mean that day in the phone's time zone; [to] is included.
 */
data class SearchFilters(
    val from: Long? = null,
    val to: Long? = null,
    val user: String = "",
    val oldestFirst: Boolean = false,
) {
    val count: Int get() = listOf(from != null, to != null, user.isNotEmpty(), oldestFirst).count { it }

    /** Whether these find posts on their own, without any text. */
    val narrowsPosts: Boolean get() = from != null || to != null || user.isNotEmpty()

    fun forApi(zone: TimeZone = TimeZone.getDefault()) = PostSearchFilters(
        from = from?.let { startOfDay(it, 0, zone) },
        to = to?.let { startOfDay(it, 1, zone) },
        user = user.ifEmpty { null },
        oldestFirst = oldestFirst,
    )

    /** When the picked day, plus [daysLater], starts in [zone], as ISO 8601. */
    private fun startOfDay(day: Long, daysLater: Int, zone: TimeZone): String {
        val picked = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = day }
        val local = Calendar.getInstance(zone).apply {
            clear()
            set(picked.get(Calendar.YEAR), picked.get(Calendar.MONTH), picked.get(Calendar.DAY_OF_MONTH) + daysLater)
        }
        return Instant.fromEpochMilliseconds(local.timeInMillis).toString()
    }

    companion object {
        /** A handle as typed, without `@` and in lowercase. */
        fun normalizeUser(value: String): String = value.trim().removePrefix("@").lowercase()

        /** A picked day in the phone's language, e.g. "14 Dec 2026". */
        fun formatDay(day: Long): String =
            DateFormat.getDateInstance(DateFormat.MEDIUM).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(day))

        val Saver: Saver<SearchFilters, Any> = listSaver(
            save = { listOf(it.from ?: -1L, it.to ?: -1L, it.user, it.oldestFirst) },
            restore = { SearchFilters((it[0] as Long).takeIf { day -> day >= 0 }, (it[1] as Long).takeIf { day -> day >= 0 }, it[2] as String, it[3] as Boolean) },
        )
    }
}
