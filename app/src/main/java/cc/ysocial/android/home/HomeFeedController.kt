package cc.ysocial.android.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.toAuthor
import cc.ysocial.android.post.toPost
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.contract.FeedPage
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One of the feeds on Home, read with [load]: first page, pull to refresh, the next pages while
 * scrolling, and what's new since. Lives as long as the app, so swiping between tabs keeps the list.
 */
class HomeFeedController(
    /** A page of the feed: after a cursor, or starting at the post with the id `anchor`. */
    private val load: suspend (cursor: String?, anchor: String?) -> FeedPage,
    private val posts: PostsApi,
    private val scope: CoroutineScope,
) {

    var items by mutableStateOf<List<FeedItem>>(emptyList())
        private set

    /**
     * Nothing loaded yet, and the first page is on its way. Starts true: until the first
     * [refresh] the feed is unknown, not empty.
     */
    var loading by mutableStateOf(true)
        private set

    /** Pull to refresh is running; the current list stays visible. */
    var refreshing by mutableStateOf(false)
        private set

    var loadingMore by mutableStateOf(false)
        private set

    /** Why the first page failed (the list is empty then). */
    var error by mutableStateOf<ApiError?>(null)
        private set

    /** Why the next page failed; [loadMore] tries again. */
    var loadMoreError by mutableStateOf<ApiError?>(null)
        private set

    /** How many posts were added above what the viewer is reading. */
    var unread by mutableIntStateOf(0)
        private set

    /** There are more new posts than [unread]. */
    var unreadMore by mutableStateOf(false)
        private set

    /** Where to continue reading, once the list is there; [restored] when it's done. */
    var restore by mutableStateOf<FeedPosition?>(null)
        private set

    /** Set by the screen: the viewer is at the top of the list, so new posts can simply appear. */
    var atTop = true
        set(value) {
            field = value
            if (value && unread > 0) reveal()
        }

    /** The newest post the viewer has seen. */
    val seenHead: String? get() = (if (pendingPage != null) items.firstOrNull() else items.getOrNull(unread))?.post?.id

    // The newest posts, when there's a gap between them and the list: shown in its place on reveal.
    private var pendingPage: FeedPage? = null
    // While catching up after [restore]: the newest post seen last time.
    private var lastHead: String? = null
    private var nextCursor: String? = null
    private var job: Job? = null

    val canLoadMore: Boolean get() = nextCursor != null

    /**
     * Loads the first page again, e.g. at start, after signing in or out (likes and visibility
     * depend on the viewer), or when pulled. [pulled] keeps the list and shows the refresh indicator.
     * [from] continues where someone stopped reading, if that post is still there.
     */
    fun refresh(pulled: Boolean = false, from: FeedPosition? = null) {
        job?.cancel()
        headJob?.cancel()
        loadingMore = false
        loadMoreError = null
        if (pulled && items.isNotEmpty()) refreshing = true else loading = items.isEmpty()
        job = scope.launch {
            try {
                val continued = from?.let {
                    try {
                        load(null, it.postId)
                    } catch (failure: ApiError) {
                        if (failure.status == 404) null else throw failure
                    }
                }
                show(continued ?: load(null, null))
                error = null
                if (continued != null) {
                    atTop = false
                    lastHead = from.head
                    restore = from
                    loading = false
                    mergeHead()
                }
            } catch (failure: ApiError) {
                if (items.isEmpty()) error = failure
            } finally {
                loading = false
                refreshing = false
            }
        }
    }

    private fun show(page: FeedPage) {
        items = page.toItems()
        nextCursor = page.nextCursor
        pendingPage = null
        unread = 0
        unreadMore = false
    }

    /** Forgets everything, when the viewer changes. */
    fun clear() {
        job?.cancel()
        headJob?.cancel()
        items = emptyList()
        nextCursor = null
        pendingPage = null
        restore = null
        lastHead = null
        unread = 0
        unreadMore = false
        loading = true
        refreshing = false
        loadingMore = false
        error = null
        loadMoreError = null
        atTop = true
    }

    /** The list is scrolled to [restore]. */
    fun restored() {
        restore = null
    }

    /** The viewer goes to the new posts. */
    fun reveal() {
        pendingPage?.let(::show)
        unread = 0
        unreadMore = false
    }

    fun loadMore() {
        val cursor = nextCursor ?: return
        if (loadingMore || loading || refreshing) return
        loadingMore = true
        loadMoreError = null
        job = scope.launch {
            try {
                val page = load(cursor, null)
                // A repost can lift a post that's already in the list; keep the first.
                val seen = items.mapTo(HashSet()) { it.post.id }
                items = items + page.toItems().filter { it.post.id !in seen }
                nextCursor = page.nextCursor
            } catch (failure: ApiError) {
                loadMoreError = failure
            } finally {
                loadingMore = false
            }
        }
    }

    /** The viewer just posted [post]: it goes on top (in place of the pending copy shown there). */
    fun addOwnPost(post: Post) {
        items = listOf(FeedItem(post)) + items.filter { it.post.id != post.id || it.repostedBy != null }
    }

    private var headJob: Job? = null

    /**
     * Live updates: new posts (and reposts) are merged in at the top. Several in a row are
     * fetched together. Replies only enter the feed when reposted, like on the server.
     */
    fun onNewPost(parentId: String?, reposted: Boolean) {
        // Except the author's own first reply, which is shown under its post.
        if (parentId != null && !reposted && items.none { it.post.id == parentId && it.post.selfReply == null }) return
        mergeHead()
    }

    /**
     * Loads the first page and puts what's new at the top, keeping the rest of the list and the
     * scroll position. Updates posts already shown with their current version. For live events,
     * after a reconnect, and when the app comes back to the foreground.
     */
    fun mergeHead() {
        if (items.isEmpty() || loading || refreshing) return
        headJob?.cancel()
        headJob = scope.launch {
            delay(HEAD_DEBOUNCE_MS)
            val page = try {
                load(null, null)
            } catch (_: ApiError) {
                return@launch
            }
            val fresh = page.toItems()
            val freshById = fresh.associateBy { it.post.id }
            val shown = items.mapTo(HashSet()) { it.post.id }
            // A post someone just reposted moves up to its new place.
            val moved = fresh.filter { it.post.id !in shown || it.repostedBy != null }.mapTo(HashSet()) { it.post.id }
            val newOnTop = fresh.takeWhile { it.post.id in moved || it.post.id !in shown }
            val topIds = newOnTop.mapTo(HashSet()) { it.post.id }
            val added = newOnTop.count { it.post.id !in shown }
            // Newer than what was seen last time, when continuing there.
            val newer = lastHead?.let { head -> fresh.indexOfFirst { it.post.id == head } }?.takeIf { it >= 0 }
            val knowsAll = lastHead == null || newer != null
            lastHead = null
            if (fresh.none { it.post.id in shown } && page.nextCursor != null) {
                // Too much happened to join up with the list.
                if (atTop) return@launch show(page)
                pendingPage = page
                unread = maxOf(unread, newer ?: fresh.size)
                unreadMore = newer == null
                return@launch
            }
            items = newOnTop + items.filter { it.post.id !in topIds }.map { freshById[it.post.id] ?: it }
            if (!atTop) unread += if (knowsAll && newer != null) minOf(newer, added) else added
        }
    }

    /** Live updates: these posts changed. Shown ones are loaded again; hidden ones are removed. */
    fun onChanged(ids: List<String>) {
        val shown = items.mapTo(HashSet()) { it.post.id }
        val wanted = ids.filter { it in shown }.distinct()
        if (wanted.isEmpty()) return
        scope.launch {
            for (chunk in wanted.chunked(50)) {
                val states = try {
                    posts.states(chunk)
                } catch (_: ApiError) {
                    return@launch
                }
                val updated = states.posts.associateBy { it.id }
                // Not in either list: deleted.
                val gone = chunk.toSet() - updated.keys
                items = items
                    .filter { it.post.id !in gone }
                    .map { item -> updated[item.post.id]?.let { item.copy(post = it.toPost().copy(above = item.post.above, selfReply = item.post.selfReply)) } ?: item }
            }
        }
    }

    private fun FeedPage.toItems() = posts.map { post ->
        repostedBy[post.id].let { repost ->
            FeedItem(post = post.toPost(), repostedBy = repost?.by?.toAuthor(), otherReposters = repost?.others ?: 0)
        }
    }
}

// Posts often come in bursts (a thread, several reposts): fetch the head once for them.
private const val HEAD_DEBOUNCE_MS = 500L
