package cc.ysocial.android.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R
import cc.ysocial.shared.network.ApiError

/** [HomeScreen] showing the feed [controller] loads from the API. */
@Composable
fun HomeFeedScreen(controller: HomeFeedController, compact: Boolean) {
    HomeScreen(
        feed = controller.items,
        compact = compact,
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
