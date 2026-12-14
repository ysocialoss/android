package cc.ysocial.android.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.shared.network.ApiError

/**
 * [HomeScreen] showing the feed [controller] loads from the API, with the viewer's [outgoing]
 * posts (still being sent) on top.
 */
@Composable
fun HomeFeedScreen(controller: HomeFeedController, compact: Boolean, outgoing: List<Post> = emptyList(), onMenuClick: () -> Unit = {}, onSearchClick: () -> Unit = {}) {
    val menu = LocalPostMenu.current
    HomeScreen(
        feed = outgoing.map { FeedItem(it) } + controller.items.filterNot { item ->
            menu != null && (menu.isHidden(item.post) || item.repostedBy?.let { menu.relations.isBlocked(it.id) } == true)
        },
        // A new post of the viewer's: scroll up to it.
        scrollToTopKey = outgoing.firstOrNull()?.id,
        compact = compact,
        onMenuClick = onMenuClick,
        onSearchClick = onSearchClick,
        loading = controller.loading,
        errorMessage = controller.error?.let { feedError(it) },
        onRetry = { controller.refresh() },
        refreshing = controller.refreshing,
        onRefresh = { controller.refresh(pulled = true) },
        canLoadMore = controller.canLoadMore,
        loadingMore = controller.loadingMore,
        loadMoreError = controller.loadMoreError?.let { feedError(it) },
        onLoadMore = controller::loadMore,
    )
}

@Composable
private fun feedError(error: ApiError) = "${stringResource(R.string.feed_load_failed)} (${error.traceCode})"
