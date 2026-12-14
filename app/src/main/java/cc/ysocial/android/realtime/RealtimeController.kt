package cc.ysocial.android.realtime

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.activity.NotificationsController
import cc.ysocial.android.auth.SessionController
import cc.ysocial.android.dm.DmController
import cc.ysocial.android.home.HomeFeeds
import cc.ysocial.shared.api.DmEvent
import cc.ysocial.shared.api.DmSocket
import cc.ysocial.shared.api.LiveEvent
import cc.ysocial.shared.api.LiveFeed
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import cc.ysocial.android.presence.PresenceController
import cc.ysocial.android.dm.CallsController
import cc.ysocial.android.post.menu.PostMenuController

/**
 * The realtime connections, open only while the app is in the foreground ([start] / [stop]):
 *
 * - The feed stream (`/api/live`, server-sent events) merges new posts into the home feeds,
 *   refreshes changed ones, takes deleted ones out everywhere ([PostMenuController]), and reads the session again when the account changes.
 * - The DM socket (`/api/dms/live`, WebSocket) for approved accounts: conversation, device and
 *   typing events go to [DmController]; [typing] sends this viewer's.
 * - New notifications aren't announced by either, so they're checked every [CHECK_MS], together
 *   with the unread message count in case an event was missed.
 *
 * Both reconnect on their own. The viewer decides what they may receive, so they are reopened
 * when the account changes ([viewerChanged]).
 */
class RealtimeController(
    private val liveFeed: LiveFeed,
    private val dmSocket: DmSocket,
    private val homeFeeds: HomeFeeds,
    private val dm: DmController,
    private val notifications: NotificationsController,
    private val session: SessionController,
    private val scope: CoroutineScope,
    private val presence: PresenceController,
    private val calls: CallsController,
    private val postMenu: PostMenuController,
) {
    var feedConnected by mutableStateOf(false)
        private set
    var dmConnected by mutableStateOf(false)
        private set

    private var started = false
    private var dmAllowed = false
    private var feedJob: Job? = null
    private var dmJob: Job? = null
    private var checkJob: Job? = null

    /** The app came to the foreground: connect, and catch up on what was missed meanwhile. */
    fun start() {
        if (started) return
        started = true
        homeFeeds.mergeHead()
        postMenu.recheck()
        connect()
        presence.start()
        checkJob = scope.launch {
            while (true) {
                notifications.refresh()
                dm.refreshUnread()
                delay(CHECK_MS)
            }
        }
    }

    /** The app went to the background: close both connections. */
    fun stop() {
        started = false
        checkJob?.cancel()
        checkJob = null
        presence.stop()
        disconnect()
    }

    /** Signed in, out, or approved: reconnect as the new viewer. */
    fun viewerChanged(dmAllowed: Boolean) {
        this.dmAllowed = dmAllowed
        if (!started) return
        disconnect()
        connect()
    }

    private fun connect() {
        feedJob = scope.launch {
            liveFeed.events().collect { event ->
                when (event) {
                    LiveEvent.Connected -> {
                        feedConnected = true
                        if (BuildConfig.DEBUG) Log.d(TAG, "Feed stream connected")
                    }
                    is LiveEvent.Disconnected -> {
                        feedConnected = false
                        if (BuildConfig.DEBUG) Log.d(TAG, "Feed stream dropped", event.cause)
                    }
                    is LiveEvent.NewPost -> homeFeeds.onNewPost(event.parentId, event.reposted)
                    is LiveEvent.Changed -> {
                        homeFeeds.onChanged(event.ids)
                        postMenu.onChanged(event.ids)
                    }
                    LiveEvent.Resync -> {
                        homeFeeds.mergeHead()
                        postMenu.recheck()
                    }
                    LiveEvent.Account, LiveEvent.Approval -> session.reloadQuietly()
                    LiveEvent.Waitlist -> Unit
                }
            }
        }
        if (dmAllowed) {
            calls.start()
            dmJob = scope.launch {
                try {
                    dmSocket.events().collect { event ->
                        when (event) {
                            DmEvent.Ready -> dmConnected = true
                            is DmEvent.Disconnected -> dmConnected = false
                            is DmEvent.Event -> Unit
                        }
                        dm.onSocketEvent(event)
                        presence.onSocketEvent(event)
                        calls.onSocketEvent(event)
                        // Which notifications the viewer gets, or whether they show content, changed elsewhere.
                        if (event is DmEvent.Event && (event.type == "notifications" || event.type == "previews")) notifications.refresh()
                        if (BuildConfig.DEBUG) Log.d(TAG, "DM socket: $event", (event as? DmEvent.Disconnected)?.cause)
                    }
                } catch (refused: ApiError) {
                    // Not allowed (e.g. no longer approved): stay off until the viewer changes.
                    dmConnected = false
                    if (BuildConfig.DEBUG) Log.d(TAG, "DM socket refused: ${refused.status} ${refused.code}")
                }
            }
        }
    }

    /** Tells the others in [conversationId] that this viewer is typing. */
    fun typing(conversationId: String) = dmSocket.typing(conversationId)

    private fun disconnect() {
        feedJob?.cancel()
        dmJob?.cancel()
        calls.stop()
        feedJob = null
        dmJob = null
        feedConnected = false
        dmConnected = false
    }

    private companion object {
        const val TAG = "Realtime"
        const val CHECK_MS = 30_000L
    }
}
