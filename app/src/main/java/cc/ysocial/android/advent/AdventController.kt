package cc.ysocial.android.advent

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import cc.ysocial.android.celebrations.CelebrationsController
import cc.ysocial.shared.api.AdventApi
import cc.ysocial.shared.contract.AdventCosmetic
import cc.ysocial.shared.contract.AdventReward
import cc.ysocial.shared.network.ApiError
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import cc.ysocial.shared.contract.AdventDay
import cc.ysocial.shared.contract.EveStar
import android.content.SharedPreferences
import androidx.core.content.edit

/** The calendar's clock: doors open at midnight in Berlin, wherever the phone is. */
internal val Berlin: TimeZone = TimeZone.getTimeZone("Europe/Berlin")

data class AdventDate(val year: Int, /** 1 to 12. */ val month: Int, val day: Int)

/** The viewer's Advent calendar, and what they got from it. */
class AdventController(
    private val api: AdventApi,
    private val celebrations: CelebrationsController,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
) {
    /** The doors opened this year; null until they're known, or for people who can't have a calendar. */
    var opened by mutableStateOf<Set<Int>?>(null)
        private set

    /** Null until they're known. */
    var rewards by mutableStateOf<List<AdventReward>?>(null)
        private set

    /** Why a reward couldn't be shown or hidden. */
    var error by mutableStateOf<ApiError?>(null)
        private set

    var viewerId by mutableStateOf<String?>(null)
        private set

    /** Why the doors couldn't be read. */
    var loadError by mutableStateOf<ApiError?>(null)
        private set

    /** Whether the calendar is on screen. */
    var calendarOpen by mutableStateOf(false)
        private set

    /** The gift in the feed was put away. The calendar stays in the menu. */
    var giftHidden by mutableStateOf(prefs.getBoolean(GIFT_HIDDEN, false))
        private set

    /** In December, for people who can have a calendar. */
    val available: Boolean get() = viewerId != null && celebrations.today.adventSeason
    val giftShown: Boolean get() = viewerId != null && celebrations.today.giftSeason && !giftHidden

    private var loading: Job? = null

    fun openCalendar() {
        load()
        calendarOpen = true
    }

    fun closeCalendar() {
        calendarOpen = false
    }

    fun hideGift(hidden: Boolean) {
        giftHidden = hidden
        prefs.edit { putBoolean(GIFT_HIDDEN, hidden) }
    }

    fun nowMillis(): Long = celebrations.nowMillis()

    /** When [day] of December begins; the 25th is the day after the last door. */
    fun startOf(year: Int, day: Int): Long =
        Calendar.getInstance(Berlin, Locale.ROOT).apply { clear(); set(year, Calendar.DECEMBER, day) }.timeInMillis

    fun today(): AdventDate {
        val calendar = Calendar.getInstance(Berlin, Locale.ROOT).apply { timeInMillis = nowMillis() }
        return AdventDate(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH))
    }

    /** Who's looking, null if they can't have a calendar. */
    fun viewerChanged(userId: String?) {
        if (userId == viewerId) return
        loading?.cancel()
        viewerId = userId
        opened = null
        rewards = null
        error = null
        loadError = null
        calendarOpen = false
        if (userId != null) load()
    }

    fun load() {
        if (viewerId == null) return
        loading?.cancel()
        loading = scope.launch {
            try {
                // The season may have been read only now.
                val today = today()
                if (today.month == 12) opened = api.year(today.year).opened.toSet()
                rewards = api.rewards()
                loadError = null
            } catch (e: ApiError) {
                loadError = e
            }
        }
    }

    /** Opens today's door. Throws [ApiError] when it isn't its day anymore. */
    suspend fun open(year: Int, day: Int) {
        val viewer = viewerId
        val doors = api.open(year, day).opened.toSet()
        if (viewer != viewerId) return
        opened = doors
        try {
            rewards = api.rewards()
        } catch (_: ApiError) {
        }
    }

    /** Shows a reward to others, or hides it. Undone when that fails. */
    suspend fun show(reward: AdventReward, enabled: Boolean): Boolean {
        val before = rewards ?: return false
        error = null
        rewards = before.map { if (it.year == reward.year && it.day == reward.day) it.copy(enabled = enabled) else it }
        return try {
            rewards = api.show(reward, enabled)
            true
        } catch (e: ApiError) {
            rewards = before
            error = e
            false
        }
    }

    fun toggle(reward: AdventReward, enabled: Boolean, onSaved: () -> Unit = {}) {
        scope.launch { if (show(reward, enabled)) onSaved() }
    }

    /** [userId]'s star: [known] is what was loaded with them, the viewer's own is never old. */
    fun star(userId: String?, known: EveStar?): EveStar? {
        val own = rewards
        if (userId == null || userId != viewerId || own == null) return known
        return own.filter { it.day == AdventDay.EVE && it.enabled }.maxByOrNull { it.year }?.let { EveStar(it.year, it.doorsOpened ?: 0) }
    }

    /** What [userId]'s profile is decorated with: [known] is what was loaded with it, the viewer's own is never old. */
    fun cosmetics(userId: String?, known: List<AdventCosmetic>): List<AdventCosmetic> {
        val own = rewards
        return if (userId != null && userId == viewerId && own != null) own.filter { it.enabled }.map { AdventCosmetic(it.year, it.day) } else known
    }

    private companion object {
        const val GIFT_HIDDEN = "gift_hidden"
    }
}

/** Null in previews. */
val LocalAdvent = staticCompositionLocalOf<AdventController?> { null }
