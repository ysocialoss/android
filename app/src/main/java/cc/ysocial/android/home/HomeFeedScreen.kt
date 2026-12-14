package cc.ysocial.android.home

import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import cc.ysocial.android.R
import cc.ysocial.android.feed.FeedPlace
import cc.ysocial.android.feed.LocalFeedPlace
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.shared.api.FeedSurface
import cc.ysocial.shared.network.ApiError
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.ysocial.android.advent.LocalAdvent
import cc.ysocial.android.advent.AdventGift
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import cc.ysocial.android.navigation.LocalFloatingNavPadding

/**
 * [HomeScreen] showing the [feeds] loaded from the API, with the viewer's [outgoing] posts (still
 * being sent) on top. [active] is whether nothing covers it.
 */
@Composable
fun HomeFeedScreen(
    feeds: HomeFeeds,
    trending: TrendingTopics,
    compact: Boolean,
    active: Boolean,
    /** Whether the viewer can follow people, and so has that feed. */
    following: Boolean,
    outgoing: List<Post> = emptyList(),
    onMenuClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
) {
    val pager = rememberPagerState { 2 }
    Box(Modifier.fillMaxSize()) {
    HomeScreen(
        compact = compact,
        onMenuClick = onMenuClick,
        onSearchClick = onSearchClick,
        following = following,
        pagerState = pager,
    ) { page, top ->
        val shown = active && (!following || pager.settledPage == page)
        if (page == 0) {
            CompositionLocalProvider(LocalFeedPlace provides FeedPlace(FeedSurface.Latest, shown)) {
                ControlledFeed(feeds.latest, outgoing, top, header = { TrendingStrip(trending, active = shown) })
            }
        } else {
            FollowingFeed(feeds, shown, outgoing, top)
        }
    }
    LocalAdvent.current?.let { AdventGift(it, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = LocalFloatingNavPadding.current)) }
    }
}

/** The feed of the people the viewer follows on its own, for those who have it in their navigation. */
@Composable
fun FollowingScreen(feeds: HomeFeeds, active: Boolean, outgoing: List<Post>) {
    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.nav_following),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        FollowingFeed(feeds, active, outgoing, 0.dp)
    }
}

@Composable
private fun FollowingFeed(feeds: HomeFeeds, active: Boolean, outgoing: List<Post>, top: Dp) {
    CompositionLocalProvider(LocalFeedPlace provides FeedPlace(FeedSurface.Following, active)) {
        ControlledFeed(feeds.following, outgoing, top, empty = stringResource(R.string.feed_following_empty), onScrolled = feeds::savePosition)
    }
}

@Composable
private fun ControlledFeed(
    controller: HomeFeedController,
    outgoing: List<Post>,
    top: Dp,
    header: @Composable () -> Unit = {},
    empty: String = stringResource(R.string.no_posts),
    onScrolled: (FeedItem?, Int) -> Unit = { _, _ -> },
) {
    val menu = LocalPostMenu.current
    // A follow-up is shown under its post, not once more on its own.
    val followUps = controller.items.mapNotNullTo(HashSet()) { it.post.selfReply?.id }
    FeedList(
        top = top,
        feed = outgoing.map { FeedItem(it) } + controller.items.filterNot { item ->
            item.post.id in followUps ||
                menu != null && (menu.isHidden(item.post) || item.repostedBy?.let { menu.relations.isBlocked(it.id) } == true)
        },
        header = header,
        empty = empty,
        // A new post of the viewer's: scroll up to it.
        scrollToTopKey = outgoing.firstOrNull()?.id,
        loading = controller.loading,
        errorMessage = controller.error?.let { feedError(it) },
        onRetry = { controller.refresh() },
        refreshing = controller.refreshing,
        onRefresh = { controller.refresh(pulled = true) },
        canLoadMore = controller.canLoadMore,
        loadingMore = controller.loadingMore,
        loadMoreError = controller.loadMoreError?.let { feedError(it) },
        onLoadMore = controller::loadMore,
        unread = controller.unread,
        unreadMore = controller.unreadMore,
        onReveal = controller::reveal,
        onScrolled = { item, offset ->
            controller.atTop = item == null
            onScrolled(item, offset)
        },
        restore = controller.restore,
        onRestored = controller::restored,
    )
}

@Composable
private fun feedError(error: ApiError) = "${stringResource(R.string.feed_load_failed)} (${error.traceCode})"
