package cc.ysocial.android.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import cc.ysocial.android.R
import cc.ysocial.android.feed.PostPosition
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.post.FeedPost
import cc.ysocial.android.post.menu.WhyShown
import cc.ysocial.android.profile.ProfileTabs
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.theme.YsocialTheme
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import cc.ysocial.android.celebrations.LocalCelebrations
import cc.ysocial.android.celebrations.Wordmark
import cc.ysocial.android.celebrations.Branding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource

// The web's mobile header is 4rem tall (min-h-16); compact, it shrinks like the nav (80%).
private val HeaderHeight = 64.dp
private val CompactHeaderHeight = 48.dp
private val TabsHeight = 44.dp
private val NavEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * The feeds under a header with the ysocial wordmark: everyone's latest posts, and for those who can
 * follow people ([following]) a second tab to swipe to.
 */
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    /** True after scrolling down, same as the floating nav. */
    compact: Boolean = false,
    onMenuClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    following: Boolean = false,
    pagerState: PagerState = rememberPagerState { 2 },
    /** A feed: page 0 is the latest posts, 1 is Following. [top] is how much of it the header covers. */
    feed: @Composable (page: Int, top: Dp) -> Unit = { _, top -> FeedList(top = top) },
) {
    Box(modifier = modifier.fillMaxSize()) {
        val top = if (following) HeaderHeight + TabsHeight else HeaderHeight
        if (following) {
            HorizontalPager(state = pagerState, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { page -> feed(page, top) }
        } else {
            feed(0, top)
        }
        Column(Modifier.align(Alignment.TopCenter).background(MaterialTheme.colorScheme.background)) {
            HomeHeader(compact = compact, onMenuClick = onMenuClick, onSearchClick = onSearchClick)
            if (following) {
                val scope = rememberCoroutineScope()
                ProfileTabs(
                    labels = listOf(stringResource(R.string.feed_latest), stringResource(R.string.feed_following)),
                    selected = pagerState.currentPage,
                    position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                    onSelect = { scope.launch { pagerState.animateScrollToPage(it) } },
                )
            }
        }
    }
}

/**
 * One feed: post cards, newest first. Pull down to refresh; scrolling near the end asks for the
 * next page. New posts that arrive while reading are announced by a button at the top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedList(
    top: Dp,
    feed: List<FeedItem> = SampleHomeFeed,
    /** Above the posts, e.g. the trending topics. */
    header: @Composable () -> Unit = {},
    empty: String = stringResource(R.string.no_posts),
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
    unread: Int = 0,
    unreadMore: Boolean = false,
    onReveal: () -> Unit = {},
    /** The first post on screen and how far it's scrolled out, or null at the top. */
    onScrolled: (FeedItem?, Int) -> Unit = { _, _ -> },
    /** Scroll here once, then call [onRestored]. */
    restore: FeedPosition? = null,
    onRestored: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val topPx = with(LocalDensity.current) { top.roundToPx() }
    LaunchedEffect(scrollToTopKey) { if (scrollToTopKey != null) listState.animateScrollToItem(0) }
    val currentFeed by rememberUpdatedState(feed)
    LaunchedEffect(restore, feed.isEmpty()) {
        if (restore == null || feed.isEmpty()) return@LaunchedEffect
        val index = feed.indexOfFirst { it.post.id == restore.postId }
        if (index >= 0) listState.scrollToItem(index + LEADING_ITEMS, restore.offset)
        onRestored()
    }
    val restoring by rememberUpdatedState(restore != null)
    val report by rememberUpdatedState(onScrolled)
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collectLatest { (index, offset) ->
            if (restoring || currentFeed.isEmpty()) return@collectLatest
            if (index == 0 && offset <= TOP_TOLERANCE_PX) {
                report(null, 0)
            } else {
                // Not on every frame while scrolling.
                delay(200)
                report(currentFeed.getOrNull(index - LEADING_ITEMS) ?: currentFeed.first(), if (index < LEADING_ITEMS) 0 else offset)
            }
        }
    }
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
    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = top),
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = top, bottom = LocalFloatingNavPadding.current),
            ) {
                // Always there, so a list that's at the top stays there when posts are added.
                item(key = "header") { Box(Modifier.fillMaxWidth().heightIn(min = 1.dp)) { header() } }
                itemsIndexed(feed, key = { _, it -> "${it.post.id}-${it.repostedBy?.handle}" }) { index, item ->
                    PostPosition(index) {
                        FeedPost(
                            post = item.post,
                            repostedBy = item.repostedBy,
                            whyShown = WhyShown(item.repostedBy?.handle, item.otherReposters),
                        )
                    }
                    ProfileDivider()
                }
                when {
                    loading -> item(key = "loading") { FeedStatus { CircularProgressIndicator() } }
                    errorMessage != null -> item(key = "error") { FeedError(errorMessage, onRetry) }
                    feed.isEmpty() -> item(key = "empty") {
                        FeedStatus {
                            Text(
                                text = empty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    loadMoreError != null -> item(key = "load-more-error") { FeedError(loadMoreError, onLoadMore) }
                    loadingMore -> item(key = "loading-more") { FeedStatus { CircularProgressIndicator() } }
                }
            }
        }
        NewPostsButton(
            count = unread,
            more = unreadMore,
            onClick = {
                onReveal()
                scope.launch {
                    // From far down, jump most of the way first.
                    if (listState.firstVisibleItemIndex > 10) listState.scrollToItem(10)
                    listState.animateScrollToItem(0)
                }
            },
            modifier = Modifier.align(Alignment.TopCenter).offset { IntOffset(0, topPx) }.padding(top = 8.dp),
        )
    }
}

/** "3 new posts", over the top of the list while there are some. */
@Composable
private fun NewPostsButton(count: Int, more: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // What it says while it fades out.
    var shown by remember { mutableIntStateOf(count) }
    if (count > 0) shown = count
    AnimatedVisibility(
        visible = count > 0,
        enter = fadeIn(tween(200)) + slideInVertically(tween(200)) { -it / 2 },
        exit = fadeOut(tween(150)),
        modifier = modifier,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 8.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.height(36.dp).padding(horizontal = 14.dp),
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_arrow_up), null, Modifier.size(16.dp))
                Text(
                    if (more) stringResource(R.string.feed_new_posts_more, shown) else pluralStringResource(R.plurals.feed_new_posts, shown, shown),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** The header item comes before the posts. */
private const val LEADING_ITEMS = 1
private const val TOP_TOLERANCE_PX = 8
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

/** The wordmark. On a special day a tap says what it's about. */
@Composable
private fun HomeLogo(modifier: Modifier = Modifier) {
    val branding = LocalCelebrations.current?.branding
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val anniversary = stringResource(R.string.branding_anniversary_message)
    val onClick: (() -> Unit)? = when {
        branding == Branding.Anniversary -> {
            { Toast.makeText(context, anniversary, Toast.LENGTH_LONG).show() }
        }
        branding?.url != null -> {
            { uriHandler.openUri(branding.url) }
        }
        else -> null
    }
    Wordmark(
        branding,
        modifier.then(
            if (onClick == null) Modifier
            else Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = branding?.let { stringResource(it.label) }, onClick = onClick),
        ),
    )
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
        HomeLogo(contentScale)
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
