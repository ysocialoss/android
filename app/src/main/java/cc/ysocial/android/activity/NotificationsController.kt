package cc.ysocial.android.activity

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.shared.api.NotificationsApi
import cc.ysocial.shared.contract.NotificationKind
import cc.ysocial.shared.contract.NotificationsPage
import cc.ysocial.shared.contract.SocialNotification
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Activity tab's notifications and the unread count on its badge. Lives as long as the app, so
 * the badge works before the tab is opened. The API doesn't announce new notifications, so
 * [refresh] is called every now and then while the app is in the foreground.
 */
class NotificationsController(private val api: NotificationsApi, private val scope: CoroutineScope) {

    var items by mutableStateOf<List<SocialNotification>>(emptyList())
        private set

    /** Everything unread, also what isn't loaded. */
    var unreadCount by mutableIntStateOf(0)
        private set

    /** Nothing loaded yet, and the first page is on its way. */
    var loading by mutableStateOf(true)
        private set

    /** Pull to refresh is running; the list stays visible. */
    var refreshing by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set

    /** Why the first page, or a pulled refresh, failed. */
    var error by mutableStateOf<ApiError?>(null)
        private set
    var loadMoreError by mutableStateOf<ApiError?>(null)
        private set

    /** "Mark all read" failed. */
    var actionError by mutableStateOf<ApiError?>(null)
        private set
    var markingAll by mutableStateOf(false)
        private set

    /** The viewer hides what posts say in notifications. */
    var hideContent by mutableStateOf(false)
        private set

    /**
     * Listed under "Priority": everything but likes that was unread since the tab was last left.
     * They stay there once read, so nothing moves while looking at it.
     */
    var priority by mutableStateOf<Set<String>>(emptySet())
        private set

    private var nextCursor by mutableStateOf<String?>(null)
    val canLoadMore: Boolean get() = nextCursor != null

    private var userId: String? = null
    private var canWrite = false
    private var headJob: Job? = null
    private var moreJob: Job? = null
    private var recountJob: Job? = null

    // Being marked as read, so scrolling past them again doesn't send it twice.
    private val reading = mutableSetOf<String>()

    // Goes up whenever something was marked as read: a count fetched meanwhile may be outdated.
    private var reads = 0

    /** Signed in, out, or approved. [canWrite]: the account may mark notifications as read. */
    fun viewerChanged(userId: String?, canWrite: Boolean) {
        this.canWrite = canWrite
        if (userId == this.userId) return
        this.userId = userId
        headJob?.cancel()
        moreJob?.cancel()
        recountJob?.cancel()
        items = emptyList()
        priority = emptySet()
        reading.clear()
        unreadCount = 0
        nextCursor = null
        error = null
        loadMoreError = null
        actionError = null
        loading = true
        refreshing = false
        loadingMore = false
        markingAll = false
        if (userId != null) refresh()
    }

    /** Loads the newest notifications and puts them on top, keeping the older ones already loaded. */
    fun refresh(pulled: Boolean = false) {
        if (userId == null) return
        // A quiet refresh doesn't replace one the viewer is waiting for.
        if (!pulled && refreshing) return
        headJob?.cancel()
        refreshing = pulled
        if (items.isEmpty() && error != null) {
            error = null
            loading = true
        }
        headJob = scope.launch {
            try {
                loadHead()
                error = null
            } catch (failure: ApiError) {
                if (pulled || items.isEmpty()) error = failure
            }
            loading = false
            refreshing = false
        }
    }

    private suspend fun loadHead() {
        val readsBefore = reads
        val page = api.list()
        val merged = mergeHead(items, nextCursor, page)
        // Pages loaded for a list that was just replaced don't fit it any more.
        if (merged.nextCursor != nextCursor) {
            moreJob?.cancel()
            loadingMore = false
        }
        nextCursor = merged.nextCursor
        hideContent = page.hideContent
        show(merged.items)
        if (reads == readsBefore && reading.isEmpty()) unreadCount = page.unreadCount else recountSoon()
    }

    fun loadMore() {
        val cursor = nextCursor ?: return
        if (loadingMore) return
        loadingMore = true
        loadMoreError = null
        moreJob = scope.launch {
            try {
                val page = api.list(cursor)
                val known = items.mapTo(HashSet()) { it.id }
                nextCursor = page.nextCursor
                show(items + page.notifications.filter { it.id !in known })
            } catch (failure: ApiError) {
                loadMoreError = failure
            }
            loadingMore = false
        }
    }

    /** These are on the screen: marks them as read. Failures are left for the next time they're seen. */
    fun markSeen(ids: Collection<String>) {
        if (!canWrite) return
        val unread = items.filter { it.readAt == null && it.id in ids && reading.add(it.id) }.map { it.id }
        if (unread.isEmpty()) return
        val viewer = userId
        scope.launch {
            val read = coroutineScope {
                unread.map { id ->
                    async {
                        try {
                            api.markRead(id)
                            id
                        } catch (_: ApiError) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull().toSet()
            }
            if (userId != viewer) return@launch
            reading -= unread.toSet()
            if (read.isEmpty()) return@launch
            reads++
            // Some may have been marked by "Mark all read" or another device meanwhile.
            val newlyRead = items.count { it.id in read && it.readAt == null }
            items = items.map { if (it.id in read && it.readAt == null) it.copy(readAt = it.createdAt) else it }
            unreadCount = (unreadCount - newlyRead).coerceAtLeast(0)
            recountSoon()
        }
    }

    /** Marks everything up to the newest one shown as read. */
    fun markAllRead() {
        val newest = items.firstOrNull() ?: return
        if (!canWrite || markingAll) return
        markingAll = true
        actionError = null
        val viewer = userId
        scope.launch {
            val failure = try {
                api.markAllRead(newest.createdAt)
                null
            } catch (error: ApiError) {
                error
            }
            if (userId != viewer) return@launch
            markingAll = false
            actionError = failure
            if (failure == null) {
                reads++
                items = items.map { if (it.readAt == null) it.copy(readAt = it.createdAt) else it }
                unreadCount = 0
                refresh()
            }
        }
    }

    fun clearActionError() {
        actionError = null
    }

    /** The viewer went to another tab: what they've seen no longer counts as priority next time. */
    fun onTabLeft() {
        priority = items.filter { it.isPriority && it.id !in reading }.mapTo(HashSet()) { it.id }
    }

    private fun show(list: List<SocialNotification>) {
        items = list
        val arrived = list.filter { it.isPriority && it.id !in priority }.map { it.id }
        if (arrived.isNotEmpty()) priority = priority + arrived
    }

    // The server's count settles what was counted here, e.g. when another device read some too.
    private fun recountSoon() {
        recountJob?.cancel()
        recountJob = scope.launch {
            delay(RECOUNT_MS)
            refresh()
        }
    }

    private companion object {
        const val RECOUNT_MS = 1_200L
    }
}

private val SocialNotification.isPriority: Boolean get() = readAt == null && kind != NotificationKind.Like

internal data class MergedNotifications(val items: List<SocialNotification>, val nextCursor: String?)

/**
 * [page], the newest notifications, on top of the older [known] ones, whose next page is at
 * [knownCursor]. What's missing from the page although it's as new was withdrawn, so it goes. With
 * so much new that the page doesn't reach the known ones, the list starts over: otherwise
 * the ones in between would be missing.
 */
internal fun mergeHead(
    known: List<SocialNotification>,
    knownCursor: String?,
    page: NotificationsPage,
): MergedNotifications {
    // Read here moments ago, while the page was on its way.
    val readAt = known.associate { it.id to it.readAt }
    val head = page.notifications.map { it.copy(readAt = it.readAt ?: readAt[it.id]) }
    val ids = head.mapTo(HashSet()) { it.id }
    val oldest = head.lastOrNull()?.createdAtMillis
    if (page.nextCursor == null || oldest == null || known.none { it.id in ids }) {
        return MergedNotifications(head, page.nextCursor)
    }
    val older = known.filter { it.id !in ids && it.createdAtMillis <= oldest }
    return if (older.isEmpty()) MergedNotifications(head, page.nextCursor) else MergedNotifications(head + older, knownCursor)
}
