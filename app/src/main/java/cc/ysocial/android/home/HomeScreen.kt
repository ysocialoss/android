package cc.ysocial.android.home

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import cc.ysocial.android.R
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.post.PostCard
import cc.ysocial.android.post.menu.WhyShown
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.theme.YsocialTheme
import com.composables.icons.lucide.R as LucideR
import androidx.compose.ui.semantics.contentDescription

// The web's mobile header is 4rem tall (min-h-16); compact, it shrinks like the nav (80%).
private val HeaderHeight = 64.dp
private val CompactHeaderHeight = 48.dp
private val NavEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * The home feed: post cards, newest first, under a header with the ysocial wordmark. Pull down
 * to refresh; scrolling near the end asks for the next page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    feed: List<FeedItem> = SampleHomeFeed,
    /** True after scrolling down, same as the floating nav. */
    compact: Boolean = false,
    onMenuClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    /** The first page is loading (nothing to show yet). */
    loading: Boolean = false,
    /** Why the first page couldn't be loaded, shown with a retry button. */
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    canLoadMore: Boolean = false,
    loadingMore: Boolean = false,
    /** Why the next page couldn't be loaded; its retry calls [onLoadMore]. */
    loadMoreError: String? = null,
    onLoadMore: () -> Unit = {},
    /** Scrolls to the top each time it changes to something other than null. */
    scrollToTopKey: Any? = null,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopKey) { if (scrollToTopKey != null) listState.animateScrollToItem(0) }
    // Ask for the next page when the last few posts come into view.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(nearEnd, canLoadMore, feed.size) {
        if (nearEnd && canLoadMore && loadMoreError == null) onLoadMore()
    }
    val pullState = rememberPullToRefreshState()
    Box(modifier = modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = HeaderHeight),
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = HeaderHeight, bottom = LocalFloatingNavPadding.current),
            ) {
                items(feed, key = { "${it.post.id}-${it.repostedBy?.handle}" }) { item ->
                    PostCard(
                        post = item.post,
                        repostedBy = item.repostedBy,
                        whyShown = WhyShown(item.repostedBy?.handle, item.otherReposters),
                    )
                    ProfileDivider()
                }
                when {
                    loading -> item(key = "loading") { FeedStatus { CircularProgressIndicator() } }
                    errorMessage != null -> item(key = "error") { FeedError(errorMessage, onRetry) }
                    feed.isEmpty() -> item(key = "empty") {
                        FeedStatus {
                            Text(
                                text = stringResource(R.string.no_posts),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    loadMoreError != null -> item(key = "load-more-error") { FeedError(loadMoreError, onLoadMore) }
                    loadingMore -> item(key = "loading-more") { FeedStatus { CircularProgressIndicator() } }
                }
            }
        }
        HomeHeader(
            compact = compact,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

private const val LOAD_MORE_THRESHOLD = 5

@Composable
private fun FeedStatus(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
private fun FeedError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
    }
}

/**
 * Full-width header in the background colour: menu on the left, wordmark centred, search on the
 * right. After scrolling down it gets shorter and its content scales to 80%, like the nav.
 */
@Composable
private fun HomeHeader(
    compact: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = tween<Float>(durationMillis = 500, easing = NavEasing)
    val progress by animateFloatAsState(if (compact) 1f else 0f, spec, label = "HomeHeaderCompact")
    val height = lerp(HeaderHeight, CompactHeaderHeight, progress)
    val scale = 1f - 0.2f * progress
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        val contentScale = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        IconButton(onClick = onMenuClick, modifier = Modifier.align(Alignment.CenterStart).then(contentScale)) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_menu),
                contentDescription = stringResource(R.string.menu),
            )
        }
        Image(
            painter = painterResource(R.drawable.wordmark),
            contentDescription = stringResource(R.string.app_name),
            modifier = contentScale,
        )
        IconButton(onClick = onSearchClick, modifier = Modifier.align(Alignment.CenterEnd).then(contentScale)) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_search),
                contentDescription = stringResource(R.string.search),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun HomeScreenPreview() {
    YsocialTheme {
        HomeScreen()
    }
}
