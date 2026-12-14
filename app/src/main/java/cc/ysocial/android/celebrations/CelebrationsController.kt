package cc.ysocial.android.celebrations

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.edit
import cc.ysocial.shared.api.CelebrationsApi
import cc.ysocial.shared.contract.Celebrations
import cc.ysocial.shared.network.ApiError
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Which logo someone wants to see. */
sealed interface BrandingChoice {
    /** The regular one, and others on special days. */
    data object Automatic : BrandingChoice
    data object Main : BrandingChoice
    data class Always(val branding: Branding) : BrandingChoice
}

/** What's being celebrated, read again every few minutes while the app is open, and the logo that goes with it. */
class CelebrationsController(
    private val api: CelebrationsApi,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
) {
    var today by mutableStateOf(Celebrations())
        private set

    var choice by mutableStateOf(readChoice())
        private set

    /** The server's clock when it was last read, and this phone's uptime then. */
    private var clock: Pair<Long, Long>? = null
    private var refreshing: Job? = null

    /** Today's logo, if it's a special day. */
    val automatic: Branding?
        get() = when {
            today.anniversary -> Branding.Anniversary
            today.christmasEve -> Branding.ChristmasEve
            else -> Branding.of(today.branding)
        }

    /** The logo to show, null for the regular one. */
    val branding: Branding?
        get() = when (val choice = choice) {
            BrandingChoice.Automatic -> automatic
            BrandingChoice.Main -> null
            is BrandingChoice.Always -> choice.branding
        }

    /** The server's time now; the phone's while it isn't known. */
    fun now(): Instant {
        val (server, uptime) = clock ?: return Instant.now()
        return Instant.ofEpochMilli(server + SystemClock.elapsedRealtime() - uptime)
    }

    fun choose(next: BrandingChoice) {
        choice = next
        prefs.edit {
            when (next) {
                BrandingChoice.Automatic -> remove(KEY)
                BrandingChoice.Main -> putString(KEY, MAIN)
                is BrandingChoice.Always -> putString(KEY, next.branding.id)
            }
        }
    }

    fun start() {
        refreshing?.cancel()
        refreshing = scope.launch {
            while (true) {
                refresh()
                delay(REFRESH_MS)
            }
        }
    }

    /** The app isn't visible anymore. That's when its icon changes: launchers may close it for that. */
    fun stop(context: Context) {
        refreshing?.cancel()
        refreshing = null
        if (clock != null) LauncherIcon.apply(context, branding?.icon ?: LauncherIcon.Default)
    }

    suspend fun refresh() {
        val next = try {
            api.today()
        } catch (_: ApiError) {
            return
        }
        next.now?.let { now ->
            try {
                clock = Instant.parse(now).toEpochMilli() to SystemClock.elapsedRealtime()
            } catch (_: DateTimeParseException) {
            }
        }
        // The time alone doesn't change what's shown.
        today = next.copy(now = null)
    }

    private fun readChoice(): BrandingChoice = when (val saved = prefs.getString(KEY, null)) {
        null -> BrandingChoice.Automatic
        MAIN -> BrandingChoice.Main
        else -> Branding.choices.firstOrNull { it.id == saved }?.let(BrandingChoice::Always) ?: BrandingChoice.Automatic
    }

    private companion object {
        const val KEY = "logo"
        const val MAIN = "main"
        const val REFRESH_MS = 5 * 60_000L
    }
}

/** Null in previews. */
val LocalCelebrations = staticCompositionLocalOf<CelebrationsController?> { null }
