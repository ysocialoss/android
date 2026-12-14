package cc.ysocial.android.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.toAuthor
import cc.ysocial.android.post.toPost
import cc.ysocial.shared.api.FeedApi
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.contract.FeedPage
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The home feed (latest posts, `GET /api/posts`): first page, pull to refresh, and the next pages
 * while scrolling. Lives as long as the app, so swiping between tabs keeps the list.
 */
class HomeFeedController(
    private val api: FeedApi,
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

    private var nextCursor: String? = null
    private var job: Job? = null

    val canLoadMore: Boolean get() = nextCursor != null

    /**
     * Loads the first page again, e.g. at start, after signing in or out (likes and visibility
     * depend on the viewer), or when pulled. [pulled] keeps the list and shows the refresh indicator.
     */
    fun refresh(pulled: Boolean = false) {
        job?.cancel()
        loadingMore = false
        loadMoreError = null
        if (pulled && items.isNotEmpty()) refreshing = true else loading = items.isEmpty()
        job = scope.launch {
            try {
                val page = api.latest()
                items = page.toItems()
                nextCursor = page.nextCursor
                error = null
            } catch (failure: ApiError) {
                if (items.isEmpty()) error = failure
            } finally {
                loading = false
                refreshing = false
            }
        }
    }

    fun loadMore() {
        val cursor = nextCursor ?: return
        if (loadingMore || loading || refreshing) return
        loadingMore = true
        loadMoreError = null
        job = scope.launch {
            try {
                val page = api.latest(cursor)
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
        if (parentId != null && !reposted) return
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
                api.latest()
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
            items = newOnTop + items.filter { it.post.id !in topIds }.map { freshById[it.post.id] ?: it }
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
                    .map { item -> updated[item.post.id]?.let { item.copy(post = it.toPost()) } ?: item }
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
