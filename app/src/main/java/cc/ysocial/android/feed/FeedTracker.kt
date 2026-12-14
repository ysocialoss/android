package cc.ysocial.android.feed

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalOpenTopic
import cc.ysocial.shared.api.FeedApi
import cc.ysocial.shared.api.FeedContext
import cc.ysocial.shared.api.FeedEvent
import cc.ysocial.shared.api.FeedEventType
import cc.ysocial.shared.api.FeedSurface
import cc.ysocial.shared.network.ApiError
import kotlin.time.Clock
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tells the server what the viewer looks at, so it can suggest posts. Only for people who chose a
 * personalised feed ([enabled]); for everyone else nothing is recorded or sent. Events are sent
 * together, every few seconds and when the app goes to the background.
 */
class FeedTracker(private val api: () -> FeedApi, private val scope: CoroutineScope) {

    private val session = UUID.randomUUID().toString()
    private var seq = 0
    private var queue = emptyList<FeedEvent>()
    private var timer: Job? = null
    private val seen = object : LinkedHashMap<String, Pair<FeedContext, Long>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<FeedContext, Long>>) = size > 500
    }

    var enabled by mutableStateOf(false)
        private set

    fun enable(on: Boolean) {
        enabled = on
        if (on) return
        queue = emptyList()
        seen.clear()
        timer?.cancel()
        timer = null
    }

    /** Where the viewer last saw [postId], if that was recently. */
    private fun contextOf(postId: String): FeedContext? =
        seen[postId]?.takeIf { SystemClock.elapsedRealtime() - it.second < CONTEXT_MS }?.first

    /** Sent along with likes, replies and the like, see [cc.ysocial.shared.api.PostsApi]. */
    fun header(postId: String): String? = if (enabled) contextOf(postId)?.header else null

    fun saw(postId: String, context: FeedContext, heightPercent: Long) {
        if (!enabled) return
        seen[postId] = context to SystemClock.elapsedRealtime()
        track(FeedEventType.Impression, postId, value = heightPercent.coerceAtMost(1000), context = context)
    }

    fun track(type: FeedEventType, postId: String?, value: Long? = null, detail: String? = null, context: FeedContext? = null) {
        if (!enabled) return
        val at = context ?: postId?.let(::contextOf) ?: FeedContext(FeedSurface.Other)
        queue = (queue + FeedEvent(type, postId, at.surface, at.position, seq++, value?.coerceIn(0, 3_600_000), detail, Clock.System.now().toString()))
            .takeLast(QUEUE_LIMIT)
        if (queue.size >= FLUSH_SIZE) {
            flush()
        } else if (timer == null) {
            timer = scope.launch {
                delay(FLUSH_MS)
                timer = null
                flush()
            }
        }
    }

    /** Sends what's waiting now, e.g. because the app goes to the background. */
    fun flush() {
        timer?.cancel()
        timer = null
        if (!enabled || queue.isEmpty()) return
        val batches = queue.chunked(BATCH)
        queue = emptyList()
        scope.launch {
            for (batch in batches) {
                try {
                    api().sendEvents(session, batch)
                } catch (failure: ApiError) {
                    if (failure.status == 401 || failure.status == 403) enable(false)
                    // Once more later; not worth more than that.
                    if (failure.status == 0 && enabled) queue = (batch + queue).takeLast(QUEUE_LIMIT)
                }
            }
        }
    }

    private companion object {
        const val CONTEXT_MS = 30 * 60_000L
        const val FLUSH_MS = 15_000L
        const val FLUSH_SIZE = 25
        const val BATCH = 50
        const val QUEUE_LIMIT = 500
    }
}

/** Where posts are being shown, and whether the viewer can see that place: nothing covers it. */
data class FeedPlace(val surface: FeedSurface, val active: Boolean, val position: Int? = null)

val LocalFeedTracker = staticCompositionLocalOf<FeedTracker?> { null }

/** Null where posts aren't counted, like the ones above a reply. */
val LocalFeedPlace = compositionLocalOf<FeedPlace?> { null }

/** Reports something the viewer does with the post around it: what, for how long, and which link or topic. */
val LocalTrackPost = compositionLocalOf<(FeedEventType, Long?, String?) -> Unit> { { _, _, _ -> } }

/** Sets the [position] of the posts in [content] in the list around them. */
@Composable
fun PostPosition(position: Int, content: @Composable () -> Unit) {
    val place = LocalFeedPlace.current
    CompositionLocalProvider(LocalFeedPlace provides place?.copy(position = position), content = content)
}

/** What happens inside [content], a post by [authorHandle], is reported as happening to [postId]. */
@Composable
internal fun TrackedPost(postId: String, authorHandle: String, content: @Composable () -> Unit) {
    val tracker = LocalFeedTracker.current
    if (tracker?.enabled != true) return content()
    val openProfile = LocalOpenProfile.current
    val openTopic = LocalOpenTopic.current
    val uriHandler = LocalUriHandler.current
    CompositionLocalProvider(
        LocalTrackPost provides { type, value, detail -> tracker.track(type, postId, value, detail) },
        LocalOpenProfile provides openProfile?.let { open ->
            { handle ->
                if (handle.equals(authorHandle, ignoreCase = true)) tracker.track(FeedEventType.ProfileOpen, postId)
                open(handle)
            }
        },
        LocalOpenTopic provides openTopic?.let { open ->
            { topic ->
                tracker.track(FeedEventType.TopicOpen, postId, detail = topic)
                open(topic)
            }
        },
        LocalUriHandler provides remember(uriHandler, postId) {
            object : UriHandler {
                override fun openUri(uri: String) {
                    linkDomain(uri)?.let { tracker.track(FeedEventType.LinkOpen, postId, detail = it) }
                    uriHandler.openUri(uri)
                }
            }
        },
        content = content,
    )
}

internal fun linkDomain(url: String): String? =
    runCatching { java.net.URI(url).host }.getOrNull()?.lowercase()?.removeSuffix(".")
        ?.takeIf { it.length <= 253 && Regex("[a-z0-9-]+(\\.[a-z0-9-]+)*").matches(it) }

/** Reports when at least half of this post has been on screen for a moment, and for how long. */
@Composable
internal fun Modifier.trackSeen(postId: String): Modifier {
    val tracker = LocalFeedTracker.current
    val place = LocalFeedPlace.current
    if (tracker?.enabled != true || place == null) return this
    var visible by remember { mutableStateOf(false) }
    var height by remember { mutableStateOf(0) }
    var counted by remember(postId) { mutableStateOf(false) }
    val window = LocalWindowInfo.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val watching = visible && place.active && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(postId, watching) {
        if (!watching) return@LaunchedEffect
        val since = SystemClock.elapsedRealtime()
        delay(SEEN_MS)
        val context = FeedContext(place.surface, place.position)
        if (!counted) {
            counted = true
            tracker.saw(postId, context, height * 100L / window.containerSize.height.coerceAtLeast(1))
        }
        try {
            awaitCancellation()
        } finally {
            val ms = SystemClock.elapsedRealtime() - since
            tracker.track(FeedEventType.Dwell, postId, value = ms.coerceAtMost(DWELL_MAX_MS), context = context)
        }
    }
    return onSizeChanged { height = it.height }.onVisibilityChanged(minFractionVisible = 0.5f) { visible = it }
}

/** Reports how long [postId]'s own view is open. */
@Composable
internal fun TrackDetail(postId: String, active: Boolean) {
    val tracker = LocalFeedTracker.current ?: return
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val watching = active && tracker.enabled && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(postId, watching) {
        if (!watching) return@LaunchedEffect
        val since = SystemClock.elapsedRealtime()
        delay(SEEN_MS)
        try {
            awaitCancellation()
        } finally {
            tracker.track(FeedEventType.DetailDwell, postId, value = (SystemClock.elapsedRealtime() - since).coerceAtMost(DETAIL_MAX_MS))
        }
    }
}

private const val SEEN_MS = 500L
private const val DWELL_MAX_MS = 60_000L
private const val DETAIL_MAX_MS = 30 * 60_000L
