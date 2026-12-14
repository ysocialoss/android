package cc.ysocial.android.presence

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import cc.ysocial.shared.api.DmEvent
import cc.ysocial.shared.api.PresenceApi
import cc.ysocial.shared.api.PresenceStatus
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The status shown next to pictures. While the app is open it tells the server that the viewer is
 * around, and keeps up with the people on screen ([watch]); only friends have a status to see.
 */
class PresenceController(private val api: PresenceApi, private val scope: CoroutineScope) {
    var viewerId by mutableStateOf<String?>(null)
        private set

    /** What the viewer chose; [PresenceStatus.Online] unless they changed it. */
    var chosen by mutableStateOf(PresenceStatus.Online)
        private set

    /** Why changing it failed; cleared by the next try. */
    var error by mutableStateOf<ApiError?>(null)
        private set

    private val statuses = mutableStateMapOf<String, PresenceStatus>()
    private val watchers = HashMap<String, Int>()
    private var visible = false
    private var heartbeat: Job? = null
    private var refreshing: Job? = null
    private var soon: Job? = null

    val doNotDisturb: Boolean get() = chosen == PresenceStatus.DoNotDisturb

    /** [id] is null when nobody is signed in, or they aren't approved yet. */
    fun viewerChanged(id: String?) {
        if (id == viewerId) return
        viewerId = id
        chosen = PresenceStatus.Online
        error = null
        statuses.clear()
        restart()
    }

    /** The app came to the foreground. */
    fun start() {
        visible = true
        restart()
    }

    /** The app went to the background: away, and offline once the server hears nothing more. */
    fun stop() {
        visible = false
        val away = viewerId != null
        restart()
        if (away) scope.launch { quietly { api.seen(away = true) } }
    }

    private fun restart() {
        heartbeat?.cancel()
        refreshing?.cancel()
        if (!visible || viewerId == null) return
        load()
        heartbeat = scope.launch {
            while (true) {
                quietly { api.seen(away = false) }
                delay(PresenceApi.HEARTBEAT_SECONDS * 1_000L)
            }
        }
        refreshing = scope.launch {
            while (true) {
                refresh(watchers.keys.toList())
                delay(REFRESH_MS)
            }
        }
    }

    private fun load() {
        scope.launch { quietly { chosen = api.status() } }
    }

    fun onSocketEvent(event: DmEvent) {
        when {
            event == DmEvent.Ready -> load()
            event is DmEvent.Event && event.type == "status" -> PresenceStatus.of(event.string("status"))?.let { chosen = it }
        }
    }

    fun choose(status: PresenceStatus) {
        val before = chosen
        error = null
        if (status == before) return
        chosen = status
        scope.launch {
            try {
                api.setStatus(status)
            } catch (failure: ApiError) {
                chosen = before
                error = failure
            }
        }
    }

    /** Null while unknown, and for people who aren't friends. */
    fun statusOf(userId: String): PresenceStatus? = if (userId == viewerId) chosen else statuses[userId]

    fun watch(userId: String) {
        if (userId == viewerId || userId.isEmpty()) return
        val count = watchers[userId] ?: 0
        watchers[userId] = count + 1
        if (count > 0 || soon?.isActive == true) return
        // People come in lists; ask for them together.
        soon = scope.launch {
            delay(SOON_MS)
            if (visible && viewerId != null) refresh(watchers.keys.filter { it !in statuses })
        }
    }

    fun unwatch(userId: String) {
        val left = (watchers[userId] ?: return) - 1
        if (left > 0) watchers[userId] = left else watchers -= userId
    }

    private suspend fun refresh(ids: List<String>) {
        val viewer = viewerId
        ids.chunked(PresenceApi.MAX_USERS).forEach { batch ->
            quietly {
                val found = api.users(batch)
                if (viewer != viewerId) return@quietly
                batch.forEach { id -> found[id]?.let { statuses[id] = it } ?: statuses.remove(id) }
            }
        }
    }

    /** The next round tries again. */
    private suspend fun quietly(block: suspend () -> Unit) = try {
        block()
    } catch (_: ApiError) {
    }

    private companion object {
        const val REFRESH_MS = 60_000L
        const val SOON_MS = 50L
    }
}

/** The app's [PresenceController]; `null` in previews, where nobody has a status. */
val LocalPresence = staticCompositionLocalOf<PresenceController?> { null }
